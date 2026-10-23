package com.cloudbrain.registration.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.medicalrecord.domain.MedicalRecord;
import com.cloudbrain.medicalrecord.dto.MedicalRecordResponse;
import com.cloudbrain.medicalrecord.repository.MedicalRecordRepository;
import com.cloudbrain.notification.service.NotificationService;
import com.cloudbrain.prescription.domain.Prescription;
import com.cloudbrain.prescription.dto.PrescriptionResponse;
import com.cloudbrain.prescription.repository.PrescriptionRepository;
import com.cloudbrain.registration.domain.Registration;
import com.cloudbrain.registration.dto.DoctorPatientDetailResponse;
import com.cloudbrain.registration.dto.DoctorPatientInfoResponse;
import com.cloudbrain.registration.dto.DoctorPatientQueueResponse;
import com.cloudbrain.registration.dto.RegistrationResponse;
import com.cloudbrain.registration.dto.VisitActionsResponse;
import com.cloudbrain.registration.repository.RegistrationRepository;
import com.cloudbrain.triage.domain.TriageResult;
import com.cloudbrain.triage.dto.TriageResultResponse;
import com.cloudbrain.triage.repository.TriageResultRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Service
public class DoctorPatientQueueService {

    private final RegistrationRepository registrationRepository;
    private final TriageResultRepository triageResultRepository;
    private final MedicalRecordRepository medicalRecordRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final ObjectMapper objectMapper;
    private final NotificationService notificationService;

    public DoctorPatientQueueService(RegistrationRepository registrationRepository,
                                     TriageResultRepository triageResultRepository,
                                     MedicalRecordRepository medicalRecordRepository,
                                     PrescriptionRepository prescriptionRepository,
                                     ObjectMapper objectMapper,
                                     NotificationService notificationService) {
        this.registrationRepository = registrationRepository;
        this.triageResultRepository = triageResultRepository;
        this.medicalRecordRepository = medicalRecordRepository;
        this.prescriptionRepository = prescriptionRepository;
        this.objectMapper = objectMapper;
        this.notificationService = notificationService;
    }

    @Transactional(readOnly = true)
    public List<DoctorPatientQueueResponse> todayList(DoctorAccount account) {
        Doctor doctor = requireOutpatientDoctor(account);
        return registrationRepository.findByDoctorIdAndVisitDateOrderByQueueNoAsc(doctor.getId(), LocalDate.now()).stream()
                .map(this::toQueueResponse)
                .sorted(queueComparator())
                .toList();
    }

    @Transactional(readOnly = true)
    public DoctorPatientDetailResponse detail(DoctorAccount account, Long registrationId) {
        Doctor doctor = requireOutpatientDoctor(account);
        Registration registration = registrationRepository.findById(registrationId)
                .orElseThrow(() -> new BusinessException(404, "挂号记录不存在"));
        if (!registration.getDoctor().getId().equals(doctor.getId())) {
            throw new BusinessException(403, "无权访问该患者挂号记录");
        }
        Optional<TriageResult> triageResult = latestConfirmedTriage(registration);
        Long patientId = registration.getPatient().getId();
        return new DoctorPatientDetailResponse(
                DoctorPatientInfoResponse.of(registration.getPatient()),
                RegistrationResponse.of(registration),
                triageResult.map(result -> TriageResultResponse.of(result, objectMapper)).orElse(null),
                riskReminder(triageResult.orElse(null)),
                medicalRecordRepository.findByPatientIdOrderByVisitTimeDesc(patientId).stream()
                        .map(MedicalRecordResponse::of)
                        .toList(),
                prescriptionRepository.findByPatientIdOrderByCreatedAtDesc(patientId).stream()
                        .map(PrescriptionResponse::of)
                        .toList(),
                visitActions(registration)
        );
    }

    @Transactional
    public DoctorPatientDetailResponse completeVisit(DoctorAccount account, Long registrationId) {
        Doctor doctor = requireOutpatientDoctor(account);
        if (registrationId == null) {
            throw new BusinessException(400, "鎸傚彿 ID 涓嶈兘涓虹┖");
        }
        Registration registration = registrationRepository.findById(registrationId)
                .orElseThrow(() -> new BusinessException(404, "挂号记录不存在"));
        if (!registration.getDoctor().getId().equals(doctor.getId())) {
            throw new BusinessException(403, "无权确认该挂号记录");
        }
        if ("COMPLETED".equals(registration.getStatus())) {
            return detail(account, registration.getId());
        }
        if (!"IN_PROGRESS".equals(registration.getStatus())) {
            throw new BusinessException(400, "仅就诊中患者可进行门诊确认");
        }
        if (medicalRecordRepository.findByRegistrationId(registration.getId()).isEmpty()) {
            throw new BusinessException(400, "请先保存正式病历后再进行门诊确认");
        }
        registration.completeVisit();
        registrationRepository.save(registration);
        notificationService.create(
                "PATIENT",
                registration.getPatient().getId(),
                "OUTPATIENT_VISIT_COMPLETED",
                "门诊已确认完成",
                "您本次 " + registration.getDepartment().getName() + " 门诊已确认完成。"
        );
        return detail(account, registration.getId());
    }

