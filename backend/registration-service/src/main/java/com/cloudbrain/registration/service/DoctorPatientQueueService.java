package com.cloudbrain.registration.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.AiInternalClient;
import com.cloudbrain.common.internal.client.NotificationInternalClient;
import com.cloudbrain.common.internal.client.OutpatientInternalClient;
import com.cloudbrain.common.internal.client.PrescriptionInternalClient;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.registration.domain.Registration;
import com.cloudbrain.registration.dto.DoctorPatientDetailResponse;
import com.cloudbrain.registration.dto.DoctorPatientInfoResponse;
import com.cloudbrain.registration.dto.DoctorPatientQueueResponse;
import com.cloudbrain.registration.dto.DoctorRegistrationCompleteRequest;
import com.cloudbrain.registration.dto.RegistrationResponse;
import com.cloudbrain.registration.dto.VisitActionsResponse;
import com.cloudbrain.registration.repository.RegistrationRepository;
import com.cloudbrain.common.triage.TriageContracts;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class DoctorPatientQueueService {

    private final RegistrationRepository registrationRepository;
    private final OutpatientInternalClient outpatientInternalClient;
    private final PrescriptionInternalClient prescriptionInternalClient;
    private final NotificationInternalClient notificationInternalClient;
    private final AiInternalClient aiInternalClient;

    @Autowired
    public DoctorPatientQueueService(RegistrationRepository registrationRepository,
                                     OutpatientInternalClient outpatientInternalClient,
                                     PrescriptionInternalClient prescriptionInternalClient,
                                     NotificationInternalClient notificationInternalClient,
                                     AiInternalClient aiInternalClient) {
        this.registrationRepository = registrationRepository;
        this.outpatientInternalClient = outpatientInternalClient;
        this.prescriptionInternalClient = prescriptionInternalClient;
        this.notificationInternalClient = notificationInternalClient;
        this.aiInternalClient = aiInternalClient;
    }

    /** Without triage handoff (tests). */
    public DoctorPatientQueueService(RegistrationRepository registrationRepository,
                                     OutpatientInternalClient outpatientInternalClient,
                                     PrescriptionInternalClient prescriptionInternalClient,
                                     NotificationInternalClient notificationInternalClient) {
        this(registrationRepository, outpatientInternalClient, prescriptionInternalClient, notificationInternalClient, null);
    }

    @Transactional(readOnly = true)
    public List<DoctorPatientQueueResponse> todayList(DoctorAccount account) {
        Doctor doctor = requireOutpatientDoctor(account);
        List<Registration> today = registrationRepository.findByDoctorIdAndVisitDateOrderByQueueNoAsc(doctor.getId(), LocalDate.now());
        Map<Long, TriageContracts.Handoff> triage = triageFor(today);
        return today.stream()
                .map(r -> toQueueResponse(r, r.getTriageResultId() == null ? null : triage.get(r.getTriageResultId())))
                .sorted(queueComparator())
                .toList();
    }

    /**
     * Returns the doctor's completed visits from the requested recent window
     * for the medical-history page.  The window is calendar-day based and is
     * capped at seven days so this endpoint cannot become an unrestricted
     * historical patient directory.  Today's queue semantics remain unchanged.
     */
    @Transactional(readOnly = true)
    public List<DoctorPatientQueueResponse> recentHistory(DoctorAccount account, Integer requestedDays) {
        Doctor doctor = requireOutpatientDoctor(account);
        int days = requestedDays == null ? 7 : requestedDays;
        if (days < 1 || days > 7) {
            throw new BusinessException(400, "病历查询范围只能是 1-7 天");
        }
        LocalDate today = LocalDate.now();
        LocalDate from = today.minusDays(days - 1L);
        List<Registration> completed = registrationRepository
                .findByDoctorIdAndVisitDateBetweenAndStatusOrderByVisitDateDescQueueNoAsc(
                        doctor.getId(), from, today, "COMPLETED");
        Map<Long, TriageContracts.Handoff> triage = triageFor(completed);
        return completed.stream()
                .map(r -> toQueueResponse(r, r.getTriageResultId() == null ? null : triage.get(r.getTriageResultId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public DoctorPatientDetailResponse detail(DoctorAccount account, Long registrationId) {
        Doctor doctor = requireOutpatientDoctor(account);
        Registration registration = requireOwnedRegistration(registrationId, doctor);
        Long patientId = registration.getPatient().getId();
        TriageContracts.Handoff triage = registration.getTriageResultId() == null ? null : triageFor(List.of(registration)).get(registration.getTriageResultId());
        return new DoctorPatientDetailResponse(
                DoctorPatientInfoResponse.of(registration.getPatient()),
                RegistrationResponse.of(registration),
                triage == null ? null : TriageSummary.of(triage),
                riskReminder(triage),
                recentMedicalRecords(patientId),
                recentPrescriptions(patientId),
                visitActions(registration)
        );
    }

    @Transactional
    public DoctorPatientDetailResponse completeVisit(DoctorAccount account, DoctorRegistrationCompleteRequest request) {
        Doctor doctor = requireOutpatientDoctor(account);
        Long registrationId = request == null ? null : request.registrationId();
        if (registrationId == null) {
            throw new BusinessException(400, "registrationId 不能为空");
        }
        Registration registration = requireOwnedRegistration(registrationId, doctor);
        if ("COMPLETED".equals(registration.getStatus())) {
            throw new BusinessException(400, "\u672c\u6b21\u95e8\u8bca\u5df2\u786e\u8ba4\u5b8c\u6210\uff0c\u4e0d\u80fd\u91cd\u590d\u786e\u8ba4");
        }
        if ("CANCELLED".equals(registration.getStatus())) {
            throw new BusinessException(400, "\u5df2\u53d6\u6d88\u7684\u6302\u53f7\u4e0d\u80fd\u8fdb\u884c\u95e8\u8bca\u786e\u8ba4");
        }
        if ("PENDING".equals(registration.getStatus())) {
            registration.startVisit();
            registrationRepository.save(registration);
        } else if (!"IN_PROGRESS".equals(registration.getStatus())) {
            throw new BusinessException(400, "仅就诊中的患者可进行门诊确认");
        }
        OutpatientInternalClient.MedicalRecordStatus recordStatus = medicalRecordStatus(registration.getId());
        if (recordStatus == null || !recordStatus.hasMedicalRecord()) {
            throw new BusinessException(400, "请先保存正式病历后再进行门诊确认");
        }
        OutpatientInternalClient.CopilotCompletionStatus copilot = copilotStatus(registration, doctor, request);
        if (copilot != null && !copilot.allowed()) {
            throw new BusinessException(400, copilot.reason() == null ? "请先确认高风险提醒" : copilot.reason());
        }
        registration.completeVisit();
        registrationRepository.save(registration);
        outpatientInternalClient.completeCopilotSession(registration.getId(), doctor.getId(), request.copilotSessionId());
        createVisitCompletedNotification(registration);
        return detail(account, registration.getId());
    }

    private OutpatientInternalClient.CopilotCompletionStatus copilotStatus(Registration registration, Doctor doctor, DoctorRegistrationCompleteRequest request) {
        try {
            return outpatientInternalClient.copilotCompletionStatus(
                    registration.getId(),
                    doctor.getId(),
                    request == null ? null : request.copilotSessionId(),
                    request == null ? null : request.confirmedDraftId(),
                    request == null ? null : request.highRiskAlertIds()
            );
        } catch (RuntimeException failure) {
            // Completion must fail closed: if the copilot service cannot validate
            // high-risk alerts, the registration cannot be marked completed.
            throw new BusinessException(503, "无法校验接诊风险提醒，请稍后重试");
        }
    }

    private Registration requireOwnedRegistration(Long registrationId, Doctor doctor) {
        Registration registration = registrationRepository.findById(registrationId)
                .orElseThrow(() -> new BusinessException(404, "挂号记录不存在"));
        if (!registration.getDoctor().getId().equals(doctor.getId())) {
            throw new BusinessException(403, "无权访问该患者挂号记录");
        }
        return registration;
    }

    private VisitActionsResponse visitActions(Registration registration) {
        OutpatientInternalClient.MedicalRecordStatus recordStatus = medicalRecordStatus(registration.getId());
        PrescriptionInternalClient.PrescriptionStatus prescriptionStatus = prescriptionStatus(registration.getId());
        boolean hasMedicalRecord = recordStatus != null && recordStatus.hasMedicalRecord();
        boolean hasPrescription = prescriptionStatus != null && prescriptionStatus.hasPrescription();
        String status = registration.getStatus();
        boolean pending = "PENDING".equals(status);
        boolean inProgress = "IN_PROGRESS".equals(status);
        boolean readonly = "COMPLETED".equals(status) || "CANCELLED".equals(status);

        return new VisitActionsResponse(
                pending,
                inProgress && !readonly,
                inProgress && !readonly,
                inProgress && !readonly,
                inProgress && hasMedicalRecord && !hasPrescription && !readonly,
                inProgress && hasMedicalRecord && !readonly,
                readonly,
                recordStatus == null ? null : recordStatus.currentMedicalRecordId(),
                prescriptionStatus == null ? null : prescriptionStatus.currentPrescriptionId()
        );
    }

    /**
     * What the doctor sees from the patient's pre-visit AI triage. It is a reference only: the risk level comes from
     * the triage assistant or, for warning signs, from the code-side rules, and is not a diagnosis.
     */
    public record TriageSummary(Long triageId, String riskLevel, String recommendedDepartment, String basis,
                                String symptomDescription, String duration, boolean redFlag, String source,
                                java.time.LocalDateTime createdAt) {
        static TriageSummary of(TriageContracts.Handoff h) {
            String source = h.redFlag() ? "紧急警示信号规则（未调用模型）" : h.modelUsed() ? "AI 分诊（大模型）" : "AI 分诊（本地规则）";
            return new TriageSummary(h.triageId(), h.riskLevel(), h.recommendedDepartment(), h.basis(),
                    h.symptomDescription(), h.duration(), h.redFlag(), source, h.createdAt());
        }
    }

    static String riskReminder(TriageContracts.Handoff triage) {
        if (triage == null) return "患者未经 AI 分诊或分诊未关联本次挂号";
        if (triage.redFlag()) return "分诊时命中紧急警示信号，请优先评估：" + Objects.toString(triage.basis(), "");
        if (triage.riskLevel() != null && triage.riskLevel().contains("高")) return "AI 分诊评估为高风险，请优先评估";
        return "AI 分诊评估为" + Objects.toString(triage.riskLevel(), "未评估") + "，仅供参考";
    }

    /** Linked triage per registration, checked against each registration's patient by ai-service. */
    private Map<Long, TriageContracts.Handoff> triageFor(List<Registration> registrations) {
        List<TriageContracts.Ref> refs = registrations.stream().filter(r -> r.getTriageResultId() != null)
                .map(r -> new TriageContracts.Ref(r.getTriageResultId(), r.getPatient().getId())).toList();
        if (refs.isEmpty() || aiInternalClient == null) return Map.of();
        try {
            List<TriageContracts.Handoff> found = aiInternalClient.triageHandoffs(refs);
            return found == null ? Map.of() : found.stream().filter(TriageContracts.Handoff::confirmed)
                    .collect(Collectors.toMap(TriageContracts.Handoff::triageId, Function.identity(), (a, b) -> a));
        } catch (RuntimeException ignored) {
            // The queue still works without triage; the doctor then sees "未评估".
            return Map.of();
        }
    }

    private DoctorPatientQueueResponse toQueueResponse(Registration registration, TriageContracts.Handoff triage) {
        return new DoctorPatientQueueResponse(
                registration.getId(),
                registration.getPatient().getId(),
                registration.getPatient().getName(),
                registration.getPatient().getAge(),
                registration.getPatient().getGender(),
                chiefComplaint(registration),
                triage == null || triage.riskLevel() == null ? "未评估" : triage.riskLevel(),
                registration.getQueueNo(),
                registration.getStatus(),
                statusLabel(registration.getStatus()),
                triage == null ? null : triage.triageId()
        );
    }

    private List<OutpatientInternalClient.MedicalRecordSummary> recentMedicalRecords(Long patientId) {
        try {
            return outpatientInternalClient.recentMedicalRecords(patientId, 10);
        } catch (RuntimeException ignored) {
            return List.of();
        }
    }

    private List<PrescriptionInternalClient.PrescriptionSummary> recentPrescriptions(Long patientId) {
        try {
            return prescriptionInternalClient.recentPrescriptions(patientId, 10);
        } catch (RuntimeException ignored) {
            return List.of();
        }
    }

    private OutpatientInternalClient.MedicalRecordStatus medicalRecordStatus(Long registrationId) {
        try {
            return outpatientInternalClient.registrationMedicalRecordStatus(registrationId);
        } catch (RuntimeException ignored) {
            return new OutpatientInternalClient.MedicalRecordStatus(registrationId, false, null);
        }
    }

    private PrescriptionInternalClient.PrescriptionStatus prescriptionStatus(Long registrationId) {
        try {
            return prescriptionInternalClient.registrationPrescriptionStatus(registrationId);
        } catch (RuntimeException ignored) {
            return new PrescriptionInternalClient.PrescriptionStatus(registrationId, false, null, null);
        }
    }

    private void createVisitCompletedNotification(Registration registration) {
        try {
            notificationInternalClient.create(new NotificationInternalClient.CreateNotificationRequest(
                    "PATIENT",
                    registration.getPatient().getId(),
                    "OUTPATIENT_VISIT_COMPLETED",
                    "门诊已确认完成",
                    "您本次" + registration.getDepartment().getName() + "门诊已确认完成。"
            ));
        } catch (RuntimeException ignored) {
            // Notification delivery is best-effort; visit completion must not be rolled back by notification failures.
        }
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

    private String chiefComplaint(Registration registration) {
        if (registration.getSymptomDescription() != null && !registration.getSymptomDescription().isBlank()) {
            return registration.getSymptomDescription();
        }
        return "暂无主诉";
    }

    private String statusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "PENDING" -> "待就诊";
            case "IN_PROGRESS" -> "就诊中";
            case "COMPLETED" -> "已完成";
            case "CANCELLED" -> "已取消";
            case "NO_SHOW" -> "爽约";
            case "CHECKED_IN" -> "已签到";
            case "SKIPPED" -> "已跳过";
            default -> status;
        };
    }
}
