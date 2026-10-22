package com.cloudbrain.training;

import com.cloudbrain.attachment.repository.ExamAttachmentRepository;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.examai.ExamMediaService;
import com.cloudbrain.examai.ExamWorkflowService;
import com.cloudbrain.common.internal.client.AiInternalClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Security and idempotence checks for the real-visit capture entry point.
 * These tests intentionally stop before the asynchronous worker: the worker
 * has its own privacy and AI contract tests, while this class verifies the
 * HTTP-facing service boundary cannot be bypassed.
 */
class TrainingCaptureSecurityTest {
    private final ObjectMapper json = new ObjectMapper();
    private final TrainingCaseRepository cases = mock(TrainingCaseRepository.class);
    private final TrainingAttemptRepository attempts = mock(TrainingAttemptRepository.class);
    private final TrainingAnswerRepository answers = mock(TrainingAnswerRepository.class);
    private final TrainingEventRepository events = mock(TrainingEventRepository.class);
    private final TrainingInviteRepository invites = mock(TrainingInviteRepository.class);
    private final TrainingStudents students = mock(TrainingStudents.class);
    private final ExamWorkflowService workflow = mock(ExamWorkflowService.class);
    private final ExamAttachmentRepository attachments = mock(ExamAttachmentRepository.class);
    private final ExamMediaService media = mock(ExamMediaService.class);
    private final PlatformTransactionManager tm = mock(PlatformTransactionManager.class);
    private final TrainingCaseStageRepository stages = mock(TrainingCaseStageRepository.class);
    private final TrainingStageAnswerRepository stageAnswers = mock(TrainingStageAnswerRepository.class);
    private final StagedCaseBuilder builder = mock(StagedCaseBuilder.class);
    private final AiInternalClient ai = mock(AiInternalClient.class);
    private final TrainingCaptureJobRepository captureJobs = mock(TrainingCaptureJobRepository.class);
    private final TrainingCaptureEventRepository captureEvents = mock(TrainingCaptureEventRepository.class);
    private final TrainingVisitReader visits = mock(TrainingVisitReader.class);
    private final TrainingService service = new TrainingService(cases, attempts, answers, events, invites, students,
            workflow, attachments, media, stages, stageAnswers, builder, ai, json, tm);

    private DoctorAccount outpatient;
    private DoctorAccount examDoctor;
    private Doctor linkedDoctor;

    @BeforeEach
    void setUp() {
        when(tm.getTransaction(any(TransactionDefinition.class))).thenReturn(new SimpleTransactionStatus());
        ReflectionTestUtils.setField(service, "captureJobs", captureJobs);
        ReflectionTestUtils.setField(service, "captureEvents", captureEvents);
        ReflectionTestUtils.setField(service, "visits", visits);
        linkedDoctor = mock(Doctor.class);
        when(linkedDoctor.getId()).thenReturn(42L);
        outpatient = account(7L, "doctor");
        when(outpatient.getLinkedDoctor()).thenReturn(linkedDoctor);
        examDoctor = account(8L, "exam");
    }

    @Test
    void onlyEnabledOutpatientDoctorWithLinkedProfileMayStartCapture() {
        assertThatThrownBy(() -> service.startCapture(examDoctor, new TrainingService.CaptureRequest(101L)))
                .isInstanceOf(com.cloudbrain.common.BusinessException.class)
                .hasMessageContaining("只有门诊医生");

        DoctorAccount unlinked = account(9L, "doctor");
        assertThatThrownBy(() -> service.startCapture(unlinked, new TrainingService.CaptureRequest(101L)))
                .isInstanceOf(com.cloudbrain.common.BusinessException.class)
                .hasMessageContaining("未关联执业医生档案");

        when(outpatient.getEnabled()).thenReturn(false);
        assertThatThrownBy(() -> service.startCapture(outpatient, new TrainingService.CaptureRequest(101L)))
                .isInstanceOf(com.cloudbrain.common.BusinessException.class)
                .hasMessageContaining("只有门诊医生");
    }

    @Test
    void rejectsVisitThatIsNotOwnedOrCompletedBeforeReadingSources() {
        when(visits.ownsCompletedVisit(42L, 101L)).thenReturn(false);
        assertThatThrownBy(() -> service.startCapture(outpatient, new TrainingService.CaptureRequest(101L)))
                .isInstanceOf(com.cloudbrain.common.BusinessException.class)
                .hasMessageContaining("自己负责且已完成");
        verify(visits, never()).sourceVisit(anyLong(), anyLong());
    }

