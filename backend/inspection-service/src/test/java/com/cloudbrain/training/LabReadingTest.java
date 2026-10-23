package com.cloudbrain.training;

import com.cloudbrain.attachment.repository.ExamAttachmentRepository;
import com.cloudbrain.attachment.service.AttachmentStorageService;
import com.cloudbrain.common.lab.LabContracts;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.examai.ExamMediaService;
import com.cloudbrain.examai.ExamWorkflowService;
import com.cloudbrain.training.StagedContracts.*;
import com.cloudbrain.training.TrainingService.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Lab-reading case: frozen from a visit's lab results, one LAB stage, scored as matched flags / metric count. */
class LabReadingTest {
    final ObjectMapper json=new ObjectMapper().findAndRegisterModules();
    final TrainingCaseRepository cases=mock(TrainingCaseRepository.class);
    final TrainingAttemptRepository attempts=mock(TrainingAttemptRepository.class);
    final TrainingEventRepository events=mock(TrainingEventRepository.class);
    final TrainingCaseStageRepository stageRepo=mock(TrainingCaseStageRepository.class);
    final TrainingStageAnswerRepository stageAnswerRepo=mock(TrainingStageAnswerRepository.class);
    final TrainingVisitReader visits=mock(TrainingVisitReader.class);
    final PlatformTransactionManager tm=mock(PlatformTransactionManager.class);
    final StagedCaseBuilder builder=new StagedCaseBuilder(visits,mock(ExamWorkflowService.class),mock(ExamAttachmentRepository.class),
            mock(AttachmentStorageService.class),mock(ExamMediaService.class),json);
    final TrainingStudents students=mock(TrainingStudents.class);
    final TrainingService service=new TrainingService(cases,attempts,mock(TrainingAnswerRepository.class),events,mock(TrainingInviteRepository.class),
            students,mock(ExamWorkflowService.class),mock(ExamAttachmentRepository.class),mock(ExamMediaService.class),
            stageRepo,stageAnswerRepo,builder,mock(com.cloudbrain.common.internal.client.AiInternalClient.class),json,tm);
    final DoctorAccount student=TrainingServiceTest.account(5L,"student");
    final DoctorAccount teacher=TrainingServiceTest.account(8L,"doctor");

    TrainingCase saved;
    TrainingAttempt attempt;
    final List<TrainingCaseStage> stageRows=new ArrayList<>();
    final List<TrainingStageAnswer> stageAnswerRows=new ArrayList<>();

    @BeforeEach void init() throws Exception {
        when(tm.getTransaction(any(TransactionDefinition.class))).thenReturn(new SimpleTransactionStatus());
        String snapshot=json.writeValueAsString(new LabContracts.Data(null,List.of(
                new LabContracts.Metric("m1","HGB","血红蛋白","NUMERIC","125","g/L","130-175","130","175","","DOCTOR",List.of(),true,null),
                new LabContracts.Metric("m2","PLT","血小板","NUMERIC","210","10^9/L","125-350","125","350","","DOCTOR",List.of(),true,null)),null,null,null));
        when(visits.read(9L)).thenReturn(new TrainingVisitReader.Visit(52,"男",null,
                new TrainingVisitReader.Identifiers("李四","13900001111","lisi","R20260929001"),
                new TrainingVisitReader.Consult("体检复查",null,null,null,null),
                List.of(),List.of(new TrainingVisitReader.LabRef(21L,1L,"血常规",snapshot)),List.of(),List.of()));
        when(visits.read(10L)).thenReturn(new TrainingVisitReader.Visit(30,"女",null,
                new TrainingVisitReader.Identifiers("王五","13900002222","wangwu","R20260929002"),
                new TrainingVisitReader.Consult("头痛",null,null,null,null),List.of(),List.of(),List.of(),List.of()));
        when(cases.saveAndFlush(any())).thenAnswer(i -> { saved=i.getArgument(0); ReflectionTestUtils.setField(saved,"id",60L); return saved; });
        when(cases.findById(60L)).thenAnswer(i -> Optional.ofNullable(saved));
        when(stageRepo.save(any())).thenAnswer(i -> { TrainingCaseStage s=i.getArgument(0); if(!stageRows.contains(s)) stageRows.add(s); return s; });
        when(stageRepo.findByCaseIdOrderByStageNoAsc(60L)).thenAnswer(i -> List.copyOf(stageRows));
        when(stageRepo.findByCaseIdAndStageNo(eq(60L),anyInt())).thenAnswer(i -> stageRows.stream().filter(s -> s.getStageNo()==i.<Integer>getArgument(1)).findFirst());
        when(attempts.findByCaseIdAndStudentId(60L,5L)).thenAnswer(i -> Optional.ofNullable(attempt));
        when(attempts.lock(60L,5L)).thenAnswer(i -> Optional.ofNullable(attempt));
        when(attempts.findAll()).thenAnswer(i -> attempt==null?List.of():List.of(attempt));
        when(cases.findAll()).thenAnswer(i -> saved==null?List.of():List.of(saved));
        when(attempts.saveAndFlush(any())).thenAnswer(i -> { attempt=i.getArgument(0); ReflectionTestUtils.setField(attempt,"id",41L); return attempt; });
        when(stageAnswerRepo.save(any())).thenAnswer(i -> { TrainingStageAnswer a=i.getArgument(0); if(!stageAnswerRows.contains(a)) stageAnswerRows.add(a); return a; });
        when(stageAnswerRepo.findByAttemptIdAndStageNo(eq(41L),anyInt())).thenAnswer(i -> stageAnswerRows.stream().filter(a -> a.getStageNo()==i.<Integer>getArgument(1)).findFirst());
        when(stageAnswerRepo.findByAttemptIdOrderByStageNoAsc(41L)).thenAnswer(i -> List.copyOf(stageAnswerRows));
    }
    JsonNode node(Object o) { return json.valueToTree(o); }
    TeacherCase create() {
        return service.createLabReading(teacher,new CreateLabReading(9L,"lab-01","男性体检血常规",null,"FICTIONAL","虚构教学数据",null,0,"HEMATOLOGY","CBC"));
    }

