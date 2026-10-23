package com.cloudbrain.training;

import com.cloudbrain.attachment.domain.ExamAttachment;
import com.cloudbrain.attachment.repository.ExamAttachmentRepository;
import com.cloudbrain.attachment.service.AttachmentStorageService;
import com.cloudbrain.common.examai.ExamAiContracts.*;
import com.cloudbrain.common.lab.LabContracts;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.examai.ExamMediaService;
import com.cloudbrain.examai.ExamWorkflowService;
import com.cloudbrain.training.StagedContracts.*;
import com.cloudbrain.training.TrainingService.*;
import com.fasterxml.jackson.databind.JsonNode;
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

/** Staged case: built from one visit with the real builder, then taken through all three stages. */
class StagedTrainingTest {
    final ObjectMapper json=new ObjectMapper().findAndRegisterModules();
    final TrainingCaseRepository cases=mock(TrainingCaseRepository.class);
    final TrainingAttemptRepository attempts=mock(TrainingAttemptRepository.class);
    final TrainingAnswerRepository answers=mock(TrainingAnswerRepository.class);
    final TrainingEventRepository events=mock(TrainingEventRepository.class);
    final TrainingCaseStageRepository stageRepo=mock(TrainingCaseStageRepository.class);
    final TrainingStageAnswerRepository stageAnswerRepo=mock(TrainingStageAnswerRepository.class);
    final TrainingStudents students=mock(TrainingStudents.class);
    final TrainingVisitReader visits=mock(TrainingVisitReader.class);
    final ExamWorkflowService workflow=mock(ExamWorkflowService.class);
    final ExamAttachmentRepository attachments=mock(ExamAttachmentRepository.class);
    final AttachmentStorageService storage=mock(AttachmentStorageService.class);
    final ExamMediaService media=mock(ExamMediaService.class);
    final PlatformTransactionManager tm=mock(PlatformTransactionManager.class);
    final StagedCaseBuilder builder=new StagedCaseBuilder(visits,workflow,attachments,storage,media,json);
    final TrainingService service=new TrainingService(cases,attempts,answers,events,mock(TrainingInviteRepository.class),
            students,workflow,attachments,media,stageRepo,stageAnswerRepo,builder,mock(com.cloudbrain.common.internal.client.AiInternalClient.class),json,tm);
    final DoctorAccount student=TrainingServiceTest.account(5L,"student");
    final DoctorAccount teacher=TrainingServiceTest.account(8L,"doctor");

    TrainingCase saved;
    TrainingAttempt attempt;
    final List<TrainingCaseStage> stageRows=new ArrayList<>();
    final List<TrainingStageAnswer> stageAnswerRows=new ArrayList<>();
    final Map<Integer,TrainingAnswer> findingAnswers=new HashMap<>();
    final List<TrainingEvent> savedEvents=new ArrayList<>();

