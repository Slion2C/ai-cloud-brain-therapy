package com.cloudbrain.consultation.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.RegistrationInternalClient;
import com.cloudbrain.consultation.domain.ConsultationRecord;
import com.cloudbrain.consultation.dto.ConsultationDetailResponse;
import com.cloudbrain.consultation.dto.ConsultationSaveRequest;
import com.cloudbrain.consultation.dto.ConsultationSaveResponse;
import com.cloudbrain.consultation.repository.ConsultationRecordRepository;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.outpatient.auth.CurrentDoctorContext;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.registration.domain.Registration;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ConsultationService {

    private final ConsultationRecordRepository consultationRecordRepository;
    private final RegistrationInternalClient registrationInternalClient;
    private final EntityManager entityManager;

    public ConsultationService(ConsultationRecordRepository consultationRecordRepository,
                               RegistrationInternalClient registrationInternalClient,
                               EntityManager entityManager) {
        this.consultationRecordRepository = consultationRecordRepository;
        this.registrationInternalClient = registrationInternalClient;
        this.entityManager = entityManager;
    }

    @Transactional
    public ConsultationSaveResponse save(CurrentDoctorContext account, ConsultationSaveRequest request) {
        requireOutpatientDoctor(account);
        validateRequest(request);
        RegistrationInternalClient.DoctorRegistrationAccess access =
                validateRegistration(account, request.registrationId(), request.patientId());
        if ("COMPLETED".equals(access.status()) || "CANCELLED".equals(access.status())) {
            throw new BusinessException(400, "该挂号记录已结束，不能再保存问诊");
        }

        RegistrationInternalClient.RegistrationSummary started =
                registrationInternalClient.startVisit(access.registrationId(), account.doctorAccountId());
        Registration registration = entityManager.getReference(Registration.class, started.registrationId());
        Patient patient = entityManager.getReference(Patient.class, started.patientId());
        Doctor doctor = entityManager.getReference(Doctor.class, started.doctorId());
        Department department = entityManager.getReference(Department.class, started.departmentId());

        ConsultationRecord record = consultationRecordRepository.findByRegistrationId(started.registrationId())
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
                        patient,
                        doctor,
                        department,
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

    @Transactional(readOnly = true)
    public ConsultationDetailResponse current(CurrentDoctorContext account, Long registrationId) {
        requireOutpatientDoctor(account);
        if (registrationId == null) {
            throw new BusinessException(400, "registrationId 涓嶈兘涓虹┖");
        }
        RegistrationInternalClient.DoctorRegistrationAccess access =
                registrationInternalClient.doctorAccess(registrationId, account.doctorAccountId());
        if (access == null) {
            throw new BusinessException(404, "鎸傚彿璁板綍涓嶅瓨鍦?");
        }
        if (!access.allowed()) {
            throw new BusinessException(403, access.reason());
        }
        return consultationRecordRepository.findByRegistrationId(access.registrationId())
                .map(ConsultationDetailResponse::of)
                .orElse(null);
    }

    public RegistrationInternalClient.DoctorRegistrationAccess validateRegistration(CurrentDoctorContext account,
                                                                                   Long registrationId,
                                                                                   Long patientId) {
        RegistrationInternalClient.DoctorRegistrationAccess access =
                registrationInternalClient.doctorAccess(registrationId, account.doctorAccountId());
        if (access == null) {
            throw new BusinessException(404, "挂号记录不存在");
        }
        if (!access.patientId().equals(patientId)) {
            throw new BusinessException(400, "患者与挂号记录不匹配");
        }
        if (!access.allowed()) {
            throw new BusinessException(403, access.reason());
        }
        return access;
    }

    public void requireOutpatientDoctor(CurrentDoctorContext account) {
        if (!"doctor".equals(account.roleId())) {
            throw new BusinessException(403, "仅门诊医生可处理问诊记录");
        }
        if (account.linkedDoctorId() == null) {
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