    private VisitActionsResponse visitActions(Registration registration) {
        Optional<MedicalRecord> currentMedicalRecord = medicalRecordRepository.findByRegistrationId(registration.getId());
        Optional<Prescription> currentPrescription = prescriptionRepository.findTopByRegistrationIdOrderByCreatedAtDesc(registration.getId());
        boolean hasMedicalRecord = currentMedicalRecord.isPresent();
        boolean hasPrescription = currentPrescription.isPresent();
        String status = registration.getStatus();
        boolean pending = "PENDING".equals(status);
        boolean inProgress = "IN_PROGRESS".equals(status);
        boolean readonly = "COMPLETED".equals(status) || "CANCELLED".equals(status);

        return new VisitActionsResponse(
                pending,
                inProgress && !hasMedicalRecord,
                inProgress && hasMedicalRecord && !readonly,
                inProgress && hasMedicalRecord && !readonly,
                inProgress && hasMedicalRecord && !hasPrescription && !readonly,
                inProgress && hasMedicalRecord && !readonly,
                readonly,
                currentMedicalRecord.map(MedicalRecord::getId).orElse(null),
                currentPrescription.map(Prescription::getId).orElse(null)
        );
    }

    private DoctorPatientQueueResponse toQueueResponse(Registration registration) {
        Optional<TriageResult> triageResult = latestConfirmedTriage(registration);
        return new DoctorPatientQueueResponse(
                registration.getId(),
                registration.getPatient().getId(),
                registration.getPatient().getName(),
                registration.getPatient().getAge(),
                registration.getPatient().getGender(),
                chiefComplaint(registration, triageResult.orElse(null)),
                triageResult.map(TriageResult::getRiskLevel).orElse("未评估"),
                registration.getQueueNo(),
                registration.getStatus(),
                statusLabel(registration.getStatus()),
                triageResult.map(TriageResult::getId).orElse(null)
        );
    }

    private Optional<TriageResult> latestConfirmedTriage(Registration registration) {
        return triageResultRepository.findTopByPatientIdAndStatusOrderByCreatedAtDesc(
                registration.getPatient().getId(), "CONFIRMED"
        );
    }

    private Doctor requireOutpatientDoctor(DoctorAccount account) {
        if (!"doctor".equals(account.getRoleId())) {
            throw new BusinessException(403, "仅门诊医生可访问患者队列");
        }
        Doctor doctor = account.getLinkedDoctor();
        if (doctor == null) {
            throw new BusinessException(403, "医生账号未关联门诊医生");
        }
        return doctor;
    }

    private Comparator<DoctorPatientQueueResponse> queueComparator() {
        return Comparator
                .comparingInt((DoctorPatientQueueResponse item) -> riskWeight(item.riskLevel())).reversed()
                .thenComparing(DoctorPatientQueueResponse::queueNo, Comparator.nullsLast(String::compareTo));
    }

    private int riskWeight(String riskLevel) {
        if (riskLevel == null) return 0;
        if (riskLevel.contains("高")) return 3;
        if (riskLevel.contains("中")) return 2;
        if (riskLevel.contains("低")) return 1;
        return 0;
    }

    private String chiefComplaint(Registration registration, TriageResult triageResult) {
        if (registration.getSymptomDescription() != null && !registration.getSymptomDescription().isBlank()) {
            return registration.getSymptomDescription();
        }
        if (triageResult != null && triageResult.getSymptomDescription() != null) {
            return triageResult.getSymptomDescription();
        }
        return "暂无主诉";
    }

    private String riskReminder(TriageResult triageResult) {
        if (triageResult == null) {
            return "暂无 AI 分诊风险提醒";
        }
        return "AI 提示该患者为" + triageResult.getRiskLevel() + "，" + triageResult.getReason();
    }

    private String statusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "PENDING" -> "待就诊";
            case "CHECKED_IN" -> "已签到";
            case "IN_PROGRESS" -> "就诊中";
            case "COMPLETED" -> "已完成";
            case "CANCELLED" -> "已取消";
            case "NO_SHOW" -> "爽约";
            case "SKIPPED" -> "已跳过";
            default -> status;
        };
    }
}