    @Test void createsOneLabStageWithComputedDefaultKeyAndNoIdentifiers() throws Exception {
        TeacherCase view=create();
        assertThat(view.caseType()).isEqualTo("LAB_READING");
        assertThat(view.track()).isEqualTo("LAB");
        assertThat(view.group()).isEqualTo("CBC");
        assertThat(view.stages()).extracting(TeacherStage::stageType).containsExactly("LAB");
        ReadingKey key=json.readValue(stageRows.get(0).getKeyJson(),ReadingKey.class);
        // 125 g/L against 130-175 for a man is low; the reported flag was empty.
        assertThat(key.labs()).extracting(LabKey::expected).containsExactly("LOW","NORMAL");
        ReadingContent content=json.readValue(stageRows.get(0).getContentJson(),ReadingContent.class);
        assertThat(content.context()).isEqualTo("体检复查");
        assertThat(json.writeValueAsString(view)+saved.getPrivacyJson()).doesNotContain("李四","13900001111","lisi","R20260929001");
        assertThat(view.privacyHits()).isEmpty();
    }
    @Test void visitWithoutLabsOrWrongGroupIsRejected() {
        assertThatThrownBy(() -> service.createLabReading(teacher,new CreateLabReading(10L,"lab-02","头痛",null,"FICTIONAL","虚构",null,0,null,null)))
                .hasMessageContaining("没有检验单");
        assertThatThrownBy(() -> service.createLabReading(teacher,new CreateLabReading(9L,"lab-03","x",null,"FICTIONAL","虚构",null,0,null,"FEVER")))
                .hasMessage("分组不属于该专栏");
        assertThatThrownBy(() -> service.createLabReading(teacher,new CreateLabReading(9L,"lab-03","x",null,"FICTIONAL","虚构",null,0,null,"COUGH")))
                .hasMessage("分组不属于该专栏");
        assertThat(TrainingService.GROUPS.get("LAB")).containsKeys("COAG","CARDIAC","TUMOR");
        assertThat(TrainingService.GROUPS.get("CLINICAL")).containsKeys("COUGH","HEADACHE","EDEMA","JOINT");
    }
    static LabOption opt(String id,String text,double credit) { return new LabOption(id,text,credit,null,null,"反馈"+id,null); }
    static LabOption multi(String id,String text,String level,String... reveal) { return new LabOption(id,text,null,level,null,"反馈"+id,List.of(reveal)); }
    /** MARK (HGB is the key abnormality) → SINGLE → MULTI with reveals → NUMBER weighted 2. */
    static LabScript script() {
        return new LabScript("MAIN",List.of(
                new LabNode("m1","MARK",null,null,"勾出关键异常",null,List.of(0),null,null,null,"血红蛋白低于男性下限"),
                new LabNode("s1","SINGLE",null,"患者说最近总觉得累","贫血属于哪一类",null,null,null,
                        List.of(opt("a","小细胞低色素",1),opt("b","正细胞",0.5),opt("c","大细胞",0)),null,"看 MCV"),
                new LabNode("x1","MULTI","下一步",null,"下一步查什么",null,null,null,
                        List.of(multi("f","铁蛋白","REQUIRED","fe"),multi("g","网织红细胞","OPTIONAL"),multi("h","骨髓穿刺","UNNECESSARY","bm")),null,null),
                new LabNode("n1","NUMBER",null,null,"估算 HCT",2.0,null,null,null,new NumberKey(30.0,1.0,"%"),"HGB×3 粗估")),
                List.of(new RevealBlock("fe","铁代谢",new LabBlock("铁蛋白",List.of(new LabMetric(0,"铁蛋白","8","ng/mL","30-400"))),null),
                        new RevealBlock("bm",null,null,"上级医生：先不用骨穿")));
    }
    void publish(int stars,LabScript s) {
        create();
        service.updateStage(teacher,60L,1,new StageEdit(null,node(new ReadingKey(null,null,s))));
        service.updateCase(teacher,60L,new UpdateCase(null,null,null,null,null,null,null,null,null,null,true));
        service.updateCase(teacher,60L,new UpdateCase(null,null,null,null,null,null,null,null,null,null,null,null,stars,null));
        service.updateCase(teacher,60L,new UpdateCase(null,null,null,null,null,null,null,null,"PUBLISHED",null,null));
    }
    StagedDetail step(String node,List<String> picks,List<Integer> marks,Double value) {
        return service.stepLabReading(student,60L,new StepChoice(node,picks,marks,value));
    }
    static JsonNode content(StagedDetail d) { return d.stages().get(0).content(); }