    @Test
    void missingStagesBlockCaptureWithActionableReason() {
        when(visits.ownsCompletedVisit(42L, 101L)).thenReturn(true);
        TrainingVisitReader.SourceVisit source = source(List.of("已确认影像", "已完成检验"), 0, 0, 0, 0);
        when(visits.sourceVisit(42L, 101L)).thenReturn(Optional.of(source));

        assertThatThrownBy(() -> service.startCapture(outpatient, new TrainingService.CaptureRequest(101L)))
                .isInstanceOf(com.cloudbrain.common.BusinessException.class)
                .hasMessageContaining("已确认影像")
                .hasMessageContaining("已完成检验");
        verify(captureJobs, never()).saveAndFlush(any());
    }

    @Test
    void repeatedCaptureForSameVisitReturnsExistingRunningJob() {
        when(visits.ownsCompletedVisit(42L, 101L)).thenReturn(true);
        TrainingVisitReader.SourceVisit source = source(List.of(), 1, 1, 1, 1);
        when(visits.sourceVisit(42L, 101L)).thenReturn(Optional.of(source));
        TrainingCaptureJob existing = new TrainingCaptureJob(101L, 7L);
        ReflectionTestUtils.setField(existing, "id", 55L);
        existing.progress(TrainingCaptureJob.READY_FOR_REVIEW, "等待医生复核", 100);
        when(visits.lockCompletedVisit(42L, 101L)).thenReturn(true);
        when(captureJobs.findFirstByRegistrationIdAndDoctorAccountIdAndStatusInOrderByIdDesc(eq(101L), eq(7L), anySet()))
                .thenReturn(Optional.of(existing));
        when(captureJobs.findByIdAndDoctorAccountId(55L, 7L)).thenReturn(Optional.of(existing));
        when(captureEvents.findByJobIdOrderByIdAsc(55L)).thenReturn(List.of());

        TrainingService.CaptureJobView first = service.startCapture(outpatient, new TrainingService.CaptureRequest(101L));
        TrainingService.CaptureJobView second = service.startCapture(outpatient, new TrainingService.CaptureRequest(101L));

        assertThat(first.captureJobId()).isEqualTo(55L);
        assertThat(second.captureJobId()).isEqualTo(55L);
        assertThat(second.status()).isEqualTo(TrainingCaptureJob.READY_FOR_REVIEW);
        verify(captureJobs, never()).saveAndFlush(any());
    }

    @Test
    void privacyTokensNeverStoreRawIdentifiersAndRejectGeneratedReferences() {
        var privacy = TrainingPrivacy.tokens("张三", "13800001234", "student-001", "REG-101");
        assertThat(json.valueToTree(privacy).toString()).doesNotContain("张三", "13800001234", "student-001", "REG-101");
        assertThat(TrainingPrivacy.contains(privacy, "患者张三，电话 138 0000 1234")).isTrue();
        assertThat(TrainingPrivacy.unsafe("媒体路径: training/orders/101/image.png")).isTrue();
        assertThat(TrainingPrivacy.unsafe("病例已脱敏，无内部引用")).isFalse();
    }

    @Test
    void recoveryMarksOnlyNonTerminalCaptureJobsFailed() {
        TrainingCaptureJob queued = new TrainingCaptureJob(101L, 7L);
        TrainingCaptureJob processing = new TrainingCaptureJob(102L, 7L);
        processing.progress(TrainingCaptureJob.AI_PROCESSING, "AI 脱敏", 70);
        TrainingCaptureJob ready = new TrainingCaptureJob(103L, 7L);
        ready.progress(TrainingCaptureJob.READY_FOR_REVIEW, "等待医生复核", 100);
        // A rolling restart must not claim a live job from another instance.
        // These two rows represent jobs whose heartbeat stopped before the
        // recovery grace period.
        ReflectionTestUtils.setField(queued, "updatedAt", LocalDateTime.now().minusMinutes(20));
        ReflectionTestUtils.setField(processing, "updatedAt", LocalDateTime.now().minusMinutes(20));
        when(captureJobs.failExpired(any(), any())).thenAnswer(invocation -> {
            queued.fail("服务重启中断了采集任务，请重新发起");
            processing.fail("服务重启中断了采集任务，请重新发起");
            return 2;
        });

        service.recoverCaptureJobs();

        assertThat(queued.getStatus()).isEqualTo(TrainingCaptureJob.FAILED);
        assertThat(processing.getStatus()).isEqualTo(TrainingCaptureJob.FAILED);
        assertThat(ready.getStatus()).isEqualTo(TrainingCaptureJob.READY_FOR_REVIEW);
        assertThat(queued.getFailureReason()).contains("服务重启");
    }

