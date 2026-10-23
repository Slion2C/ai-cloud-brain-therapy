package com.cloudbrain.medicalrecord.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.consultation.domain.ConsultationRecord;
import com.cloudbrain.consultation.repository.ConsultationRecordRepository;
import com.cloudbrain.consultation.service.ConsultationService;
import com.cloudbrain.medicalrecord.domain.MedicalRecord;
import com.cloudbrain.medicalrecord.dto.MedicalRecordDraftResponse;
import com.cloudbrain.medicalrecord.dto.MedicalRecordResponse;
import com.cloudbrain.medicalrecord.dto.MedicalRecordSaveRequest;
import com.cloudbrain.medicalrecord.repository.MedicalRecordRepository;
import com.cloudbrain.outpatient.auth.CurrentDoctorContext;
import com.cloudbrain.outpatient.auth.CurrentPatientContext;
import com.cloudbrain.registration.domain.Registration;
import com.cloudbrain.registration.repository.RegistrationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.List;

@Service
public class MedicalRecordService {

    private final MedicalRecordRepository medicalRecordRepository;
    private final ConsultationRecordRepository consultationRecordRepository;
    private final ConsultationService consultationService;
    private final MedicalRecordAiService medicalRecordAiService;
    private final RegistrationRepository registrationRepository;
    private final DiagnosisCodeSearch diagnosisCodes;

    public MedicalRecordService(MedicalRecordRepository medicalRecordRepository,
                                ConsultationRecordRepository consultationRecordRepository,
                                ConsultationService consultationService,
                                MedicalRecordAiService medicalRecordAiService,
                                RegistrationRepository registrationRepository,
                                DiagnosisCodeSearch diagnosisCodes) {
        this.diagnosisCodes = diagnosisCodes;
        this.medicalRecordRepository = medicalRecordRepository;
        this.consultationRecordRepository = consultationRecordRepository;
        this.consultationService = consultationService;
        this.medicalRecordAiService = medicalRecordAiService;
        this.registrationRepository = registrationRepository;
    }

    @Transactional(readOnly = true)
    public List<MedicalRecordResponse> list(CurrentPatientContext patient) {
        return medicalRecordRepository.findByPatientIdOrderByVisitTimeDesc(patient.patientId()).stream()
                .map(MedicalRecordResponse::of)
                .toList();
    }

    @Transactional(readOnly = true)
    public MedicalRecordResponse detail(CurrentPatientContext patient, Long recordId) {
        MedicalRecord record = medicalRecordRepository.findById(recordId)
                .orElseThrow(() -> new BusinessException(404, "病历记录不存在"));
        if (!record.getPatient().getId().equals(patient.patientId())) {
            throw new BusinessException(403, "无权访问该病历记录");
        }
        return MedicalRecordResponse.of(record);
    }

    @Transactional(readOnly = true)
    public List<MedicalRecordResponse> doctorList(CurrentDoctorContext account, Long patientId, Long registrationId) {
        consultationService.requireOutpatientDoctor(account);
        if (patientId == null) {
            throw new BusinessException(400, "患者 ID 不能为空");
        }
        List<MedicalRecord> records;
        if (registrationId == null) {
            // Keep the legacy contract for callers that do not identify the
            // visit: only records authored by the current doctor are returned.
            records = medicalRecordRepository
                    .findByPatientIdAndDoctorIdOrderByVisitTimeDesc(patientId, account.linkedDoctorId());
        } else {
            Registration registration = registrationRepository.findById(registrationId)
                    .orElseThrow(() -> new BusinessException(404, "挂号记录不存在"));
            if (registration.getPatient() == null
                    || !patientId.equals(registration.getPatient().getId())
                    || registration.getDoctor() == null
                    || !account.linkedDoctorId().equals(registration.getDoctor().getId())) {
                throw new BusinessException(403, "无权访问该患者挂号记录");
            }
            // A doctor responsible for a recent visit may review the patient's
            // recent clinical history, including records authored by another
            // department. Keep the seven-day retention window server-side.
            LocalDateTime from = LocalDate.now().minusDays(6).atStartOfDay();
            records = medicalRecordRepository
                    .findByPatientIdAndVisitTimeGreaterThanEqualOrderByVisitTimeDesc(patientId, from);
        }
        return records.stream().map(MedicalRecordResponse::of).toList();
    }

