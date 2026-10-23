package com.cloudbrain.examai;

import com.cloudbrain.attachment.repository.ExamAttachmentRepository;
import com.cloudbrain.attachment.service.AttachmentStorageService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.examai.ExamAiContracts.*;
import com.cloudbrain.common.internal.client.AiInternalClient;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.examorder.domain.ExamOrder;
import com.cloudbrain.examorder.repository.ExamOrderRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ExamWorkflowServiceTest {
    final ExamAiTaskRepository tasks=mock(ExamAiTaskRepository.class);
    final ExamOrderRepository orders=mock(ExamOrderRepository.class);
    final AiInternalClient ai=mock(AiInternalClient.class);
    final PlatformTransactionManager tm=mock(PlatformTransactionManager.class);
    final ExamWorkflowService service=new ExamWorkflowService(tasks,orders,mock(ExamAttachmentRepository.class),mock(ExamMediaService.class),mock(AttachmentStorageService.class),ai,new ObjectMapper(),tm);
    final DoctorAccount doctor=mock(DoctorAccount.class);
    @BeforeEach void init() {
        when(tm.getTransaction(any(TransactionDefinition.class))).thenReturn(new SimpleTransactionStatus());
        when(doctor.getRoleId()).thenReturn("exam");when(doctor.getEnabled()).thenReturn(true);
        ExamOrder o=mock(ExamOrder.class);when(o.getStatus()).thenReturn("PROCESSING");when(orders.lock(1L)).thenReturn(Optional.of(o));
    }
    @AfterEach void cleanup(){service.stop();}
    @Test void selectedAttachmentsNeedNoDoctorWrittenPrompt() {
        var selection=new Selection(9L,List.of(),"ORIGINAL_IMAGE","","肉眼确认的器官");
        for(String scope:Arrays.asList(null,""," ")) {
            var input=new ExamWorkflowService.Start(List.of(selection),scope,"");
            ExamWorkflowService.validateSelections(input);
            assertThat(ExamWorkflowService.resolvedScope("ABDOMINAL_US",input))
                    .contains("腹部超声","1个附件","不代表检查完整");
        }
        var legacy=new ExamWorkflowService.Start(List.of(selection),"仅脑窗，未提供骨窗","");
        assertThat(ExamWorkflowService.resolvedScope("HEAD_CT",legacy)).isEqualTo(legacy.scope());
        assertThatThrownBy(() -> ExamWorkflowService.validateSelections(new ExamWorkflowService.Start(List.of(),null,"")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> ExamWorkflowService.validateSelections(new ExamWorkflowService.Start(List.of(selection),"x".repeat(2001),"")))
                .isInstanceOf(BusinessException.class);
    }
    @Test void manualSubmissionNeverCallsAiAndRejectsLegacyText() {
        assertThat(service.acceptedText(1L,null,"")).isNull();
        assertThatThrownBy(() -> service.acceptedText(1L,null,"legacy normal report")).isInstanceOf(BusinessException.class);
        verifyNoInteractions(ai,tasks);
    }
    @Test void rejectsForeignDraftAndUnadoptedDraft() {
        ExamAiTask foreign=new ExamAiTask(2L,1L,"REPORT","HEAD_CT",1L,1,"hash","[]","scope","context");
        when(tasks.findById(8L)).thenReturn(Optional.of(foreign));
        assertThatThrownBy(() -> service.acceptedText(1L,8L,"")).isInstanceOf(BusinessException.class).hasMessageContaining("当前订单");
        ExamAiTask stale=new ExamAiTask(1L,1L,"REPORT","HEAD_CT",1L,1,"hash","[]","scope","context");stale.state("STALE");
        when(tasks.findById(8L)).thenReturn(Optional.of(stale));
        assertThatThrownBy(() -> service.acceptedText(1L,8L,"")).hasMessageContaining("过期");
    }
    @Test void rejectWrongRoleBeforeReadingAttachments() {
        when(doctor.getRoleId()).thenReturn("lab");
        assertThatThrownBy(() -> service.preview(doctor,1L,9L,1)).isInstanceOf(BusinessException.class);
        verifyNoInteractions(orders);
    }
    @Test void restartFailsInterruptedJobsWithoutGeneratingReports() {
        ExamAiTask interrupted=new ExamAiTask(1L,1L,"ANALYSIS","HEAD_CT",null,0,"hash","[]","scope","context");
        when(tasks.findByStatusIn(anyList())).thenReturn(List.of(interrupted));service.recover();
        assertThat(interrupted.getStatus()).isEqualTo("FAILED");verifyNoInteractions(ai);
    }
    @Test void physicianReviewCannotReferenceAnotherAttachmentOrRebrandReport() {
        var sources=List.of(new Source("9:1",9L,1,"EXISTING_REPORT","",""));
        Finding wrongRef=new Finding("brain","ABNORMAL","finding","","MODEL_OBSERVATION",List.of("999:1"),"");
        Finding rebrand=new Finding("brain","ABNORMAL","finding","","MODEL_OBSERVATION",List.of("9:1"),"");
        assertThatThrownBy(() -> ExamWorkflowService.validateReview(List.of(wrongRef),sources)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> ExamWorkflowService.validateReview(List.of(rebrand),sources)).isInstanceOf(BusinessException.class);
        ExamWorkflowService.validateReview(List.of(new Finding("brain","NOT_EVALUABLE","not supplied","","DOCTOR",List.of(),"missing")),sources);
    }
    @Test void validatesConfirmedChestLesionCoordinates() {
        var sources=List.<Source>of();
        var location=new Lesion3d("L1","LUNG","LEFT","左肺上叶",
                new Coordinates(.24,.54,.12),"最大径约 7 mm","随访","DOCTOR_CONFIRMED","CONFIRMED");
        var valid=new Finding("左肺上叶","ABNORMAL","结节样高密度影","","DOCTOR",List.of(),"",location);
        ExamWorkflowService.validateReview(List.of(valid),sources,"CHEST_CT");

        var outOfRange=new Lesion3d("L1","LUNG","LEFT","左肺上叶",
                new Coordinates(1.1,.54,.12),"","","DOCTOR_CONFIRMED","CONFIRMED");
        assertThatThrownBy(() -> ExamWorkflowService.validateReview(
                List.of(new Finding("左肺上叶","ABNORMAL","结节样高密度影","","DOCTOR",List.of(),"",outOfRange)), sources, "CHEST_CT"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("三维病灶");
        assertThatThrownBy(() -> ExamWorkflowService.validateReview(List.of(valid),sources,"HEAD_CT"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("胸部 CT");
    }
    static List<ImageInput> images(int n) {
        List<ImageInput> list=new ArrayList<>();
        for(int i=0;i<n;i++) list.add(new ImageInput(new Source("9:"+i,9L,i,"ORIGINAL_IMAGE","",""),"data:image/png;base64,AA==",""));
        return list;
    }
    @Test void batchesRunConcurrentlyButKeepImageOrderAndSumProgress() throws Exception {
        ExamAiTask task=new ExamAiTask(1L,1L,"ANALYSIS","HEAD_CT",null,0,"hash","[]","scope","context");
        var running=new java.util.concurrent.atomic.AtomicInteger(); var peak=new java.util.concurrent.atomic.AtomicInteger();
        when(ai.analyzeExam(any(AnalysisRequest.class),any())).thenAnswer(inv -> {
            AnalysisRequest r=inv.getArgument(0); java.util.function.IntConsumer p=inv.getArgument(1);
            peak.accumulateAndGet(running.incrementAndGet(),Math::max);
            String first=r.images().get(0).source().ref();
            // Earlier batches finish last, so any completion-order merge would be visible.
            Thread.sleep(first.equals("9:0")?150:first.equals("9:6")?80:10);
            p.accept(10*r.images().size());
            running.decrementAndGet();
            return new AnalysisResult(List.of(new Finding("s","ABNORMAL",first,"","MODEL_OBSERVATION",List.of(first),"")),List.of(),List.of());
        });
        var progress=new ExamWorkflowService.LiveProgress();
        List<AnalysisResult> results=service.analyzeBatches(task,images(13),progress);
        assertThat(results).extracting(r -> r.findings().get(0).description()).containsExactly("9:0","9:6","9:12");
        assertThat(peak.get()).isGreaterThan(1).isLessThanOrEqualTo(ExamWorkflowService.BATCH_PARALLELISM);
        assertThat(progress.view().receivedTokens()).isEqualTo(130);
        assertThat(progress.view().batchesDone()).isEqualTo(3);assertThat(progress.view().batchesTotal()).isEqualTo(3);
    }
    @Test void oneFailedBatchFailsTheWholeAnalysis() {
        ExamAiTask task=new ExamAiTask(1L,1L,"ANALYSIS","HEAD_CT",null,0,"hash","[]","scope","context");
        when(ai.analyzeExam(any(AnalysisRequest.class),any())).thenAnswer(inv -> {
            AnalysisRequest r=inv.getArgument(0);
            if(r.images().get(0).source().ref().equals("9:6")) throw new BusinessException("识别结果结构无效，请重试");
            return new AnalysisResult(List.of(),List.of(),List.of());
        });
        assertThatThrownBy(() -> service.analyzeBatches(task,images(12),new ExamWorkflowService.LiveProgress()))
                .isInstanceOf(BusinessException.class).hasMessageContaining("结构无效");
    }
    ExamAiTask parent() throws Exception {
        String hash=HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest("[]".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        ExamAiTask t=new ExamAiTask(1L,1L,"ANALYSIS","HEAD_CT",null,0,hash,"[]","scope","context");t.succeed("{\"sources\":[],\"analysis\":{\"findings\":[],\"qualityIssues\":[],\"missingInformation\":[]}}");
        when(tasks.findById(2L)).thenReturn(Optional.of(t));return t;
    }
    @Test void cannotGenerateWithoutPhysicianConfirmation() throws Exception {
        parent();assertThatThrownBy(() -> service.report(doctor,1L,2L,0)).hasMessageContaining("确认");verifyNoInteractions(ai);
    }
    @Test void changedReviewInvalidatesDraftAndRetainsAuditHistory() throws Exception {
        ExamAiTask p=parent();when(doctor.getId()).thenReturn(3L);
        ExamAiTask draft=new ExamAiTask(1L,1L,"REPORT","HEAD_CT",2L,1,p.getSourceHash(),"[]","scope","context");draft.succeed("{}");
        when(tasks.findByParentId(2L)).thenReturn(List.of(draft));
        Finding f=new Finding("brain","NOT_EVALUABLE","limited","","DOCTOR",List.of(),"");
        service.confirm(doctor,1L,2L,new ExamWorkflowService.Review(0,List.of(f)));
        assertThat(p.getConfirmedVersion()).isEqualTo(1);assertThat(draft.getStatus()).isEqualTo("STALE");
        service.editReview(doctor,1L,2L);
        assertThat(p.getConfirmedJson()).isNull();assertThat(p.getReviewHistoryJson()).contains("limited");
        assertThatThrownBy(() -> service.report(doctor,1L,2L,1)).hasMessageContaining("确认");
    }
    @Test void sourceFingerprintChangeBlocksSubmission() throws Exception {
        ExamAiTask draft=new ExamAiTask(1L,1L,"REPORT","HEAD_CT",2L,1,"old-hash","[]","scope","context");draft.adopt(3L);
        when(tasks.findById(8L)).thenReturn(Optional.of(draft));
        assertThatThrownBy(() -> service.acceptedText(1L,8L,"")).hasMessageContaining("附件已变更");
    }
    @Test void validConfirmedAdoptedDraftCanBeSubmitted() throws Exception {
        ExamAiTask p=parent();p.confirm("[]",3L);
        ExamAiTask draft=new ExamAiTask(1L,1L,"REPORT","HEAD_CT",2L,1,p.getSourceHash(),"[]","scope","context");
        draft.succeed(new ObjectMapper().writeValueAsString(new ReportResult("confirmed","impression","","limited",List.of(),"NO_MATCH")));draft.adopt(3L);
        when(tasks.findById(8L)).thenReturn(Optional.of(draft));
        assertThat(service.acceptedText(1L,8L,"")).contains("confirmed","limited");verifyNoInteractions(ai);
    }
}
