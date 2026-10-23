package com.cloudbrain.prescription.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.medicalrecord.repository.MedicalRecordRepository;
import com.cloudbrain.notification.service.NotificationService;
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
import com.cloudbrain.registration.repository.RegistrationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class PrescriptionService {

    private final PrescriptionRepository prescriptionRepository;
    private final RegistrationRepository registrationRepository;
    private final PrescriptionReviewService prescriptionReviewService;
    private final MedicalRecordRepository medicalRecordRepository;
    private final NotificationService notificationService;

    public PrescriptionService(PrescriptionRepository prescriptionRepository,
                               RegistrationRepository registrationRepository,
                               PrescriptionReviewService prescriptionReviewService,
                               MedicalRecordRepository medicalRecordRepository,
                               NotificationService notificationService) {
        this.prescriptionRepository = prescriptionRepository;
        this.registrationRepository = registrationRepository;
        this.prescriptionReviewService = prescriptionReviewService;
        this.medicalRecordRepository = medicalRecordRepository;
        this.notificationService = notificationService;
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
        Registration registration = requireOwnedRegistration(account, request.registrationId(), request.patientId());
        PrescriptionCheckResponse response = prescriptionReviewService.review(registration.getPatient(), request);
        if (!response.allowSubmit() || containsHighRisk(response.riskLevel())) {
            notificationService.create(
                    "DOCTOR",
                    account.getId(),
                    "PRESCRIPTION_HIGH_RISK",
                    "高风险处方提醒",
                    "患者 " + registration.getPatient().getName() + " 的处方审核提示：" + response.reviewSuggestion()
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
        Registration registration = requireOwnedRegistration(account, request.registrationId(), request.patientId());
        if ("COMPLETED".equals(registration.getStatus()) || "CANCELLED".equals(registration.getStatus())) {
            throw new BusinessException(400, "该挂号记录已结束，不能再开具处方");
        }
        if (!"IN_PROGRESS".equals(registration.getStatus())) {
            throw new BusinessException(400, "请先开始问诊并保存正式病历后再开具处方");
        }
        if (medicalRecordRepository.findByRegistrationId(registration.getId()).isEmpty()) {
            throw new BusinessException(400, "请先保存正式病历后再开具处方");
        }
        if (prescriptionRepository.existsByRegistrationId(registration.getId())) {
            throw new BusinessException(400, "本次挂号已开具处方，不能重复开方");
        }
        PrescriptionCheckResponse review = prescriptionReviewService.review(
                registration.getPatient(),
                new PrescriptionCheckRequest(request.registrationId(), request.patientId(), request.diagnosis(), request.items())
        );
        if (!review.allowSubmit()) {
            throw new BusinessException(400, review.reviewSuggestion());
        }
        String riskLevel = isBlank(request.riskLevel()) ? review.riskLevel() : request.riskLevel();
        String reviewResult = isBlank(request.reviewResult()) ? review.reviewResult() : request.reviewResult();
        String reviewSuggestion = isBlank(request.reviewSuggestion()) ? review.reviewSuggestion() : request.reviewSuggestion();
        Prescription prescription = new Prescription(
                registration.getPatient(),
                registration.getDoctor(),
                registration.getDepartment(),
                registration,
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
        registration.startVisit();
        registrationRepository.save(registration);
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

    private void requireOutpatientDoctor(DoctorAccount account) {
        if (!"doctor".equals(account.getRoleId())) {
            throw new BusinessException(403, "浠呴棬璇婂尰鐢熷彲澶勭悊澶勬柟");
        }
        if (account.getLinkedDoctor() == null) {
            throw new BusinessException(403, "医生账号未关联门诊医生");
        }
    }

    private Registration requireOwnedRegistration(DoctorAccount account, Long registrationId, Long patientId) {
        Registration registration = registrationRepository.findById(registrationId)
                .orElseThrow(() -> new BusinessException(404, "挂号记录不存在"));
        if (!registration.getPatient().getId().equals(patientId)) {
            throw new BusinessException(400, "患者与挂号记录不匹配");
        }
        if (!registration.getDoctor().getId().equals(account.getLinkedDoctor().getId())) {
            throw new BusinessException(403, "无权处理该挂号记录");
        }
        return registration;
    }

    private void validatePrescriptionRequest(PrescriptionCheckRequest request) {
        if (request == null || request.registrationId() == null) {
            throw new BusinessException(400, "鎸傚彿 ID 涓嶈兘涓虹┖");
        }
        if (request.patientId() == null) {
            throw new BusinessException(400, "鎮ｈ€?ID 涓嶈兘涓虹┖");
        }
        if (isBlank(request.diagnosis())) {
            throw new BusinessException(400, "璇婃柇涓嶈兘涓虹┖");
        }
        if (request.items() == null || request.items().isEmpty()) {
            throw new BusinessException(400, "澶勬柟鑽搧涓嶈兘涓虹┖");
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



