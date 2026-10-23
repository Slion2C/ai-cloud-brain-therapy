package com.cloudbrain.training;

import com.cloudbrain.attachment.domain.ExamAttachment;
import com.cloudbrain.attachment.repository.ExamAttachmentRepository;
import com.cloudbrain.attachment.service.AttachmentStorageService;
import com.cloudbrain.common.examai.ExamAiContracts.*;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.examai.ExamMediaService;
import com.cloudbrain.examai.ExamWorkflowService;
import com.cloudbrain.training.TrainingService.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Single-exam case: images are copied to training/ on creation and the case goes through the same privacy gate as staged cases. */
class ExamCaseFreezeTest {
    final ObjectMapper json=new ObjectMapper().findAndRegisterModules();
    final TrainingCaseRepository cases=mock(TrainingCaseRepository.class);
    final TrainingAttemptRepository attempts=mock(TrainingAttemptRepository.class);
    final TrainingEventRepository events=mock(TrainingEventRepository.class);
    final TrainingStudents students=mock(TrainingStudents.class);
    final ExamWorkflowService workflow=mock(ExamWorkflowService.class);
    final ExamAttachmentRepository attachments=mock(ExamAttachmentRepository.class);
    final AttachmentStorageService storage=mock(AttachmentStorageService.class);
    final ExamMediaService media=mock(ExamMediaService.class);
    final PlatformTransactionManager tm=mock(PlatformTransactionManager.class);
    final StagedCaseBuilder builder=new StagedCaseBuilder(mock(TrainingVisitReader.class),workflow,attachments,storage,media,json);
    final TrainingService service=new TrainingService(cases,attempts,mock(TrainingAnswerRepository.class),events,mock(TrainingInviteRepository.class),
            students,workflow,attachments,media,mock(TrainingCaseStageRepository.class),mock(TrainingStageAnswerRepository.class),builder,
            mock(com.cloudbrain.common.internal.client.AiInternalClient.class),json,tm);
    final DoctorAccount teacher=TrainingServiceTest.account(8L,"exam");
    final DoctorAccount student=TrainingServiceTest.account(5L,"student");
    TrainingCase saved;

    @BeforeEach void init() {
        when(tm.getTransaction(any(TransactionDefinition.class))).thenReturn(new SimpleTransactionStatus());
        ExamAttachment file=mock(ExamAttachment.class);
        when(file.getOrderId()).thenReturn(11L); when(file.isReady()).thenReturn(true);
        when(file.getBucketName()).thenReturn("exam"); when(file.getObjectKey()).thenReturn("orders/11/ct.png"); when(file.getMimeType()).thenReturn("image/png");
        when(attachments.findById(31L)).thenReturn(Optional.of(file));
        when(media.preview(eq("exam"),startsWith("training/"),eq("image/png"),anyInt())).thenReturn(new ExamMediaService.Preview(2,2,"data:image/png;base64,AA",""));
        when(cases.saveAndFlush(any())).thenAnswer(i -> { saved=i.getArgument(0); ReflectionTestUtils.setField(saved,"id",70L); return saved; });
        when(cases.findById(70L)).thenAnswer(i -> Optional.ofNullable(saved));
        when(attempts.saveAndFlush(any())).thenAnswer(i -> { TrainingAttempt a=i.getArgument(0); ReflectionTestUtils.setField(a,"id",40L); return a; });
        snapshot("右肺上叶结节");
    }
    /** Two pages of one attachment; the privacy tokens are built from known identifiers of the source patient. */
    void snapshot(String firstDescription) {
        List<Finding> ai=List.of(new Finding("右肺上叶","ABNORMAL",firstDescription,"6 mm","MODEL_OBSERVATION",List.of("31:1"),""),
                new Finding("纵隔","NORMAL_VISIBLE","未见肿大淋巴结","","MODEL_OBSERVATION",List.of("31:2"),"无纵隔窗"));
        when(workflow.trainingSnapshot(teacher,11L,77L)).thenReturn(new ExamWorkflowService.TrainingSnapshot(11L,77L,1,"CHEST_CT",
                List.of(new Source("31:1",31L,1,"ORIGINAL_IMAGE","肺窗","肺"),new Source("31:2",31L,2,"ORIGINAL_IMAGE","肺窗","肺")),
                ai,List.of(),List.of(),List.of(ai.get(0)),TrainingPrivacy.tokens("张三丰","13800001234","zhangsf","R20260928001")));
    }
    TeacherCase create(String title,String provenanceType) {
        return service.createCase(teacher,new CreateCase(11L,77L,"EX-CT-99",title,"ABNORMAL",null,provenanceType,"院内授权脱敏病例",null,0,"RESPIRATORY",null));
    }
    UpdateCase confirm(boolean on) { return new UpdateCase(null,null,null,null,null,null,null,null,null,null,on); }
    UpdateCase key(String second,String note) {
        return new UpdateCase(null,null,null,null,null,null,List.of(new AnswerKey(0,"ACCEPT",List.of(),null),
                new AnswerKey(1,second,"REJECT".equals(second)?List.of("BEYOND_PROVIDED_SCOPE"):List.of(),null)),note,null,null,null);
    }
    TeacherCase publishable() {
        create("胸部CT结节","AUTHORIZED_DEIDENTIFIED");
        service.updateCase(teacher,70L,key("REJECT",""));
        service.updateCase(teacher,70L,confirm(true));
        service.updateCase(teacher,70L,new UpdateCase(null,null,null,null,null,null,null,null,null,null,null,null,2,null));
        return service.updateCase(teacher,70L,new UpdateCase(null,null,null,null,null,null,null,null,"PUBLISHED",null,null));
    }