    @Test
    void activeLeaseBelongsToItsWorkerAndIsNotConsideredAbandoned() {
        TrainingCaptureJob active = new TrainingCaptureJob(104L, 7L);
        active.progress(TrainingCaptureJob.AI_PROCESSING, "AI 脱敏", 70);
        ReflectionTestUtils.setField(active, "workerToken", "instance-a");
        ReflectionTestUtils.setField(active, "leaseExpiresAt", LocalDateTime.now().plusMinutes(20));

        assertThat(active.ownedBy("instance-a")).isTrue();
        assertThat(active.ownedBy("instance-b")).isFalse();
    }

    @Test
    void deidentifiedRewritePreservesNumbersUnitsFlagsAndNegations() {
        String source = "血红蛋白 12.5 g/dL，WBC 3.2×10^9/L，结果 HIGH；影像未见胸腔积液，报告显示依据检验。";
        String output = "血红蛋白 12.5 g/dL，WBC 3.2×10^9/L，结果 HIGH；影像未见胸腔积液，检验结果显示。";
        TrainingService.validateDeidentifiedFidelity(source, output);
    }

    @Test
    void deidentifiedRewriteRejectsDroppedUnitFlagNegationAndInventedClinicalFacts() {
        assertThatThrownBy(() -> TrainingService.validateDeidentifiedFidelity(
                "WBC 3.2 mmol/L，结果 HIGH；影像未见积液。", "WBC 3.2，结果异常；影像显示积液。"))
                .isInstanceOf(com.cloudbrain.common.BusinessException.class);
        assertThatThrownBy(() -> TrainingService.validateDeidentifiedFidelity(
                "患者已完成检查。", "患者已完成检查，诊断为肺炎，2026-10-08 复查。"))
                .isInstanceOf(com.cloudbrain.common.BusinessException.class);
    }

    @Test
    void controlledFailureKeepsDeidentifyValidationReasonsInsteadOfTimeout() {
        assertThat(service.controlledCaptureFailure("AI 脱敏重写与输出复核",
                new com.cloudbrain.common.BusinessException("AI 脱敏结果未保留数值：3.2")))
                .contains("AI 输出关键事实未保留").doesNotContain("或超时");
        assertThat(service.controlledCaptureFailure("AI 脱敏重写与输出复核",
                new com.cloudbrain.common.BusinessException("AI 脱敏结果新增了诊断性结论")))
                .contains("AI 输出新增了来源没有的内容");
        assertThat(service.controlledCaptureFailure("AI 脱敏重写与输出复核",
                new com.cloudbrain.common.BusinessException("AI 脱敏结果关键字段关系未保留：LAB_METRIC_1")))
                .contains("AI 输出关键字段关系未保留");
        assertThat(service.controlledCaptureFailure("AI 脱敏重写与输出复核",
                new com.cloudbrain.common.BusinessException("AI 脱敏结果未保留否定关系")))
                .contains("AI 输出未保留否定关系");
        assertThat(service.controlledCaptureFailure("AI 脱敏重写与输出复核",
                new com.cloudbrain.common.BusinessException("未知错误")))
                .contains("或超时");
    }

    private static DoctorAccount account(Long id, String role) {
        DoctorAccount d = mock(DoctorAccount.class);
        when(d.getId()).thenReturn(id);
        when(d.getRoleId()).thenReturn(role);
        when(d.getEnabled()).thenReturn(true);
        return d;
    }

    private static TrainingVisitReader.SourceVisit source(List<String> missing, int exams, int confirmedExams,
                                                            int labs, int completedLabs) {
        return new TrainingVisitReader.SourceVisit(101L, "脱敏患者", 45, "F", LocalDate.of(2026, 10, 8),
                "呼吸科", "COMPLETED", true, true, exams, confirmedExams, labs, completedLabs, missing);
    }
}