    @Test void onlyTheSceneTextIsEditableAndPublishNeedsGroupStarsAndScript() {
        create();
        PriorLab prior=new PriorLab("3个月前",List.of(new LabBlock("血常规",List.of(new LabMetric(0,"血红蛋白","138","g/L","130-175")))));
        TeacherCase v=service.updateStage(teacher,60L,1,new StageEdit(node(Map.of("context","入职体检","labs",List.of(),"priors",List.of(prior))),
                node(new ReadingKey(List.of(new LabKey(0,"LOW","男性下限 130"),new LabKey(1,"NORMAL",null)),"注意性别参考范围"))));
        assertThat(v.stages().get(0).content().get("context").asText()).isEqualTo("入职体检");
        assertThat(v.stages().get(0).content().get("labs").size()).isEqualTo(1);    // values unchanged
        assertThat(v.stages().get(0).content().at("/priors/0/label").asText()).isEqualTo("3个月前");
        service.updateCase(teacher,60L,new UpdateCase(null,null,null,null,null,null,null,null,null,null,true));
        assertThatThrownBy(() -> service.updateCase(teacher,60L,new UpdateCase(null,null,null,null,null,null,null,null,"PUBLISHED",null,null)))
                .hasMessage("发布前请编写分步剧本");
        service.updateStage(teacher,60L,1,new StageEdit(null,node(new ReadingKey(null,null,script()))));
        service.updateCase(teacher,60L,new UpdateCase(null,null,null,null,null,null,null,null,null,null,true));
        assertThatThrownBy(() -> service.updateCase(teacher,60L,new UpdateCase(null,null,null,null,null,null,null,null,"PUBLISHED",null,null)))
                .hasMessage("发布前请选择专题和难度星级");
        service.updateCase(teacher,60L,new UpdateCase(null,null,null,null,null,null,null,null,null,null,null,null,1,null));
        assertThat(service.updateCase(teacher,60L,new UpdateCase(null,null,null,null,null,null,null,null,"PUBLISHED",null,null)).status()).isEqualTo("PUBLISHED");
    }
    @Test void legacyReadingWithoutScriptIsStillJudgedPerMetric() {
        publish(2,script());
        // a case published before scripts existed keeps a key without one
        stageRows.get(0).edit(null,service.encode(new ReadingKey(List.of(new LabKey(0,"LOW",null),new LabKey(1,"NORMAL",null)),null)));

        StagedDetail d=service.startStaged(student,60L);
        assertThat(d.stages()).extracting(StageView::status).containsExactly("OPEN");
        assertThat(d.stages().get(0).key()).isNull();
        assertThat(d.topic()).isNull();
        assertThat(d.track()).isEqualTo("LAB");
        assertThatThrownBy(() -> service.saveStage(student,60L,1,node(new ResultAnswer(List.of(new LabJudge(5,"HIGH")))))).hasMessageContaining("序号无效");
        service.saveStage(student,60L,1,node(new ResultAnswer(List.of(new LabJudge(0,"NORMAL")))));
        assertThatThrownBy(() -> service.submitStage(student,60L,1)).hasMessageContaining("第2项");
        service.saveStage(student,60L,1,node(new ResultAnswer(List.of(new LabJudge(0,"NORMAL"),new LabJudge(1,"NORMAL")))));
        // The single-exam submit endpoint does not apply.
        assertThatThrownBy(() -> service.submit(student,60L)).hasMessageContaining("逐阶段");
        d=service.submitStage(student,60L,1);
        assertThat(d.attemptStatus()).isEqualTo("SUBMITTED");
        assertThat(d.scoreRate()).isEqualTo(0.5);
        assertThat(d.points()).isEqualTo(20);                                   // 0.5 x 2 stars x 20
        assertThat(d.topic()).isEqualTo("HEMATOLOGY");
        assertThat(d.stages().get(0).score().get("labMatched").asInt()).isEqualTo(1);
        assertThat(d.stages().get(0).key().toString()).contains("LOW");
    }