    @BeforeEach void init() {
        when(tm.getTransaction(any(TransactionDefinition.class))).thenReturn(new SimpleTransactionStatus());
        when(visits.read(9L)).thenReturn(new TrainingVisitReader.Visit(46,"男","青霉素过敏",
                new TrainingVisitReader.Identifiers("张三丰","13800001234","zhangsf","R20260928001"),
                new TrainingVisitReader.Consult("咳嗽两周","两周前受凉后咳嗽，少量白痰","高血压5年","右下肺可闻及湿啰音","社区获得性肺炎？"),
                List.of(new TrainingVisitReader.OrderRef(11L,3L,"胸部CT")),
                List.of(new TrainingVisitReader.LabRef(21L,5L,"血常规",labSnapshot())),
                List.of(new TrainingVisitReader.DictItem(3L,"胸部CT","影像"),new TrainingVisitReader.DictItem(4L,"头颅CT","影像")),
                List.of(new TrainingVisitReader.DictItem(5L,"血常规","血液"),new TrainingVisitReader.DictItem(6L,"肝功能","生化"))));
        List<Finding> ai=List.of(new Finding("右肺下叶","ABNORMAL","斑片影","","MODEL_OBSERVATION",List.of("31:1"),""),
                new Finding("纵隔","NORMAL_VISIBLE","未见肿大淋巴结","","MODEL_OBSERVATION",List.of(),"无纵隔窗"));
        when(workflow.latestConfirmedSnapshot(11L)).thenReturn(new ExamWorkflowService.TrainingSnapshot(11L,77L,1,"CHEST_CT",
                List.of(new Source("31:1",31L,1,"ORIGINAL_IMAGE","肺窗","肺")),ai,List.of(),List.of(),List.of(ai.get(0))));
        ExamAttachment file=mock(ExamAttachment.class);
        when(file.getOrderId()).thenReturn(11L); when(file.isReady()).thenReturn(true);
        when(file.getBucketName()).thenReturn("exam"); when(file.getObjectKey()).thenReturn("orders/11/ct.png"); when(file.getMimeType()).thenReturn("image/png");
        when(attachments.findById(31L)).thenReturn(Optional.of(file));
        when(media.preview(eq("exam"),startsWith("training/"),eq("image/png"),eq(1))).thenReturn(new ExamMediaService.Preview(1,1,"data:image/png;base64,AA",""));

        when(cases.saveAndFlush(any())).thenAnswer(i -> { saved=i.getArgument(0); ReflectionTestUtils.setField(saved,"id",50L); return saved; });
        when(cases.findById(50L)).thenAnswer(i -> Optional.ofNullable(saved));
        when(stageRepo.save(any())).thenAnswer(i -> { TrainingCaseStage s=i.getArgument(0); if(!stageRows.contains(s)) stageRows.add(s); return s; });
        when(stageRepo.findByCaseIdOrderByStageNoAsc(50L)).thenAnswer(i -> stageRows.stream().sorted(Comparator.comparingInt(TrainingCaseStage::getStageNo)).toList());
        when(stageRepo.findByCaseIdAndStageNo(eq(50L),anyInt())).thenAnswer(i -> stageRows.stream().filter(s -> s.getStageNo()==i.<Integer>getArgument(1)).findFirst());
        when(attempts.findByCaseIdAndStudentId(50L,5L)).thenAnswer(i -> Optional.ofNullable(attempt));
        when(attempts.lock(50L,5L)).thenAnswer(i -> Optional.ofNullable(attempt));
        when(attempts.saveAndFlush(any())).thenAnswer(i -> { attempt=i.getArgument(0); ReflectionTestUtils.setField(attempt,"id",40L); return attempt; });
        when(stageAnswerRepo.save(any())).thenAnswer(i -> { TrainingStageAnswer a=i.getArgument(0); if(!stageAnswerRows.contains(a)) stageAnswerRows.add(a); return a; });
        when(stageAnswerRepo.findByAttemptIdAndStageNo(eq(40L),anyInt())).thenAnswer(i -> stageAnswerRows.stream().filter(a -> a.getStageNo()==i.<Integer>getArgument(1)).findFirst());
        when(stageAnswerRepo.findByAttemptIdOrderByStageNoAsc(40L)).thenAnswer(i -> List.copyOf(stageAnswerRows));
        when(answers.findByAttemptIdAndFindingIndex(eq(40L),anyInt())).thenAnswer(i -> Optional.ofNullable(findingAnswers.get(i.<Integer>getArgument(1))));
        when(answers.save(any())).thenAnswer(i -> { TrainingAnswer a=i.getArgument(0); findingAnswers.put(a.getFindingIndex(),a); return a; });
        when(answers.findByAttemptIdOrderByFindingIndexAsc(40L)).thenAnswer(i -> new TreeMap<>(findingAnswers).values().stream().toList());
        when(events.save(any())).thenAnswer(i -> { savedEvents.add(i.getArgument(0)); return i.getArgument(0); });
        when(events.findByAttemptIdAndEventType(eq(40L),anyString())).thenAnswer(i -> savedEvents.stream()
                .filter(e -> Objects.equals(e.getAttemptId(),40L) && e.getEventType().equals(i.getArgument(1))).toList());
    }

