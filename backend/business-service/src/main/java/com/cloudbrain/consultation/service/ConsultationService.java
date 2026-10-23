package com.cloudbrain.consultation.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.consultation.domain.ConsultationRecord;
import com.cloudbrain.consultation.dto.ConsultationSaveRequest;
import com.cloudbrain.consultation.dto.ConsultationSaveResponse;
import com.cloudbrain.consultation.repository.ConsultationRecordRepository;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.medicalrecord.repository.MedicalRecordRepository;
import com.cloudbrain.registration.domain.Registration;
import com.cloudbrain.registration.repository.RegistrationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ConsultationService {

    private final ConsultationRecordRepository consultationRecordRepository;
    private final RegistrationRepository registrationRepository;
    private final MedicalRecordRepository medicalRecordRepository;

    public ConsultationService(ConsultationRecordRepository consultationRecordRepository,
                               RegistrationRepository registrationRepository,
                               MedicalRecordRepository medicalRecordRepository) {
        this.consultationRecordRepository = consultationRecordRepository;
        this.registrationRepository = registrationRepository;
        this.medicalRecordRepository = medicalRecordRepository;
    }

    @Transactional
    public ConsultationSaveResponse save(DoctorAccount account, ConsultationSaveRequest request) {
        requireOutpatientDoctor(account);
        validateRequest(request);
        Registration registration = registrationRepository.findById(request.registrationId())
                .orElseThrow(() -> new BusinessException(404, "挂号记录不存在"));
        validateRegistration(account, registration, request.patientId());
        if ("COMPLETED".equals(registration.getStatus()) || "CANCELLED".equals(registration.getStatus())) {
            throw new BusinessException(400, "该挂号记录已结束，不能再保存问诊");
        }
        if (medicalRecordRepository.findByRegistrationId(registration.getId()).isPresent()) {
            throw new BusinessException(400, "本次挂号已存在正式病历，不能重新开始问诊");
        }
        registration.startVisit();
        registrationRepository.save(registration);

        ConsultationRecord record = consultationRecordRepository.findByRegistrationId(registration.getId())
                .map(existing -> {
                    existing.update(
                            request.chiefComplaint().trim(),
                            trimToEmpty(request.presentIllness()),
                            trimToEmpty(request.pastHistory()),
                            trimToEmpty(request.physicalExam()),
                            trimToEmpty(request.initialDiagnosis()),
                            trimToEmpty(request.note())
                    );
                    return existing;
                })
                .orElseGet(() -> new ConsultationRecord(
                        registration,
                        registration.getPatient(),
                        registration.getDoctor(),
                        registration.getDepartment(),
                        request.chiefComplaint().trim(),
                        trimToEmpty(request.presentIllness()),
                        trimToEmpty(request.pastHistory()),
                        trimToEmpty(request.physicalExam()),
                        trimToEmpty(request.initialDiagnosis()),
                        trimToEmpty(request.note())
                ));
        ConsultationRecord saved = consultationRecordRepository.save(record);
        return new ConsultationSaveResponse(saved.getId(), "MR-GEN-" + saved.getId());
    }

    public void validateRegistration(DoctorAccount account, Registration registration, Long patientId) {
        if (!registration.getPatient().getId().equals(patientId)) {
            throw new BusinessException(400, "患者与挂号记录不匹配");
        }
        if (account.getLinkedDoctor() == null ||
                !registration.getDoctor().getId().equals(account.getLinkedDoctor().getId())) {
            throw new BusinessException(403, "无权处理该挂号记录");
        }
    }

    public void requireOutpatientDoctor(DoctorAccount account) {
        if (!"doctor".equals(account.getRoleId())) {
            throw new BusinessException(403, "仅门诊医生可处理问诊记录");
        }
        if (account.getLinkedDoctor() == null) {
            throw new BusinessException(403, "医生账号未关联门诊医生");
        }
    }

    private void validateRequest(ConsultationSaveRequest request) {
        if (request == null || request.registrationId() == null) {
            throw new BusinessException(400, "挂号 ID 不能为空");
        }
        if (request.patientId() == null) {
            throw new BusinessException(400, "患者 ID 不能为空");
        }
        if (request.chiefComplaint() == null || request.chiefComplaint().isBlank()) {
            throw new BusinessException(400, "主诉不能为空");
        }
    }

    private String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }
}