    // ---------- scripted reading ----------

    @Test void invalidScriptsAreRejected() {
        create();
        LabScript ok=script();
        java.util.function.Function<List<LabNode>,LabScript> with=nodes -> new LabScript("MAIN",nodes,ok.blocks());
        java.util.function.Consumer<LabScript> put=s -> service.updateStage(teacher,60L,1,new StageEdit(null,node(new ReadingKey(null,null,s))));
        assertThatThrownBy(() -> put.accept(new LabScript("QUIZ",ok.nodes(),null))).hasMessageContaining("剧本类型");
        assertThatThrownBy(() -> put.accept(with.apply(List.of()))).hasMessageContaining("剧本步骤为1–12步");
        assertThatThrownBy(() -> put.accept(with.apply(List.of(ok.nodes().get(0),ok.nodes().get(0))))).hasMessage("剧本步骤编号无效或重复");
        assertThatThrownBy(() -> put.accept(with.apply(List.of(new LabNode("m","MARK",null,null,"标",null,List.of(2),null,null,null,null)))))
                .hasMessageContaining("必标指标序号无效");                        // only two metrics
        assertThatThrownBy(() -> put.accept(with.apply(List.of(new LabNode("m","MARK",null,null,"标",null,List.of(0),List.of(0),null,null,null)))))
                .hasMessageContaining("与必标重复");
        assertThatThrownBy(() -> put.accept(with.apply(List.of(new LabNode("s","SINGLE",null,null,"选",null,null,null,
                List.of(opt("a","甲",0.5),opt("b","乙",0)),null,null))))).hasMessageContaining("至少一个选项满分");
        assertThatThrownBy(() -> put.accept(with.apply(List.of(new LabNode("x","MULTI",null,null,"选",null,null,null,
                List.of(multi("a","甲","OPTIONAL"),multi("b","乙","UNNECESSARY")),null,null))))).hasMessageContaining("至少一个必选项");
        assertThatThrownBy(() -> put.accept(with.apply(List.of(new LabNode("x","MULTI",null,null,"选",null,null,null,
                List.of(multi("a","甲","REQUIRED","nope"),multi("b","乙","OPTIONAL")),null,null))))).hasMessageContaining("nope 不存在");
        assertThatThrownBy(() -> put.accept(with.apply(List.of(new LabNode("n","NUMBER",null,null,"算",null,null,null,null,new NumberKey(1.0,null,null),null)))))
                .hasMessageContaining("答案数值和容差");
        assertThatThrownBy(() -> put.accept(with.apply(List.of(new LabNode("n","NUMBER","猜",null,"算",null,null,null,null,new NumberKey(1.0,0.1,null),null)))))
                .hasMessageContaining("能力标签无效");
        assertThatThrownBy(() -> service.updateStage(teacher,60L,1,new StageEdit(node(Map.of("priors",List.of(new PriorLab("",List.of())))),null)))
                .hasMessageContaining("时间标签");
    }
    @Test void stepsGoInOrderOnceEachAndScoreAsAWeightedAverage() throws Exception {
        publish(3,script());
        StagedDetail d=service.startStaged(student,60L);
        assertThatThrownBy(() -> service.saveStage(student,60L,1,node(new ReadingAnswer(List.of())))).hasMessage("本题请逐步作答");
        assertThatThrownBy(() -> step("s1",List.of("a"),null,null)).hasMessage("请按顺序作答");
        assertThatThrownBy(() -> step("m1",null,List.of(),null)).hasMessage("请至少勾选一项指标");
        assertThatThrownBy(() -> step("m1",null,List.of(7),null)).hasMessage("检验指标序号无效");
        // stars decide the ranges and points, so they freeze once someone started
        assertThatThrownBy(() -> service.updateCase(teacher,60L,new UpdateCase(null,null,null,null,null,null,null,null,null,null,null,null,4,null)))
                .hasMessage("已有学生作答，不能再修改难度");

        d=step("m1",null,List.of(1,0,0),null);                                // HGB right, PLT wrong: (1-0.5)/1
        assertThatThrownBy(() -> step("m1",null,List.of(0),null)).hasMessage("该步骤已作答，不能修改");
        JsonNode first=content(d).at("/steps/0");
        assertThat(first.at("/answer/marks").toString()).isEqualTo("[0,1]");
        assertThat(first.get("rate").asDouble()).isEqualTo(0.5);
        assertThat(first.get("targets").toString()).isEqualTo("[0]");
        assertThat(first.get("explain").asText()).isEqualTo("血红蛋白低于男性下限");

        assertThatThrownBy(() -> step("s1",List.of("a","b"),null,null)).hasMessage("本步只能选一项");
        assertThatThrownBy(() -> step("s1",List.of("z"),null,null)).hasMessage("所选项不在本步选项中");
        d=step("s1",List.of("b"),null,null);
        JsonNode single=content(d).at("/steps/1");
        assertThat(single.get("rate").asDouble()).isEqualTo(0.5);
        assertThat(single.get("correct").toString()).isEqualTo("[\"a\"]");
        assertThat(single.at("/feedback/1/level").asText()).isEqualTo("PARTIAL");
        assertThat(single.at("/feedback/1/picked").asBoolean()).isTrue();
        assertThat(single.at("/feedback/2/level").asText()).isEqualTo("WRONG");

        d=step("x1",List.of("h","f"),null,null);                              // required hit, one unnecessary: 1-0.1
        JsonNode multi=content(d).at("/steps/2");
        assertThat(multi.get("rate").asDouble()).isEqualTo(0.9);
        assertThat(multi.at("/answer/picks").toString()).isEqualTo("[\"f\",\"h\"]");  // stored in option order
        assertThat(multi.get("revealed")).extracting(r -> r.get("id").asText()).containsExactly("fe","bm");
        assertThat(multi.at("/revealed/0/supervisor").asBoolean()).isFalse();
        assertThat(multi.at("/revealed/0/lab/metrics/0/value").asText()).isEqualTo("8");
        assertThat(multi.at("/revealed/1/reaction").asText()).isEqualTo("上级医生：先不用骨穿");
        assertThat(content(d).at("/current/type").asText()).isEqualTo("NUMBER");
        assertThat(content(d).at("/current/unit").asText()).isEqualTo("%");

        assertThatThrownBy(() -> service.submitStage(student,60L,1)).hasMessage("还有步骤未完成");
        assertThatThrownBy(() -> step("n1",null,null,null)).hasMessage("请填写数值");
        d=step("n1",null,null,31.5);                                          // 1.5 off, within 2x tolerance
        assertThat(content(d).at("/steps/3/rate").asDouble()).isEqualTo(0.5);
        assertThat(content(d).at("/steps/3/expectedValue").asDouble()).isEqualTo(30.0);
        assertThat(content(d).get("current").isNull()).isTrue();
        assertThatThrownBy(() -> step("n1",null,null,30.0)).hasMessage("所有步骤已完成，请提交");

        d=service.submitStage(student,60L,1);
        assertThat(d.attemptStatus()).isEqualTo("SUBMITTED");
        assertThat(d.scoreRate()).isEqualTo(0.58);                             // (0.5+0.5+0.9+0.5x2)/5
        assertThat(d.points()).isEqualTo(35);                                  // 0.58 x 3 stars x 20 = 34.8
        assertThat(d.stages().get(0).score().get("steps").size()).isEqualTo(4);
        assertThat(d.stages().get(0).key().toString()).contains("\"script\"");
        assertThatThrownBy(() -> step("n1",null,null,30.0)).hasMessage("已提交，答案不能再修改");
        verify(events,times(4)).save(argThat(e -> "STEP_ANSWERED".equals(e.getEventType())));

        String csv=service.exportCsv();
        assertThat(csv).contains("识别：勾出关键异常","血红蛋白、血小板","答案键：血红蛋白","下一步：下一步查什么","铁蛋白、骨髓穿刺","答案键：30.0±1.0 %","0.5800");
    }
    @Test void skippedRequiredItemsAreOrderedByTheSupervisor() {
        publish(2,script());
        service.startStaged(student,60L);
        step("m1",null,List.of(0),null);
        step("s1",List.of("a"),null,null);
        JsonNode multi=content(step("x1",List.of("g"),null,null)).at("/steps/2");
        assertThat(multi.get("rate").asDouble()).isEqualTo(0);
        assertThat(multi.get("revealed")).extracting(r -> r.get("id").asText()).containsExactly("fe");
        assertThat(multi.at("/revealed/0/supervisor").asBoolean()).isTrue();
        assertThat(multi.at("/feedback/0/level").asText()).isEqualTo("REQUIRED");
        assertThat(multi.at("/feedback/0/picked").asBoolean()).isFalse();
    }
    @Test void nothingAboutAnUnansweredStepIsSentBeforeItIsAnswered() throws Exception {
        publish(2,script());
        StagedDetail d=service.startStaged(student,60L);
        String text=json.writeValueAsString(d);
        assertThat(content(d).get("steps").size()).isZero();
        assertThat(content(d).at("/current/id").asText()).isEqualTo("m1");
        assertThat(content(d).get("total").asInt()).isEqualTo(4);
        assertThat(text).doesNotContain("credit","level","targets\":[","反馈","explain\":\"血红","上级医生","铁代谢","\"script\"");
        step("m1",null,List.of(0),null);
        d=step("s1",List.of("a"),null,null);
        text=json.writeValueAsString(content(d).get("current"));
        assertThat(text).contains("铁蛋白","骨髓穿刺").doesNotContain("REQUIRED","UNNECESSARY","OPTIONAL","反馈","reveal","上级医生");
        assertThat(json.writeValueAsString(d)).doesNotContain("上级医生","铁代谢","\"8\"");
        assertThat(d.stages().get(0).key()).isNull();
    }
    @Test void rangesFollowTheStars() {
        publish(2,script());
        StagedDetail d=service.startStaged(student,60L);
        assertThat(content(d).get("rangeMode").asText()).isEqualTo("SHOWN");
        assertThat(content(d).at("/labs/0/metrics/0/reference").asText()).isEqualTo("130-175");
    }
    @Test void atThreeStarsRangesAppearOnceTheFirstMarkStepIsAnswered() {
        // MARK second: ranges stay hidden through the first step and the mark step itself
        LabScript s=script();
        publish(3,new LabScript("MAIN",List.of(s.nodes().get(1),s.nodes().get(0),s.nodes().get(2),s.nodes().get(3)),s.blocks()));
        StagedDetail d=service.startStaged(student,60L);
        assertThat(content(d).get("rangeMode").asText()).isEqualTo("AFTER_MARK");
        assertThat(content(d).get("rangesVisible").asBoolean()).isFalse();
        assertThat(content(d).at("/labs/0/metrics/0/reference").isNull()).isTrue();
        assertThat(content(d).at("/labs/0/metrics/0/value").asText()).isEqualTo("125");
        d=step("s1",List.of("a"),null,null);
        assertThat(content(d).at("/labs/0/metrics/0/reference").isNull()).isTrue();
        d=step("m1",null,List.of(0),null);
        assertThat(content(d).get("rangesVisible").asBoolean()).isTrue();
        assertThat(content(d).at("/labs/0/metrics/0/reference").asText()).isEqualTo("130-175");
    }
    @Test void fromFourStarsRangesStayHiddenUntilSubmitIncludingRevealedResults() {
        publish(4,script());
        stageRows.get(0).edit(service.encode(new ReadingContent(52,"男","体检",
                service.decode(stageRows.get(0).getContentJson(),new com.fasterxml.jackson.core.type.TypeReference<ReadingContent>(){}).labs(),
                List.of(new PriorLab("3个月前",List.of(new LabBlock("血常规",List.of(new LabMetric(0,"血红蛋白","138","g/L","130-175")))))))),null);
        StagedDetail d=service.startStaged(student,60L);
        assertThat(content(d).get("rangeMode").asText()).isEqualTo("UNTIL_SUBMIT");
        step("m1",null,List.of(0),null);
        step("s1",List.of("a"),null,null);
        d=step("x1",List.of("f"),null,null);
        assertThat(content(d).at("/labs/0/metrics/0/reference").isNull()).isTrue();
        assertThat(content(d).at("/priors/0/labs/0/metrics/0/reference").isNull()).isTrue();
        assertThat(content(d).at("/priors/0/labs/0/metrics/0/value").asText()).isEqualTo("138");
        assertThat(content(d).at("/steps/2/revealed/0/lab/metrics/0/reference").isNull()).isTrue();
        step("n1",null,null,30.0);
        d=service.submitStage(student,60L,1);
        assertThat(content(d).get("rangesVisible").asBoolean()).isTrue();
        assertThat(content(d).at("/labs/0/metrics/0/reference").asText()).isEqualTo("130-175");
        assertThat(content(d).at("/steps/2/revealed/0/lab/metrics/0/reference").asText()).isEqualTo("30-400");
        assertThat(d.scoreRate()).isEqualTo(1.0);
        assertThat(d.points()).isEqualTo(80);
    }
    @Test void tutorExplainsOnlyTheStepsThatLostPointsByStepRef() {
        var ai=mock(com.cloudbrain.common.internal.client.AiInternalClient.class);
        TrainingTutorService tutor=new TrainingTutorService(service,attempts,mock(TrainingAnswerRepository.class),events,cases,stageRepo,stageAnswerRepo,
                mock(TrainingAiNoteRepository.class),mock(TrainingAiReportRepository.class),ai,json,tm);
        when(ai.explainTraining(any())).thenAnswer(i -> {
            com.cloudbrain.common.training.TutorContracts.ExplainRequest r=i.getArgument(0);
            return new com.cloudbrain.common.training.TutorContracts.ExplainResult("概述",r.items().stream()
                    .map(x -> new com.cloudbrain.common.training.TutorContracts.ItemNote(x.ref(),"说明")).toList(),List.of("要点"));
        });
        publish(2,script());
        service.startStaged(student,60L);
        step("m1",null,List.of(0),null);
        step("s1",List.of("c"),null,null);
        step("x1",List.of("f"),null,null);
        step("n1",null,null,30.0);
        service.submitStage(student,60L,1);
        tutor.explain(student,60L,null);
        ArgumentCaptor<com.cloudbrain.common.training.TutorContracts.ExplainRequest> sent=ArgumentCaptor.forClass(com.cloudbrain.common.training.TutorContracts.ExplainRequest.class);
        verify(ai).explainTraining(sent.capture());
        assertThat(sent.getValue().items()).singleElement().satisfies(x -> {
            assertThat(x.ref()).isEqualTo("Ss1");
            assertThat(x.kind()).isEqualTo("归类失分");
        });
        assertThatThrownBy(() -> tutor.ask(student,60L,new TrainingTutorService.AskInput("最近累吗"))).isInstanceOf(com.cloudbrain.common.BusinessException.class);
    }
    @Test void aRetiredCaseCannotBePublishedAgain() {
        publish(2,script());
        service.updateCase(teacher,60L,new UpdateCase(null,null,null,null,null,null,null,null,"RETIRED",null,null));
        assertThatThrownBy(() -> service.updateCase(teacher,60L,new UpdateCase(null,null,null,null,null,null,null,null,"PUBLISHED",null,null)))
                .hasMessage("已下线的案例不能重新发布，请新建版本");
    }
}
