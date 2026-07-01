package com.cloudbrain.prescription.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.AuthInternalClient;
import com.cloudbrain.common.internal.client.NotificationInternalClient;
import com.cloudbrain.common.internal.client.OutpatientInternalClient;
import com.cloudbrain.common.internal.client.RegistrationInternalClient;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.prescription.domain.Prescription;
import com.cloudbrain.prescription.domain.PrescriptionItem;
import com.cloudbrain.prescription.dto.PrescriptionCheckRequest;
import com.cloudbrain.prescription.dto.PrescriptionCheckResponse;
import com.cloudbrain.prescription.dto.PrescriptionCreateRequest;
import com.cloudbrain.prescription.dto.PrescriptionItemRequest;
import com.cloudbrain.prescription.dto.PrescriptionResponse;
import com.cloudbrain.prescription.repository.PrescriptionRepository;
import com.cloudbrain.registration.domain.Registration;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class PrescriptionService {

    private final PrescriptionRepository prescriptionRepository;
    private final PrescriptionReviewService prescriptionReviewService;
    private final RegistrationInternalClient registrationInternalClient;
    private final OutpatientInternalClient outpatientInternalClient;
    private final AuthInternalClient authInternalClient;
    private final NotificationInternalClient notificationInternalClient;
    private final EntityManager entityManager;

    public PrescriptionService(PrescriptionRepository prescriptionRepository,
                               PrescriptionReviewService prescriptionReviewService,
                               RegistrationInternalClient registrationInternalClient,
                               OutpatientInternalClient outpatientInternalClient,
                               AuthInternalClient authInternalClient,
                               NotificationInternalClient notificationInternalClient,
                               EntityManager entityManager) {
        this.prescriptionRepository = prescriptionRepository;
        this.prescriptionReviewService = prescriptionReviewService;
        this.registrationInternalClient = registrationInternalClient;
        this.outpatientInternalClient = outpatientInternalClient;
        this.authInternalClient = authInternalClient;
        this.notificationInternalClient = notificationInternalClient;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public List<PrescriptionResponse> list(Patient patient) {
        return prescriptionRepository.findByPatientIdOrderByCreatedAtDesc(patient.getId()).stream()
                .map(PrescriptionResponse::of)
                .toList();
    }

    @Transactional(readOnly = true)
    public PrescriptionResponse detail(Patient patient, Long prescriptionId) {
        Prescription prescription = prescriptionRepository.findWithItemsById(prescriptionId)
                .orElseThrow(() -> new BusinessException(404, "处方记录不存在"));
        if (!prescription.getPatient().getId().equals(patient.getId())) {
            throw new BusinessException(403, "无权访问该处方记录");
        }
        return PrescriptionResponse.of(prescription);
    }

    @Transactional(readOnly = true)
    public PrescriptionCheckResponse check(DoctorAccount account, PrescriptionCheckRequest request) {
        requireOutpatientDoctor(account);
        validatePrescriptionRequest(request);
        RegistrationInternalClient.RegistrationSummary registration = requireOwnedRegistration(account, request.registrationId(), request.patientId());
        AuthInternalClient.PatientSummary patientSummary = requirePatientSummary(registration.patientId());
        PrescriptionCheckResponse response = prescriptionReviewService.review(patientSummary.allergyHistory(), request);
        if (!response.allowSubmit() || containsHighRisk(response.riskLevel())) {
            createDoctorNotification(
                    account.getId(),
                    "PRESCRIPTION_HIGH_RISK",
                    "高风险处方提醒",
                    "患者 " + safePatientName(registration.patientId()) + " 的处方审核提示：" + response.reviewSuggestion()
            );
        }
        return response;
    }

    @Transactional
    public PrescriptionResponse create(DoctorAccount account, PrescriptionCreateRequest request) {
        requireOutpatientDoctor(account);
        validatePrescriptionRequest(new PrescriptionCheckRequest(
                request.registrationId(),
                request.patientId(),
                request.diagnosis(),
                request.items()
        ));
        RegistrationInternalClient.RegistrationSummary registration = requireOwnedRegistration(account, request.registrationId(), request.patientId());
        if ("COMPLETED".equals(registration.status()) || "CANCELLED".equals(registration.status())) {
            throw new BusinessException(400, "该挂号记录已结束，不能再开具处方");
        }
        if (!"IN_PROGRESS".equals(registration.status())) {
            throw new BusinessException(400, "请先开始问诊并保存正式病历后再开具处方");
        }
        OutpatientInternalClient.MedicalRecordStatus medicalRecordStatus = outpatientInternalClient.registrationMedicalRecordStatus(registration.registrationId());
        if (medicalRecordStatus == null || !medicalRecordStatus.hasMedicalRecord()) {
            throw new BusinessException(400, "请先保存正式病历后再开具处方");
        }
        if (prescriptionRepository.existsByRegistrationId(registration.registrationId())) {
            throw new BusinessException(400, "本次挂号已开具处方，不能重复开方");
        }
        AuthInternalClient.PatientSummary patientSummary = requirePatientSummary(registration.patientId());
        PrescriptionCheckResponse review = prescriptionReviewService.review(
                patientSummary.allergyHistory(),
                new PrescriptionCheckRequest(request.registrationId(), request.patientId(), request.diagnosis(), request.items())
        );
        if (!review.allowSubmit()) {
            throw new BusinessException(400, review.reviewSuggestion());
        }
        String riskLevel = isBlank(request.riskLevel()) ? review.riskLevel() : request.riskLevel();
        String reviewResult = isBlank(request.reviewResult()) ? review.reviewResult() : request.reviewResult();
        String reviewSuggestion = isBlank(request.reviewSuggestion()) ? review.reviewSuggestion() : request.reviewSuggestion();
        Prescription prescription = new Prescription(
                entityManager.getReference(Patient.class, registration.patientId()),
                entityManager.getReference(Doctor.class, registration.doctorId()),
                entityManager.getReference(Department.class, registration.departmentId()),
                entityManager.getReference(Registration.class, registration.registrationId()),
                buildPrescriptionNo(),
                request.diagnosis().trim(),
                riskLevel,
                reviewResult,
                reviewSuggestion,
                "PENDING_DISPENSE",
                LocalDateTime.now()
        );
        for (PrescriptionItemRequest item : request.items()) {
            prescription.addItem(new PrescriptionItem(
                    item.drugName().trim(),
                    item.specification().trim(),
                    item.dosage().trim(),
                    item.frequency().trim(),
                    item.usageMethod().trim(),
                    item.quantity().trim(),
                    item.notes() == null ? "" : item.notes().trim()
            ));
        }
        Prescription saved = prescriptionRepository.save(prescription);
        registrationInternalClient.startVisit(registration.registrationId(), account.getId());
        return PrescriptionResponse.of(saved);
    }

    @Transactional(readOnly = true)
    public PrescriptionResponse doctorDetail(DoctorAccount account, Long prescriptionId) {
        requireOutpatientDoctor(account);
        Prescription prescription = prescriptionRepository
                .findByIdAndDoctorId(prescriptionId, account.getLinkedDoctor().getId())
                .orElseThrow(() -> new BusinessException(404, "处方记录不存在"));
        return PrescriptionResponse.of(prescription);
    }

    public PrescriptionResponse byRegistration(DoctorAccount account, Long registrationId) {
        requireOutpatientDoctor(account);
        Prescription prescription = prescriptionRepository
                .findTopByRegistrationIdOrderByCreatedAtDesc(registrationId)
                .orElse(null);
        if (prescription == null) return null;
        return PrescriptionResponse.of(prescription);
    }

    private void requireOutpatientDoctor(DoctorAccount account) {
        if (!"doctor".equals(account.getRoleId())) {
            throw new BusinessException(403, "仅门诊医生可审核和创建处方");
        }
        if (account.getLinkedDoctor() == null) {
            throw new BusinessException(403, "医生账号未关联门诊医生");
        }
    }

    private RegistrationInternalClient.RegistrationSummary requireOwnedRegistration(DoctorAccount account, Long registrationId, Long patientId) {
        RegistrationInternalClient.DoctorRegistrationAccess access = registrationInternalClient.doctorAccess(registrationId, account.getId());
        if (access == null || !access.allowed()) {
            throw new BusinessException(403, access == null || isBlank(access.reason()) ? "无权处理该挂号记录" : access.reason());
        }
        if (!access.patientId().equals(patientId)) {
            throw new BusinessException(400, "患者与挂号记录不匹配");
        }
        return registrationInternalClient.registration(registrationId);
    }

    private AuthInternalClient.PatientSummary requirePatientSummary(Long patientId) {
        AuthInternalClient.PatientSummary summary = authInternalClient.patient(patientId);
        if (summary == null) {
            throw new BusinessException(404, "患者不存在");
        }
        return summary;
    }

    private String safePatientName(Long patientId) {
        try {
            AuthInternalClient.PatientSummary summary = authInternalClient.patient(patientId);
            return summary == null || summary.name() == null ? "患者" : summary.name();
        } catch (RuntimeException ignored) {
            return "患者";
        }
    }

    private void createDoctorNotification(Long doctorAccountId, String messageType, String title, String content) {
        try {
            notificationInternalClient.create(new NotificationInternalClient.CreateNotificationRequest(
                    "DOCTOR",
                    doctorAccountId,
                    messageType,
                    title,
                    content
            ));
        } catch (RuntimeException ignored) {
            // Notification delivery is best-effort and must not block prescription review.
        }
    }

    private void validatePrescriptionRequest(PrescriptionCheckRequest request) {
        if (request == null || request.registrationId() == null) {
            throw new BusinessException(400, "registrationId 不能为空");
        }
        if (request.patientId() == null) {
            throw new BusinessException(400, "patientId 不能为空");
        }
        if (isBlank(request.diagnosis())) {
            throw new BusinessException(400, "诊断不能为空");
        }
        if (request.items() == null || request.items().isEmpty()) {
            throw new BusinessException(400, "药品明细不能为空");
        }
        for (int i = 0; i < request.items().size(); i++) {
            PrescriptionItemRequest item = request.items().get(i);
            int index = i + 1;
            if (item == null || isBlank(item.drugName())) {
                throw new BusinessException(400, "第" + index + "项药品名称不能为空");
            }
            if (isBlank(item.specification())) {
                throw new BusinessException(400, "第" + index + "项规格不能为空");
            }
            if (isBlank(item.dosage())) {
                throw new BusinessException(400, "第" + index + "项用量不能为空");
            }
            if (isBlank(item.frequency())) {
                throw new BusinessException(400, "第" + index + "项频次不能为空");
            }
            if (isBlank(item.usageMethod())) {
                throw new BusinessException(400, "第" + index + "项用法不能为空");
            }
            if (isBlank(item.quantity())) {
                throw new BusinessException(400, "第" + index + "项数量不能为空");
            }
        }
    }

    private String buildPrescriptionNo() {
        return "RX" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS"));
    }

    private boolean containsHighRisk(String riskLevel) {
        return riskLevel != null && (riskLevel.contains("高") || riskLevel.toUpperCase().contains("HIGH"));
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