    String labSnapshot() {
        try {
            return json.writeValueAsString(new LabContracts.Data(null,List.of(
                    new LabContracts.Metric("m1","WBC","白细胞","NUMERIC","12.5","10^9/L","3.5-9.5","3.5","9.5","HIGH","OCR",List.of(),true,null),
                    new LabContracts.Metric("m2","HGB","血红蛋白","NUMERIC","140","g/L","130-175","130","175","","OCR",List.of(),true,null)),null,null,null));
        } catch(Exception e) { throw new IllegalStateException(e); }
    }
    TeacherCase create() {
        return service.createStaged(teacher,new CreateStaged(9L,"sc-01","咳嗽两周","ABNORMAL","FICTIONAL","虚构患者，教学演示",null,0,"RESPIRATORY"));
    }
    JsonNode node(Object o) { return json.valueToTree(o); }
    TeacherCase publishable() { create(); return publish(); }
    TeacherCase publish() {
        service.updateCase(teacher,50L,new UpdateCase(null,null,null,null,null,null,List.of(
                new AnswerKey(0,"ACCEPT",List.of(),null),new AnswerKey(1,"REJECT",List.of("BEYOND_PROVIDED_SCOPE"),"无纵隔窗")),null,null,null,null));
        service.updateStage(teacher,50L,3,new StageEdit(null,node(Map.of("labs",List.of(new LabKey(0,"HIGH",null),new LabKey(1,"NORMAL",null))))));
        service.updateCase(teacher,50L,new UpdateCase(null,null,null,null,null,null,null,null,null,null,true));
        service.updateCase(teacher,50L,new UpdateCase(null,null,null,null,null,null,null,null,null,null,null,null,3,null,"FEVER",null));
        return service.updateCase(teacher,50L,new UpdateCase(null,null,null,null,null,null,null,null,"PUBLISHED",null,null));
    }