    @Test void provenanceTypeIsRequiredBeforeAnythingIsCopied() {
        assertThatThrownBy(() -> create("胸部CT结节",null)).hasMessage("请选择数据来源类型");
        assertThatThrownBy(() -> create("胸部CT结节","SOMETHING")).hasMessage("请选择数据来源类型");
        verify(storage,never()).copyObject(any(),any(),any());
        verify(cases,never()).saveAndFlush(any());
    }
    @Test void imagesAreCopiedOnceAndRefsPointAtTheCopy() throws Exception {
        TeacherCase view=create("胸部CT结节","AUTHORIZED_DEIDENTIFIED");
        verify(storage,times(1)).copyObject(eq("exam"),eq("orders/11/ct.png"),startsWith("training/"));
        assertThat(service.sources(saved)).extracting(Source::ref,Source::attachmentId).containsExactly(tuple("M1:1",null),tuple("M1:2",null));
        assertThat(service.aiFindings(saved)).extracting(Finding::sourceRefs).containsExactly(List.of("M1:1"),List.of("M1:2"));
        assertThat(saved.getTeacherFindingsJson()).contains("M1:1").doesNotContain("31:");
        assertThat(saved.getMediaJson()).contains("\"id\":\"M1\"").contains("training/").doesNotContain("orders/11");
        // The teacher still sees where the case came from; the identifiers themselves are only kept as salted hashes.
        assertThat(saved.getSourceOrderId()).isEqualTo(11L);
        assertThat(saved.getSourceTaskId()).isEqualTo(77L);
        String all=json.writeValueAsString(view)+saved.getSourcesJson()+saved.getAiFindingsJson()+saved.getTeacherFindingsJson()+saved.getMediaJson()+saved.getPrivacyJson();
        assertThat(all).doesNotContain("张三丰","13800001234","zhangsf","R20260928001");
        assertThat(saved.getPrivacyJson()).contains("salt");
        assertThat(view.privacyHits()).isEmpty();
        assertThat(view.provenanceType()).isEqualTo("AUTHORIZED_DEIDENTIFIED");
    }
    @Test void anAttachmentWithoutIdIsRejected() {
        when(workflow.trainingSnapshot(teacher,11L,77L)).thenReturn(new ExamWorkflowService.TrainingSnapshot(11L,77L,1,"CHEST_CT",
                List.of(new Source("x:1",null,1,"ORIGINAL_IMAGE","肺窗","肺")),
                List.of(new Finding("右肺","ABNORMAL","结节","","MODEL_OBSERVATION",List.of("x:1"),"")),List.of(),List.of(),List.of(),null));
        assertThatThrownBy(() -> create("胸部CT结节","PUBLIC_DATASET")).hasMessageContaining("附件已不可用");
        verify(cases,never()).saveAndFlush(any());
    }
    @Test void identifiersInTitleOrFindingsBlockTheConfirmation() {
        snapshot("张三丰 右肺上叶结节");
        TeacherCase view=create("张三丰胸部CT","AUTHORIZED_DEIDENTIFIED");
        assertThat(view.privacyHits()).contains("标题").anyMatch(h -> h.startsWith("AI所见"));
        assertThatThrownBy(() -> service.updateCase(teacher,70L,confirm(true))).hasMessageContaining("身份信息");
        assertThat(service.updateCase(teacher,70L,new UpdateCase("胸部CT结节",null,null,null,null,null,null,null,null,null,null)).privacyHits())
                .doesNotContain("标题").anyMatch(h -> h.startsWith("AI所见"));
    }
    @Test void onlyRealChangesClearTheConfirmation() {
        create("胸部CT结节","AUTHORIZED_DEIDENTIFIED");
        service.updateCase(teacher,70L,key("REJECT",""));
        assertThatThrownBy(() -> service.updateCase(teacher,70L,new UpdateCase(null,null,null,null,null,null,null,null,"PUBLISHED",null,null,null,2,null)))
                .hasMessageContaining("确认");
        assertThat(service.updateCase(teacher,70L,confirm(true)).privacyConfirmedAt()).isNotNull();
        // The editor re-sends the unchanged key and an empty note; board metadata is not content either.
        assertThat(service.updateCase(teacher,70L,key("REJECT","")).privacyConfirmedAt()).isNotNull();
        assertThat(service.updateCase(teacher,70L,new UpdateCase(null,null,null,null,null,null,null,null,null,"AUTHORIZED_DEIDENTIFIED",null,null,2,null)).privacyConfirmedAt()).isNotNull();
        assertThat(service.updateCase(teacher,70L,key("ACCEPT","")).privacyConfirmedAt()).isNull();
        service.updateCase(teacher,70L,confirm(true));
        assertThat(service.updateCase(teacher,70L,new UpdateCase(null,null,null,null,null,null,null,null,null,"PUBLIC_DATASET",null)).privacyConfirmedAt()).isNull();
        service.updateCase(teacher,70L,confirm(true));
        assertThat(service.updateCase(teacher,70L,new UpdateCase(null,null,null,null,"对原图做了裁剪",null,null,null,null,null,null)).privacyConfirmedAt()).isNull();
    }
    @Test void studentsSeeTheTypeAndTheCopyNeverTheOriginal() {
        assertThat(publishable().status()).isEqualTo("PUBLISHED");
        CaseDetail d=service.detail(student,70L);
        assertThat(d.provenanceType()).isEqualTo("AUTHORIZED_DEIDENTIFIED");
        assertThat(d.provenance()).isNull();
        assertThat(d.derivationNote()).isNull();
        assertThat(d.sources()).allMatch(s -> s.attachmentId()==null);

        ExamMediaService.Preview p=service.preview(student,70L,"M1:2");
        assertThat(p.page()).isEqualTo(2);
        verify(media).preview(eq("exam"),startsWith("training/"),eq("image/png"),eq(2));
        verify(media,never()).preview(any(ExamAttachment.class),anyInt());
        verify(events).save(argThat(e -> "SOURCE_PREVIEWED".equals(e.getEventType()) && e.getPayloadJson().contains("M1:2")));
        assertThatThrownBy(() -> service.preview(student,70L,"31:1")).hasMessageContaining("不属于本案例");
    }
    @Test void leaderboardCardsCarryTheProvenanceType() {
        publishable();
        when(cases.findByStatusOrderBySortOrderAscIdAsc("PUBLISHED")).thenReturn(List.of(saved));
        when(students.all()).thenReturn(Map.of());
        LeaderTrack imaging=service.leaderboard(student,null,null).tracks().stream().filter(t -> t.track().equals("IMAGING")).findFirst().orElseThrow();
        assertThat(imaging.groups().get(0).cases()).extracting(LeaderCase::provenanceType).containsExactly("AUTHORIZED_DEIDENTIFIED");
    }
}