    @Transactional(readOnly = true)
    public MedicalRecordResponse doctorDetail(CurrentDoctorContext account, Long recordId) {
        consultationService.requireOutpatientDoctor(account);
        MedicalRecord record = medicalRecordRepository.findById(recordId)
                .orElseThrow(() -> new BusinessException(404, "病历记录不存在"));
        if (record.getDoctor() == null || !record.getDoctor().getId().equals(account.linkedDoctorId())) {
            throw new BusinessException(403, "无权访问该病历记录");
        }
        return MedicalRecordResponse.of(record);
    }

    @Transactional(readOnly = true)
    public MedicalRecordDraftResponse generate(CurrentDoctorContext account, Long consultationId, String transcriptSegments) {
        ConsultationRecord consultation = requireOwnedConsultation(account, consultationId);
        return medicalRecordAiService.generate(consultation, transcriptSegments);
    }

    @Transactional
    public MedicalRecordResponse save(CurrentDoctorContext account, MedicalRecordSaveRequest request) {
        if (request == null || request.consultationId() == null) {
            throw new BusinessException(400, "问诊记录 ID 不能为空");
        }
        ConsultationRecord consultation = requireOwnedConsultation(account, request.consultationId());
        validateRecordContent(request);
        Registration registration = consultation.getRegistration();
        MedicalRecord record = medicalRecordRepository.findByRegistrationId(registration.getId())
                .orElseGet(() -> new MedicalRecord(
                        consultation.getPatient(),
                        consultation.getDoctor(),
                        consultation.getDepartment(),
                        registration,
                        request.chiefComplaint().trim(),
                        trimToEmpty(request.presentIllness()),
                        trimToEmpty(request.pastHistory()),
                        trimToEmpty(request.physicalExam()),
                        request.diagnosis().trim(),
                        trimToEmpty(request.treatmentAdvice()),
                        Boolean.TRUE.equals(request.aiGenerated()),
                        true,
                        LocalDateTime.now()
                ));
        record.updateConfirmedRecord(
                request.chiefComplaint().trim(),
                trimToEmpty(request.presentIllness()),
                trimToEmpty(request.pastHistory()),
                trimToEmpty(request.physicalExam()),
                request.diagnosis().trim(),
                trimToEmpty(request.treatmentAdvice()),
                Boolean.TRUE.equals(request.aiGenerated()),
                LocalDateTime.now()
        );
        // A chosen code must come from the imported dictionary; leaving it empty is allowed.
        String system = request.diagnosisCodeSystem() == null || request.diagnosisCodeSystem().isBlank()
                ? "ICD10_CN_CLINICAL_2.0" : request.diagnosisCodeSystem().strip();
        DiagnosisCodeSearch.Code code = diagnosisCodes.require(system, request.diagnosisCode());
        record.code(code == null ? null : code.code(), code == null ? null : code.codeSystem());
        consultation.markRecordGenerated();
        MedicalRecordResponse response = MedicalRecordResponse.of(medicalRecordRepository.save(record));

        // 同步更新挂号记录主诉，供医生队列和 AI 开方使用
        String complaint = request.chiefComplaint().trim();
        if (!complaint.equals(registration.getSymptomDescription())) {
            registration.setSymptomDescription(complaint);
            registrationRepository.save(registration);
        }

        return response;
    }

    private ConsultationRecord requireOwnedConsultation(CurrentDoctorContext account, Long consultationId) {
        consultationService.requireOutpatientDoctor(account);
        ConsultationRecord consultation = consultationRecordRepository.findById(consultationId)
                .orElseThrow(() -> new BusinessException(404, "问诊记录不存在"));
        consultationService.validateRegistration(
                account,
                consultation.getRegistration().getId(),
                consultation.getPatient().getId()
        );
        return consultation;
    }

    private void validateRecordContent(MedicalRecordSaveRequest request) {
        if (request.chiefComplaint() == null || request.chiefComplaint().isBlank()) {
            throw new BusinessException(400, "主诉不能为空");
        }
        if (request.presentIllness() == null || request.presentIllness().isBlank()) {
            throw new BusinessException(400, "现病史不能为空");
        }
        if (request.diagnosis() == null || request.diagnosis().isBlank()) {
            throw new BusinessException(400, "诊断不能为空");
        }
        if (request.treatmentAdvice() == null || request.treatmentAdvice().isBlank()) {
            throw new BusinessException(400, "处置意见不能为空");
        }
    }

    private String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }
}