    @Test void snapshotKeepsNoPatientIdentifiersOrLiveIds() throws Exception {
        TeacherCase view=create();
        assertThat(view.caseType()).isEqualTo("STAGED");
        assertThat(saved.getSourceOrderId()).isNull();
        assertThat(saved.getSourceTaskId()).isNull();
        StringBuilder all=new StringBuilder(json.writeValueAsString(view)).append(saved.getMediaJson()).append(saved.getPrivacyJson());
        stageRows.forEach(s -> all.append(s.getContentJson()).append(s.getKeyJson()));
        assertThat(all.toString()).doesNotContain("张三丰","13800001234","zhangsf","R20260928001","orders/11/ct.png");
        assertThat(saved.getSourcesJson()).contains("\"ref\":\"M1:1\"").doesNotContain("31");
        verify(storage).copyObject(eq("exam"),eq("orders/11/ct.png"),startsWith("training/"));
        // Default order key: what the teacher actually ordered is required, the rest unnecessary.
        OrderKey key=json.readValue(stageRows.get(1).getKeyJson(),OrderKey.class);
        assertThat(key.items()).extracting(OrderKeyItem::code,OrderKeyItem::level).containsExactlyInAnyOrder(
                tuple("EXAM:3","REQUIRED"),tuple("EXAM:4","UNNECESSARY"),tuple("LAB:5","REQUIRED"),tuple("LAB:6","UNNECESSARY"));
        assertThat(view.privacyHits()).isEmpty();
    }
    @Test void identifierInEditedTextBlocksConfirmationAndPublishing() {
        create();
        service.updateStage(teacher,50L,1,new StageEdit(node(new ConsultContent(46,"男",null,"张三丰 咳嗽两周",null,null,null)),null));
        TeacherCase view=service.updateCase(teacher,50L,new UpdateCase(null,null,null,null,null,null,List.of(
                new AnswerKey(0,"ACCEPT",List.of(),null),new AnswerKey(1,"ACCEPT",List.of(),null)),null,null,null,null));
        assertThat(view.privacyHits()).containsExactly("阶段1内容.chiefComplaint");
        assertThatThrownBy(() -> service.updateCase(teacher,50L,new UpdateCase(null,null,null,null,null,null,null,null,null,null,true)))
                .hasMessageContaining("身份信息");
        assertThatThrownBy(() -> service.updateCase(teacher,50L,new UpdateCase(null,null,null,null,null,null,null,null,"PUBLISHED",null,null)))
                .hasMessageContaining("身份信息");
    }
    @Test void publishNeedsPrivacyConfirmationAndEditingClearsIt() {
        create();
        service.updateCase(teacher,50L,new UpdateCase(null,null,null,null,null,null,List.of(
                new AnswerKey(0,"ACCEPT",List.of(),null),new AnswerKey(1,"ACCEPT",List.of(),null)),null,null,null,null));
        assertThatThrownBy(() -> service.updateCase(teacher,50L,new UpdateCase(null,null,null,null,null,null,null,null,"PUBLISHED",null,null)))
                .hasMessageContaining("确认");
        assertThat(service.updateCase(teacher,50L,new UpdateCase(null,null,null,null,null,null,null,null,null,null,true)).privacyConfirmedAt()).isNotNull();
        assertThat(service.updateStage(teacher,50L,1,new StageEdit(null,node(new ConsultKey("肺炎",null)))).privacyConfirmedAt()).isNull();
        assertThatThrownBy(() -> service.updateStage(teacher,50L,2,new StageEdit(node(Map.of("options",List.of())),null))).hasMessageContaining("不能修改");
    }
    @Test void stagesUnlockInOrderAndKeysAppearOnlyAfterSubmit() {
        publishable();
        StagedDetail d=service.startStaged(student,50L);
        assertThat(d.stages()).extracting(StageView::status).containsExactly("OPEN","LOCKED","LOCKED");
        assertThat(d.stages().get(0).key()).isNull();
        assertThat(d.stages().get(1).content()).isNull();
        assertThat(d.stages().get(2).content()).isNull();
        // Stage 3 material is not reachable through the single-exam endpoints either.
        assertThat(service.detail(student,50L).sources()).isEmpty();
        assertThatThrownBy(() -> service.preview(student,50L,"M1:1")).hasMessageContaining("上一阶段");
        assertThatThrownBy(() -> service.saveStage(student,50L,2,node(Map.of("picks",List.of())))).hasMessageContaining("上一阶段");

        assertThatThrownBy(() -> service.submitStage(student,50L,1)).hasMessageContaining("初步判断");
        service.saveStage(student,50L,1,node(new ConsultAnswer("肺炎")));
        d=service.submitStage(student,50L,1);
        assertThat(d.currentStage()).isEqualTo(2);
        assertThat(d.stages()).extracting(StageView::status).containsExactly("SUBMITTED","OPEN","LOCKED");
        assertThat(d.stages().get(0).key().toString()).contains("社区获得性肺炎");
        assertThatThrownBy(() -> service.saveStage(student,50L,1,node(new ConsultAnswer("改")))).hasMessageContaining("已提交");

        assertThatThrownBy(() -> service.saveStage(student,50L,2,node(Map.of("picks",List.of(new OrderPick("LAB:99",null)))))).hasMessageContaining("范围");
        service.saveStage(student,50L,2,node(new OrderAnswer(List.of(new OrderPick("EXAM:3","看肺部"),new OrderPick("LAB:6",null)))));
        d=service.submitStage(student,50L,2);
        JsonNode score=d.stages().get(1).score();
        assertThat(score.get("requiredTotal").asInt()).isEqualTo(2);
        assertThat(score.get("requiredHit").asInt()).isEqualTo(1);
        assertThat(score.get("missedRequired").toString()).contains("LAB:5");
        assertThat(score.get("unnecessaryPicked").toString()).contains("LAB:6");
        // Everyone continues with the teacher's orders, so stage 3 shows the blood count even though it was not picked.
        assertThat(d.stages().get(2).content().toString()).contains("白细胞");

        service.preview(student,50L,"M1:1");
        verify(media).preview(eq("exam"),startsWith("training/"),eq("image/png"),eq(1));
        service.answer(student,50L,0,new AnswerInput("ACCEPT",List.of(),null));
        service.answer(student,50L,1,new AnswerInput("ACCEPT",List.of(),null));
        service.saveStage(student,50L,3,node(new ResultAnswer(List.of(new LabJudge(0,"HIGH")))));
        assertThatThrownBy(() -> service.submitStage(student,50L,3)).hasMessageContaining("第2项检验");
        service.saveStage(student,50L,3,node(new ResultAnswer(List.of(new LabJudge(0,"HIGH"),new LabJudge(1,"LOW")))));
        d=service.submitStage(student,50L,3);
        assertThat(d.attemptStatus()).isEqualTo("SUBMITTED");
        JsonNode result=d.stages().get(2).score();
        assertThat(result.get("findingMatched").asInt()).isEqualTo(1);
        assertThat(result.get("labMatched").asInt()).isEqualTo(1);
        assertThat(json.valueToTree(d.stages().get(2).key()).toString()).contains("BEYOND_PROVIDED_SCOPE","斑片影");
    }
    @Test void activeQuestioningRevealsOnlyAskedAnswersAndScoresKeyQuestions() {
        create();
        List<ConsultQuestion> qs=List.of(new ConsultQuestion("smoke","问诊","吸烟吗？","吸烟30年"),
                new ConsultQuestion("fever","问诊","发热吗？","最高38.5℃"),new ConsultQuestion("lung","查体","肺部听诊","右下肺湿啰音"));
        service.updateStage(teacher,50L,1,new StageEdit(node(new ConsultContent(46,"男",null,"咳嗽两周","现病史全文","既往史全文","查体全文",qs)),
                node(new ConsultKey("社区获得性肺炎",null,List.of("fever","lung")))));
        assertThatThrownBy(() -> service.updateStage(teacher,50L,1,new StageEdit(node(new ConsultContent(46,"男",null,"咳嗽",null,null,null,
                List.of(new ConsultQuestion("a","问诊","问",null)))),null))).hasMessageContaining("都要填写");
        publish();

        StagedDetail d=service.startStaged(student,50L);
        String before=d.stages().get(0).content().toString();
        assertThat(before).contains("咳嗽两周","吸烟吗？","肺部听诊").doesNotContain("现病史全文","查体全文","吸烟30年","38.5","湿啰音");
        assertThatThrownBy(() -> service.askQuestion(student,50L,"nope")).hasMessageContaining("问题不存在");
        service.saveStage(student,50L,1,node(new ConsultAnswer("肺炎")));
        assertThatThrownBy(() -> service.submitStage(student,50L,1)).hasMessageContaining("至少选择一项");

        d=service.askQuestion(student,50L,"fever");
        service.askQuestion(student,50L,"fever");
        String after=d.stages().get(0).content().toString();
        assertThat(after).contains("38.5").doesNotContain("吸烟30年","湿啰音");
        // A draft save cannot forge the asked list.
        d=service.saveStage(student,50L,1,node(new ConsultAnswer("肺炎",List.of("smoke","lung"))));
        assertThat(d.stages().get(0).answer().get("asked").toString()).isEqualTo("[\"fever\"]");
        assertThat(d.stages().get(0).content().toString()).doesNotContain("吸烟30年");
        assertThat(savedEvents).filteredOn(e -> e.getEventType().equals("QUESTION_ASKED")).hasSize(1);

        d=service.submitStage(student,50L,1);
        JsonNode score=d.stages().get(0).score();
        assertThat(score.get("keyTotal").asInt()).isEqualTo(2);
        assertThat(score.get("keyAsked").asInt()).isEqualTo(1);
        assertThat(score.get("missedKey").toString()).isEqualTo("[\"lung\"]");
        assertThat(d.stages().get(0).content().toString()).contains("吸烟30年","湿啰音","现病史全文");
    }
    @Test void followUpQuestionsUnlockOnlyAfterARelatedQuestionWasAsked() throws Exception {
        create();
        List<ConsultQuestion> qs=List.of(new ConsultQuestion("open","问诊","哪里不舒服？","咳了两个礼拜了"),
                new ConsultQuestion("sputum","问诊","有痰吗？","黄痰，早上多",List.of("open")),
                new ConsultQuestion("blood","问诊","痰里带血吗？","没见过血",List.of("sputum","fever")),
                new ConsultQuestion("fever","问诊","发烧吗？","晚上有点烫",List.of("open")),
                new ConsultQuestion("lung","查体","肺部听诊","右下肺湿啰音"));
        java.util.function.Consumer<List<ConsultQuestion>> put=list -> service.updateStage(teacher,50L,1,
                new StageEdit(node(new ConsultContent(46,"男",null,"咳嗽两周",null,null,null,list)),null));
        assertThatThrownBy(() -> put.accept(List.of(new ConsultQuestion("a","问诊","问","答",List.of("a")))))
                .hasMessageContaining("不能由自己解锁");
        assertThatThrownBy(() -> put.accept(List.of(new ConsultQuestion("a","问诊","问","答"),new ConsultQuestion("b","问诊","问","答",List.of("zz")))))
                .hasMessageContaining("解锁条件 zz 不存在");
        assertThatThrownBy(() -> put.accept(List.of(new ConsultQuestion("a","问诊","问","答",List.of("b")),new ConsultQuestion("b","问诊","问","答",List.of("a")))))
                .hasMessage("至少要有一个不需解锁的起始问题");
        assertThatThrownBy(() -> put.accept(List.of(new ConsultQuestion("s","问诊","问","答"),
                new ConsultQuestion("a","问诊","问","答",List.of("b")),new ConsultQuestion("b","问诊","问","答",List.of("a")))))
                .hasMessage("以下问题永远无法解锁：a、b");
        service.updateStage(teacher,50L,1,new StageEdit(node(new ConsultContent(46,"男",null,"咳嗽两周",null,null,null,qs)),
                node(new ConsultKey("社区获得性肺炎",null,List.of("sputum","lung")))));
        publish();

        StagedDetail d=service.startStaged(student,50L);
        JsonNode listed=d.stages().get(0).content().get("questions");
        assertThat(listed).extracting(q -> q.get("id").asText()).containsExactly("open","lung");
        assertThat(listed.toString()).doesNotContain("after","有痰吗");
        assertThatThrownBy(() -> service.askQuestion(student,50L,"sputum")).hasMessage("请先问相关问题");

        d=service.askQuestion(student,50L,"open");
        assertThat(d.stages().get(0).content().get("questions")).extracting(q -> q.get("id").asText()).containsExactly("open","sputum","fever","lung");
        d=service.askQuestion(student,50L,"fever");                         // any one of blood's unlockers is enough
        assertThat(d.stages().get(0).content().get("questions")).extracting(q -> q.get("id").asText()).containsExactly("open","sputum","blood","fever","lung");
        assertThat(d.stages().get(0).content().toString()).contains("晚上有点烫").doesNotContain("没见过血","黄痰");

        service.saveStage(student,50L,1,node(new ConsultAnswer("肺炎")));
        d=service.submitStage(student,50L,1);
        // after submitting the whole tree is shown, with its unlock links
        assertThat(d.stages().get(0).content().get("questions").size()).isEqualTo(5);
        assertThat(d.stages().get(0).content().at("/questions/2/after").toString()).isEqualTo("[\"sputum\",\"fever\"]");
        // the 4-argument shape stays readable
        assertThat(json.readValue("{\"id\":\"q\",\"category\":\"问诊\",\"prompt\":\"p\",\"answer\":\"a\"}",ConsultQuestion.class).unlocked(List.of())).isTrue();
    }
    @Test void authorizedCaseShowsTheFullDialogueAndRequiresClinicalSynthesis() {
        create();
        service.updateCase(teacher,50L,new UpdateCase(null,null,null,null,null,null,null,null,null,"AUTHORIZED_DEIDENTIFIED",null));
        List<ConsultQuestion> qs=List.of(new ConsultQuestion("fever","问诊","发热多久？","三天，最高38.6℃"),
                new ConsultQuestion("lung","查体","听诊肺部","右下肺湿啰音"));
        service.updateStage(teacher,50L,1,new StageEdit(node(new ConsultContent(46,"男",null,"咳嗽两周",null,null,null,qs)),
                node(new ConsultKey("社区获得性肺炎",null))));
        publish();

        StagedDetail d=service.startStaged(student,50L);
        String transcript=d.stages().get(0).content().toString();
        assertThat(transcript).contains("发热多久","三天，最高38.6℃","听诊肺部","右下肺湿啰音");
        service.saveStage(student,50L,1,node(new ConsultAnswer("首要诊断：肺炎\n鉴别诊断：肺栓塞\n下一步：完善胸部影像和血常规并评估低氧风险")));
        d=service.submitStage(student,50L,1);
        assertThat(d.currentStage()).isEqualTo(2);
    }
    @Test void interactiveCaseNeedsAKeyQuestionToPublish() {
        create();
        service.updateStage(teacher,50L,1,new StageEdit(node(new ConsultContent(46,"男",null,"咳嗽两周",null,null,null,
                List.of(new ConsultQuestion("q1","问诊","发热吗？","无")))),null));
        service.updateCase(teacher,50L,new UpdateCase(null,null,null,null,null,null,List.of(
                new AnswerKey(0,"ACCEPT",List.of(),null),new AnswerKey(1,"ACCEPT",List.of(),null)),null,null,null,null));
        service.updateStage(teacher,50L,3,new StageEdit(null,node(Map.of("labs",List.of(new LabKey(0,"HIGH",null),new LabKey(1,"NORMAL",null))))));
        service.updateCase(teacher,50L,new UpdateCase(null,null,null,null,null,null,null,null,null,null,true));
        assertThatThrownBy(() -> service.updateCase(teacher,50L,new UpdateCase(null,null,null,null,null,null,null,null,"PUBLISHED",null,null)))
                .hasMessageContaining("关键问题");
    }
    @Test void orderScoringCountsMissedUnnecessaryAndOptional() {
        OrderKey key=new OrderKey(List.of(new OrderKeyItem("A","REQUIRED",null),new OrderKeyItem("B","OPTIONAL",null),new OrderKeyItem("C","UNNECESSARY",null)),null);
        OrderScore s=TrainingService.scoreOrder(key,new OrderAnswer(List.of(new OrderPick("B",null),new OrderPick("C",null))));
        assertThat(s.requiredHit()).isZero();
        assertThat(s.missedRequired()).containsExactly("A");
        assertThat(s.unnecessaryPicked()).containsExactly("C");
        assertThat(s.optionalPicked()).containsExactly("B");
    }
}
