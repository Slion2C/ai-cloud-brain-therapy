package com.cloudbrain.training;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.examai.ExamAiContracts.Finding;
import com.cloudbrain.common.internal.client.AiInternalClient;
import com.cloudbrain.common.training.TutorContracts.*;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.training.StagedContracts.*;
import com.cloudbrain.training.TrainingService.*;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Student AI tutor on top of {@link TrainingService}: free-text consult, post-submit explanations with follow-ups, and the
 * study report. AI never scores: a matched free question counts exactly like picking it from the list and its answer is the
 * teacher's text; explanations only exist after the student's own submission and only carry the wrong or missed items.
 * Model calls run outside transactions (read, call, write), like {@link TrainingService#aiDifficulty}.
 */
@Service
public class TrainingTutorService {
    static final int TEXT_MAX=200, FREE_PER_ATTEMPT=60, FOLLOW_UPS=5, ITEMS_MAX=12, CONTEXT_MAX=1500, DETAIL_MAX=600,
            REPORT_MIN_SUBMITTED=3, REPORT_EVERY=3, REPORTS_PER_DAY=3, AI_PER_DAY=100, RECOMMEND=3, TOP=5;
    static final double WEAK_RATE=0.8;
    static final String PATIENT_UNCLEAR="患者：这个我说不太清楚。", EXAM_NONE="查体未见相关记录。";
    /** Unmatched free text is answered as an exam when it reads like one; the wording never depends on the case. */
    static final List<String> EXAM_WORDS=List.of("查体","体格检查","听诊","触诊","叩诊","视诊","压痛","反跳痛","按压","摸","听一下","听听","看一下","看看");
    static final Map<String,String> DECISION=Map.of("ACCEPT","采纳","REJECT","拒绝");
    static final Map<String,String> FLAG=Map.of("HIGH","偏高","LOW","偏低","NORMAL","正常");
    static final Map<String,String> REASON=Map.of("NO_SOURCE","没有对应来源","WRONG_SIDE_OR_ORGAN","侧别或器官不符","FABRICATED_VALUE","数值无出处",
            "BEYOND_PROVIDED_SCOPE","超出所给资料范围","POOR_QUALITY","图像质量不足以判断","SOURCE_CONFLICT","与来源内容矛盾","OTHER","其他");
    /** Report model calls have no case; training_event.case_id is NOT NULL, so they are logged under this id. */
    static final long NO_CASE=0L;

    public record AskInput(String text) {}
    /** matchedId is null when the text matched no preset question; firstTime is false when that question was already asked. */
    public record Reply(String matchedId, String category, String prompt, String text, boolean firstTime) {}
    public record AskResult(StagedDetail detail, Reply reply, int freeLeft) {}
    public record ExplainInput(Integer stageNo) {}
    public record FollowUpInput(Integer stageNo, String question) {}
    public record ItemView(String ref, String label, String text) {}
    public record Explain(String overview, List<ItemView> items, List<String> takeaways, LocalDateTime createdAt, List<Reference> references) {}
    public record FollowUp(String question, String answer, LocalDateTime createdAt) {}
    /** stageNo is 0 for single-stage cases. allCorrect means there is nothing to explain and the model is not called. */
    public record Notes(int stageNo, boolean submitted, int wrongCount, boolean allCorrect, String teacherNote,
            Explain explain, List<FollowUp> followUps, int followUpsLeft) {}
    public record GroupStat(String track, String trackLabel, String group, String groupLabel, int submitted, double avgRate) {}
    public record Count(String label, int count) {}
    public record Stats(int submitted, Double avgRate, List<GroupStat> groups, List<Count> missedQuestionCategories,
            List<Count> missedQuestions, List<Count> missedOrders, List<Count> labErrors, int findingWrongAccept, int findingWrongReject) {}
    public record Recommend(Long id, String caseCode, String title, String caseType, String track, String group, String groupLabel, Integer difficulty) {}
    /** content is the last generated text (null before the first); stats and recommendations are always live. */
    public record Report(Stats stats, List<Recommend> recommendations, ReportResult content, LocalDateTime generatedAt,
            int generatedAtSubmitted, boolean canGenerate, String blockedReason) {}

    record Built(ExplainRequest request, Map<String,String> labels, int wrongCount) {}
    private record Scope(TrainingCase c, TrainingAttempt a, int stageNo, boolean submitted) {}

    private final TrainingService training;
    private final TrainingAttemptRepository attempts;
    private final TrainingAnswerRepository answers;
    private final TrainingEventRepository events;
    private final TrainingCaseRepository cases;
    private final TrainingCaseStageRepository stages;
    private final TrainingStageAnswerRepository stageAnswers;
    private final TrainingAiNoteRepository notes;
    private final TrainingAiReportRepository reports;
    private final AiInternalClient ai;
    private final ObjectMapper json;
    private final TransactionTemplate tx;
    @Autowired(required = false)
    private TrainingCaseConsentService consentService;

    public TrainingTutorService(TrainingService training, TrainingAttemptRepository attempts, TrainingAnswerRepository answers,
            TrainingEventRepository events, TrainingCaseRepository cases, TrainingCaseStageRepository stages,
            TrainingStageAnswerRepository stageAnswers, TrainingAiNoteRepository notes, TrainingAiReportRepository reports,
            AiInternalClient ai, ObjectMapper json, PlatformTransactionManager tm) {
        this.training=training; this.attempts=attempts; this.answers=answers; this.events=events; this.cases=cases;
        this.stages=stages; this.stageAnswers=stageAnswers; this.notes=notes; this.reports=reports; this.ai=ai; this.json=json;
        this.tx=new TransactionTemplate(tm);
    }

    // ---------- free consult ----------

    /** The model only picks one preset question id (or none); ids outside the case are treated as no match. */
    public AskResult ask(DoctorAccount d,Long caseId,AskInput input) {
        training.requireStudent(d);
        String text=text(input==null?null:input.text(),"请输入要问的问题");
        record Prep(Long attemptId,MatchRequest request) {}
        Prep p=tx.execute(s -> {
            TrainingAttempt a=attempts.findByCaseIdAndStudentId(caseId,d.getId()).orElseThrow(() -> new BusinessException("请先开始作答"));
            ConsultContent content=openConsult(d,caseId,a);
            if(events.countByAttemptIdAndEventType(a.getId(),TrainingService.FREE_QUESTION)>=FREE_PER_ATTEMPT)
                throw new BusinessException("自由提问次数已用完，请使用问题清单");
            requireDailyQuota(d.getId());
            // only questions the student could already pick from the list, so free text cannot jump ahead of follow-ups
            List<String> asked=training.askedIds(a.getId());
            return new Prep(a.getId(),new MatchRequest(content.chiefComplaint(),
                    content.questions().stream().filter(q -> q.unlocked(asked)).map(q -> new MatchQuestion(q.id(),q.category(),q.prompt())).toList(),text));
        });
        Set<String> ids=p.request().questions().stream().map(MatchQuestion::id).collect(Collectors.toSet());
        MatchResult m=callAi(d.getId(),p.attemptId(),caseId,"MATCH",() -> ai.matchTrainingQuestion(p.request()),r -> true,
                "AI 问诊暂不可用，请使用问题清单");
        String id=m.id()!=null && ids.contains(m.id())?m.id():null;
        return tx.execute(s -> {
            TrainingAttempt a=attempts.lock(caseId,d.getId()).orElseThrow(() -> new BusinessException("请先开始作答"));
            ConsultContent content=openConsult(d,caseId,a);
            List<String> asked=training.askedIds(a.getId());
            ConsultQuestion q=id==null?null:content.questions().stream().filter(x -> x.id().equals(id) && x.unlocked(asked)).findFirst().orElse(null);
            boolean first=q!=null && training.markAsked(a,content,q.id(),"FREE");
            Map<String,Object> payload=new LinkedHashMap<>();
            payload.put("text",text); payload.put("matched",q==null?null:q.id());
            events.save(new TrainingEvent(a.getId(),caseId,d.getId(),TrainingService.FREE_QUESTION,null,training.encode(payload),null));
            Reply reply;
            if(q!=null) reply=new Reply(q.id(),q.category(),q.prompt(),q.answer(),first);
            else {
                boolean exam=EXAM_WORDS.stream().anyMatch(text::contains);
                reply=new Reply(null,exam?"查体":"问诊",null,exam?EXAM_NONE:PATIENT_UNCLEAR,false);
            }
            int left=(int)Math.max(0,FREE_PER_ATTEMPT-events.countByAttemptIdAndEventType(a.getId(),TrainingService.FREE_QUESTION));
            return new AskResult(training.stagedDetail(training.stagedVisible(d,caseId,a),a),reply,left);
        });
    }
    private ConsultContent openConsult(DoctorAccount d,Long caseId,TrainingAttempt a) {
        TrainingCaseStage st=training.openStage(training.stagedVisible(d,caseId,a),a,StagedContracts.CONSULT);
        if(!"CONSULT".equals(st.getStageType())) throw new BusinessException("本题不支持自由提问");
        ConsultContent content=training.decode(st.getContentJson(),new TypeReference<ConsultContent>(){});
        if(!content.interactive()) throw new BusinessException("本题已给出完整病史，无需提问");
        if("AUTHORIZED_DEIDENTIFIED".equals(training.visible(d,caseId,a).getProvenanceType()))
            throw new BusinessException("真实脱敏病例使用完整医患对话，无需逐条提问");
        return content;
    }

    /** Draft assistance for the open real-case result stage. No result key or hidden stage is sent to the model. */
    public record ResultSynthesis(String summary) {}
    public ResultSynthesis synthesizeResult(DoctorAccount d,Long caseId) {
        training.requireStudent(d);
        record Prep(Long attemptId,FollowUpRequest request) {}
        Prep p=tx.execute(s -> {
            TrainingAttempt a=attempts.findByCaseIdAndStudentId(caseId,d.getId()).orElseThrow(() -> new BusinessException("请先开始作答"));
            TrainingCase c=training.stagedVisible(d,caseId,a);
            if(!TrainingService.usesResultSynthesis(c)) throw new BusinessException("本题不支持综合总结");
            TrainingCaseStage result=training.openStage(c,a,StagedContracts.RESULT);
            if(consentService!=null && !consentService.grantedScopes(c).contains(TrainingCaseConsentService.AI_PROCESSING))
                throw new BusinessException(403,"本案例尚未授权 AI 处理，可以自行填写总结");
            requireDailyQuota(d.getId());
            TrainingCaseStage consult=stage(c,StagedContracts.CONSULT);
            ConsultContent record=training.decode(consult.getContentJson(),new TypeReference<ConsultContent>(){});
            ConsultKey key=training.decode(consult.getKeyJson(),new TypeReference<ConsultKey>(){});
            ConsultAnswer own=stageAnswers.findByAttemptIdAndStageNo(a.getId(),StagedContracts.CONSULT)
                    .filter(r -> r.submitted() && r.getAnswerJson()!=null)
                    .map(r -> training.decode(r.getAnswerJson(),new TypeReference<ConsultAnswer>(){}))
                    .orElseThrow(() -> new BusinessException("请先提交初步判断"));
            ResultContent content=training.decode(result.getContentJson(),new TypeReference<ResultContent>(){});
            Map<String,Object> context=new LinkedHashMap<>();
            context.put("问诊查体",record);
            context.put("你已提交的初步判断",own.impression());
            context.put("已展示的教师初步判断",key);
            context.put("检验数值及单位和参考范围",nz(content.labs()));
            context.put("检查资料",nz(content.exams()).stream().map(e -> {
                Map<String,Object> exam=new LinkedHashMap<>();
                exam.put("项目",e.itemName()); exam.put("所见",nz(e.findings()));
                exam.put("质量局限",nz(e.qualityIssues())); exam.put("缺失信息",nz(e.missingInformation()));
                exam.put("有影像附件",!nz(e.sources()).isEmpty());
                return exam;
            }).toList());
            String text=training.encode(context);
            if(text.length()>24000) throw new BusinessException("本题资料较多，请结合结果自行填写总结");
            ExplainRequest request=new ExplainRequest("STAGED","真实病例结果综合分析","3 结果判断",text,List.of(),
                    "仅作教学草稿。初步诊断不是确诊；仅有检验异常不能证明病因。缺少真实影像时不得声称已排除出血或发现梗死，缺少血糖等结果须明确未提供。");
            return new Prep(a.getId(),new FollowUpRequest(request,null,List.of(),
                    "请结合已给出的检验具体数值、单位、参考范围，症状查体和之前的初步判断，整理一份600字以内的综合总结。按【关键结果与意义】【可能病症及依据】【尚不能确定的事项】【下一步评估】分段。说明哪些结果支持或不足以支持此前判断，保留鉴别诊断。不得补造病史、影像或检验结果，不把待排诊断写成确诊。"));
        });
        FollowUpResult r=callAi(d.getId(),p.attemptId(),caseId,"RESULT_SYNTHESIS",() -> ai.followUpTraining(p.request()),
                x -> x.answer()!=null && x.answer().strip().length()>=20 && x.answer().length()<=600,
                "AI 总结暂不可用，你仍可自行填写、保存和提交");
        // A second tab may have submitted while the model was running. Generation never writes an answer itself.
        tx.executeWithoutResult(s -> {
            TrainingAttempt a=attempts.findByCaseIdAndStudentId(caseId,d.getId()).orElseThrow(() -> new BusinessException("请先开始作答"));
            training.openStage(training.stagedVisible(d,caseId,a),a,StagedContracts.RESULT);
        });
        return new ResultSynthesis(r.answer().strip());
    }

    ReviewResult reviewResult(DoctorAccount d,TrainingCase c,TrainingAttempt a,ReviewRequest request) {
        tx.executeWithoutResult(s -> {
            requireDailyQuota(d.getId());
            if(consentService!=null && !consentService.grantedScopes(c).contains(TrainingCaseConsentService.AI_PROCESSING))
                throw new BusinessException(403,"本案例尚未授权 AI 处理，可直接查看教师原答案");
        });
        return callAi(d.getId(),a.getId(),c.getId(),"RESULT_REVIEW",() -> ai.reviewTrainingResult(request),
                result -> com.cloudbrain.common.training.TutorContracts.validReview(result,request),
                "AI 复盘暂不可用，教师原答案和你的原文仍可对照，请稍后重试");
    }

    com.cloudbrain.common.training.LearningContracts.ReasoningDocument organize(DoctorAccount d,TrainingCase c,TrainingAttempt a,
            com.cloudbrain.common.training.LearningContracts.ReasoningRequest request) {
        tx.executeWithoutResult(s -> {
            requireDailyQuota(d.getId());
            if(consentService!=null && !consentService.grantedScopes(c).contains(TrainingCaseConsentService.AI_PROCESSING))
                throw new BusinessException(403,"本案例尚未授权 AI 处理，可手动整理依据");
        });
        return callAi(d.getId(),a.getId(),c.getId(),"REASONING",() -> ai.organizeTraining(request),
                result -> com.cloudbrain.common.training.LearningContracts.valid(result,request,true),
                "AI 整理暂不可用，仍可手动补充、保存和提交答案");
    }

    // ---------- explanations ----------

    public Notes notes(DoctorAccount d,Long caseId,Integer stage) {
        training.requireStudent(d);
        return tx.execute(s -> view(scope(d,caseId,stage)));
    }
    /** Cached per stage: a second request returns the stored explanation without calling the model. */
    public Notes explain(DoctorAccount d,Long caseId,Integer stage) {
        training.requireStudent(d);
        record Prep(Scope scope,Built built) {}
        Prep p=tx.execute(s -> {
            Scope sc=submittedScope(d,caseId,stage);
            if(explainRow(sc)!=null) return new Prep(sc,null);
            Built b=build(sc.c(),sc.a(),sc.stageNo());
            if(b.request().items().isEmpty()) return new Prep(sc,null);
            requireDailyQuota(d.getId());
            return new Prep(sc,b);
        });
        if(p.built()!=null) {
            Set<String> refs=p.built().request().items().stream().map(Item::ref).collect(Collectors.toSet());
            ExplainResult r=callAi(d.getId(),p.scope().a().getId(),caseId,"EXPLAIN",() -> ai.explainTraining(p.built().request()),
                    x -> validExplain(x,refs),"AI 讲解暂不可用，请稍后重试");
            tx.executeWithoutResult(s -> {
                Scope sc=p.scope();
                if(explainRow(sc)==null) notes.save(new TrainingAiNote(sc.a().getId(),d.getId(),caseId,sc.stageNo(),TrainingAiNote.EXPLAIN,null,training.encode(r)));
            });
        }
        return notes(d,caseId,stage);
    }
    public Notes followUp(DoctorAccount d,Long caseId,FollowUpInput input) {
        training.requireStudent(d);
        String question=text(input==null?null:input.question(),"请填写问题");
        Integer stage=input.stageNo();
        record Prep(Scope scope,FollowUpRequest request) {}
        Prep p=tx.execute(s -> {
            Scope sc=submittedScope(d,caseId,stage);
            List<TrainingAiNote> rows=notes.findByAttemptIdAndStageNoOrderByIdAsc(sc.a().getId(),sc.stageNo());
            Built b=build(sc.c(),sc.a(),sc.stageNo());
            TrainingAiNote ex=rows.stream().filter(n -> TrainingAiNote.EXPLAIN.equals(n.getKind())).findFirst().orElse(null);
            if(ex==null && !b.request().items().isEmpty()) throw new BusinessException("请先生成讲解");
            List<Turn> history=rows.stream().filter(n -> TrainingAiNote.FOLLOW_UP.equals(n.getKind()))
                    .map(n -> new Turn(n.getQuestion(),training.decode(n.getContentJson(),new TypeReference<FollowUpResult>(){}).answer())).toList();
            if(history.size()>=FOLLOW_UPS) throw new BusinessException("本阶段追问次数已用完");
            requireDailyQuota(d.getId());
            String explanation=ex==null?"学生本阶段全部答对，没有错项。":explanationText(training.decode(ex.getContentJson(),new TypeReference<ExplainResult>(){}),b.labels());
            return new Prep(sc,new FollowUpRequest(b.request(),explanation,history,question));
        });
        FollowUpResult r=callAi(d.getId(),p.scope().a().getId(),caseId,"FOLLOW_UP",() -> ai.followUpTraining(p.request()),
                x -> x.answer()!=null && !x.answer().isBlank() && x.answer().length()<=600,"AI 暂不可用，请稍后重试");
        tx.executeWithoutResult(s -> {
            Scope sc=p.scope();
            long used=notes.findByAttemptIdAndStageNoOrderByIdAsc(sc.a().getId(),sc.stageNo()).stream()
                    .filter(n -> TrainingAiNote.FOLLOW_UP.equals(n.getKind())).count();
            if(used>=FOLLOW_UPS) throw new BusinessException("本阶段追问次数已用完");
            notes.save(new TrainingAiNote(sc.a().getId(),d.getId(),caseId,sc.stageNo(),TrainingAiNote.FOLLOW_UP,question,training.encode(r)));
        });
        return notes(d,caseId,stage);
    }

    private Scope scope(DoctorAccount d,Long caseId,Integer stage) {
        TrainingAttempt a=attempts.findByCaseIdAndStudentId(caseId,d.getId()).orElse(null);
        TrainingCase c=training.visible(d,caseId,a);
        if("RETIRED".equals(c.getStatus())) throw new BusinessException(404,"案例已下线");
        int no=0;
        if(c.isStaged()) {
            if(stage==null || stage<StagedContracts.CONSULT || stage>StagedContracts.LAST) throw new BusinessException("阶段无效");
            no=stage;
        }
        int stageNo=no;
        boolean submitted=a!=null && (a.submitted() || (stageNo>0 && stageAnswers.findByAttemptIdAndStageNo(a.getId(),stageNo)
                .map(TrainingStageAnswer::submitted).orElse(false)));
        return new Scope(c,a,stageNo,submitted);
    }
    private Scope submittedScope(DoctorAccount d,Long caseId,Integer stage) {
        Scope sc=scope(d,caseId,stage);
        if(!sc.submitted()) throw new BusinessException(403,"提交后才能查看讲解");
        return sc;
    }
    private TrainingAiNote explainRow(Scope sc) {
        return notes.findByAttemptIdAndStageNoOrderByIdAsc(sc.a().getId(),sc.stageNo()).stream()
                .filter(n -> TrainingAiNote.EXPLAIN.equals(n.getKind())).findFirst().orElse(null);
    }
    private Notes view(Scope sc) {
        if(!sc.submitted()) return new Notes(sc.stageNo(),false,0,false,null,null,List.of(),0);
        Built b=build(sc.c(),sc.a(),sc.stageNo());
        List<TrainingAiNote> rows=notes.findByAttemptIdAndStageNoOrderByIdAsc(sc.a().getId(),sc.stageNo());
        Explain explain=rows.stream().filter(n -> TrainingAiNote.EXPLAIN.equals(n.getKind())).findFirst().map(n -> {
            ExplainResult r=training.decode(n.getContentJson(),new TypeReference<ExplainResult>(){});
            return new Explain(r.overview(),r.items().stream().map(i -> new ItemView(i.ref(),b.labels().getOrDefault(i.ref(),i.ref()),i.text())).toList(),
                    r.takeaways(),n.getCreatedAt(),r.references());
        }).orElse(null);
        List<FollowUp> follow=rows.stream().filter(n -> TrainingAiNote.FOLLOW_UP.equals(n.getKind()))
                .map(n -> new FollowUp(n.getQuestion(),training.decode(n.getContentJson(),new TypeReference<FollowUpResult>(){}).answer(),n.getCreatedAt())).toList();
        return new Notes(sc.stageNo(),true,b.wrongCount(),b.request().items().isEmpty(),b.request().teacherNote(),explain,follow,
                Math.max(0,FOLLOW_UPS-follow.size()));
    }

    /**
     * What the model may see for one submitted stage: the frozen, de-identified case text, the teacher key and the student's
     * own answers, restricted to wrong or missed items (at most {@link #ITEMS_MAX}). The stage 1 impression comparison is
     * always included and is not counted as wrong, because the impression is not scored.
     */
    Built build(TrainingCase c,TrainingAttempt a,int no) {
        List<Item> items=new ArrayList<>();
        Map<String,String> labels=new LinkedHashMap<>();
        String context, note, stageLabel;
        int extra=0;
        if(c.isLabReading()) {
            TrainingCaseStage st=stage(c,TrainingService.LAB_STAGE);
            ReadingContent x=training.decode(st.getContentJson(),new TypeReference<ReadingContent>(){});
            ReadingKey k=training.decode(st.getKeyJson(),new TypeReference<ReadingKey>(){});
            context=nz(x.age())+"岁 "+nz(x.gender())+"；"+nz(x.context());
            if(k.script()!=null) stepItems(items,labels,x.labs(),k.script(),steps(a));
            else labItems(items,labels,x.labs(),k.labs(),judges(a,TrainingService.LAB_STAGE));
            note=k.note(); stageLabel="检验判读";
        } else if(!c.isStaged()) {
            Quality q=training.decode(c.getAiQualityJson(),new TypeReference<Quality>(){});
            context="检查类型："+nz(c.getProfile())+"；AI所见共"+training.aiFindings(c).size()+"条；质量问题："+String.join("、",nz(q.qualityIssues()))
                    +"；缺失信息："+String.join("、",nz(q.missingInformation()));
            findingItems(items,labels,c,a);
            note=c.getDisagreementNote(); stageLabel="所见判断";
        } else {
            TrainingCaseStage st1=stage(c,StagedContracts.CONSULT);
            ConsultContent consult=training.decode(st1.getContentJson(),new TypeReference<ConsultContent>(){});
            ConsultKey consultKey=training.decode(st1.getKeyJson(),new TypeReference<ConsultKey>(){});
            boolean authorizedDialogue="AUTHORIZED_DEIDENTIFIED".equals(c.getProvenanceType());
            String basics=nz(consult.age())+"岁 "+nz(consult.gender())+"；主诉："+nz(consult.chiefComplaint());
            switch(no) {
                case StagedContracts.CONSULT -> {
                    ConsultAnswer ans=stageAnswers.findByAttemptIdAndStageNo(a.getId(),no).filter(r -> r.getAnswerJson()!=null)
                            .map(r -> training.decode(r.getAnswerJson(),new TypeReference<ConsultAnswer>(){})).orElse(new ConsultAnswer(null));
                    context=basics+(consult.interactive() && !authorizedDialogue?"；主动问诊，共"+consult.questions().size()+"个预设问题"
                            :"；现病史："+nz(consult.presentIllness())+"；既往史："+nz(consult.pastHistory())+"；查体："+nz(consult.physicalExam()));
                    if(ans.impression()!=null && !ans.impression().isBlank()) {
                        add(items,labels,"IMP","初步判断","初步判断对照","学生："+ans.impression()+"；教师："+nz(consultKey.impression()));
                        extra=1;
                    }
                    if(consult.interactive() && !authorizedDialogue) {
                        Set<String> asked=new HashSet<>(nz(ans.asked()));
                        Map<String,ConsultQuestion> byId=consult.questions().stream().collect(Collectors.toMap(ConsultQuestion::id,q -> q,(x,y) -> x));
                        for(String id:nz(consultKey.keyQuestions())) {
                            ConsultQuestion q=byId.get(id);
                            if(q==null || asked.contains(id)) continue;
                            add(items,labels,"Q:"+id,"漏问："+q.prompt(),"漏问关键问题",q.category()+"："+q.prompt()+" → "+q.answer());
                        }
                    }
                    note=consultKey.note(); stageLabel="1 问诊与初步判断";
                }
                case StagedContracts.ORDER -> {
                    TrainingCaseStage st=stage(c,no);
                    Map<String,OrderOption> options=training.decode(st.getContentJson(),new TypeReference<OrderContent>(){}).options().stream()
                            .collect(Collectors.toMap(OrderOption::code,o -> o,(x,y) -> x));
                    OrderKey k=training.decode(st.getKeyJson(),new TypeReference<OrderKey>(){});
                    Map<String,String> reasons=k.items().stream().filter(i -> i.reason()!=null).collect(Collectors.toMap(OrderKeyItem::code,OrderKeyItem::reason,(x,y) -> x));
                    OrderAnswer ans=stageAnswers.findByAttemptIdAndStageNo(a.getId(),no).filter(r -> r.getAnswerJson()!=null)
                            .map(r -> training.decode(r.getAnswerJson(),new TypeReference<OrderAnswer>(){})).orElse(new OrderAnswer(List.of()));
                    ans=new OrderAnswer(nz(ans.picks()));
                    Map<String,OrderPick> picks=ans.picks().stream().collect(Collectors.toMap(OrderPick::code,x -> x,(x,y) -> x));
                    OrderScore score=TrainingService.scoreOrder(k,ans);
                    for(String code:score.missedRequired()) {
                        String name=optionName(options.get(code),code);
                        add(items,labels,"O:"+code,"漏开："+name,"漏开必要项",name+"；教师理由："+nz(reasons.get(code)));
                    }
                    for(String code:score.unnecessaryPicked()) {
                        String name=optionName(options.get(code),code);
                        add(items,labels,"O:"+code,"多开："+name,"多开不必要项",name+"；学生理由："+nz(picks.get(code)==null?null:picks.get(code).reason())
                                +"；教师说明："+nz(reasons.get(code)));
                    }
                    context=basics+"；教师初步判断："+nz(consultKey.impression());
                    note=k.note(); stageLabel="2 开检查检验";
                }
                case StagedContracts.RESULT -> {
                    TrainingCaseStage st=stage(c,no);
                    ResultContent x=training.decode(st.getContentJson(),new TypeReference<ResultContent>(){});
                    ResultKey k=training.decode(st.getKeyJson(),new TypeReference<ResultKey>(){});
                    if(TrainingService.usesResultSynthesis(c)) {
                        ResultAnswer own=stageAnswers.findByAttemptIdAndStageNo(a.getId(),no).filter(r -> r.getAnswerJson()!=null)
                                .map(r -> training.decode(r.getAnswerJson(),new TypeReference<ResultAnswer>(){})).orElse(new ResultAnswer(List.of()));
                        add(items,labels,"SUMMARY","综合总结复盘","综合总结（人工复盘，不自动判分）",
                                "你的总结："+nz(own.summary())+"；教师初步判断："+nz(consultKey.impression()));
                        extra=1;
                        context=basics+"；完整结果："+training.encode(x);
                        note="综合总结未自动判分；结合现有证据和资料局限复盘。";
                        stageLabel="3 结果综合分析";
                        break;
                    }
                    findingItems(items,labels,c,a);
                    labItems(items,labels,x.labs(),k.labs(),judges(a,no));
                    context=basics+"；教师初步判断："+nz(consultKey.impression())+"；检查："
                            +nz(x.exams()).stream().map(ExamBlock::itemName).collect(Collectors.joining("、"));
                    note=c.getDisagreementNote(); stageLabel="3 结果判断";
                }
                default -> throw new BusinessException("阶段无效");
            }
        }
        int wrong=items.size()-extra;
        List<Item> sent=items.size()>ITEMS_MAX?List.copyOf(items.subList(0,ITEMS_MAX)):List.copyOf(items);
        return new Built(new ExplainRequest(c.getCaseType(),c.getTitle(),stageLabel,cut(context,CONTEXT_MAX),sent,note),labels,wrong);
    }
    private void findingItems(List<Item> items,Map<String,String> labels,TrainingCase c,TrainingAttempt a) {
        List<Finding> findings=training.aiFindings(c);
        Map<Integer,AnswerKey> key=training.answerKey(c).stream().collect(Collectors.toMap(AnswerKey::findingIndex,k -> k,(x,y) -> x));
        Map<Integer,TrainingAnswer> mine=answers.findByAttemptIdOrderByFindingIndexAsc(a.getId()).stream()
                .collect(Collectors.toMap(TrainingAnswer::getFindingIndex,x -> x,(x,y) -> x));
        for(int i=0;i<findings.size();i++) {
            AnswerKey k=key.get(i);
            TrainingAnswer x=mine.get(i);
            if(k==null || (x!=null && k.expected().equals(x.getDecision()))) continue;
            Finding f=findings.get(i);
            String student=x==null?"未作答":DECISION.getOrDefault(x.getDecision(),x.getDecision())+reasonText(training.reasons(x))
                    +(x.getNote()==null?"":"，说明："+x.getNote());
            add(items,labels,"F"+(i+1),"第"+(i+1)+"条所见："+nz(f.structure()),"所见判断错误",
                    "AI所见："+nz(f.structure())+"："+nz(f.description())+" "+nz(f.measurement())+"；局限："+nz(f.limitation())
                    +"；学生："+student+"；答案："+DECISION.getOrDefault(k.expected(),k.expected())+reasonText(k.keyReasons())
                    +(k.note()==null?"":"，说明："+k.note()));
        }
    }
    private static void labItems(List<Item> items,Map<String,String> labels,List<LabBlock> blocks,List<LabKey> keys,Map<Integer,String> judges) {
        Map<Integer,LabKey> key=nz(keys).stream().collect(Collectors.toMap(LabKey::index,k -> k,(x,y) -> x));
        for(LabBlock b:nz(blocks)) for(LabMetric m:nz(b.metrics())) {
            LabKey k=key.get(m.index());
            if(k==null || k.expected()==null) continue;
            String flag=judges.get(m.index());
            if(k.expected().equals(flag)) continue;
            String name=nz(b.itemName())+" "+nz(m.name());
            add(items,labels,"L"+(m.index()+1),name,"检验判断错误",name+" "+nz(m.value())+" "+nz(m.unit())+" 参考"+nz(m.reference())
                    +"；学生："+FLAG.getOrDefault(Objects.toString(flag,""),"未判断")+"；答案："+FLAG.getOrDefault(k.expected(),k.expected())
                    +(k.note()==null?"":"；说明："+k.note()));
        }
    }
    /** Scripted lab reading: one item per step that did not get full marks, ref S{nodeId}. */
    private static void stepItems(List<Item> items,Map<String,String> labels,List<LabBlock> labs,LabScript script,Map<String,StepChoice> steps) {
        for(LabNode n:script.nodes()) {
            StepChoice ch=steps.get(n.id());
            if(LabScripts.rate(n,ch)>=1) continue;
            add(items,labels,"S"+n.id(),n.prompt(),LabScripts.skillOf(n)+"失分","题目："+n.prompt()+"；学生："+LabScripts.choiceText(n,ch,labs)
                    +"；答案："+LabScripts.correctText(n,labs)+(n.explain()==null?"":"；讲解："+n.explain()));
        }
    }
    private Map<String,StepChoice> steps(TrainingAttempt a) {
        return stageAnswers.findByAttemptIdAndStageNo(a.getId(),TrainingService.LAB_STAGE).filter(r -> r.getAnswerJson()!=null)
                .map(r -> LabScripts.steps(training.decode(r.getAnswerJson(),new TypeReference<ReadingAnswer>(){})))
                .orElse(List.of()).stream().collect(Collectors.toMap(StepChoice::node,x -> x,(x,y) -> x));
    }
    private static void add(List<Item> items,Map<String,String> labels,String ref,String label,String kind,String detail) {
        items.add(new Item(ref,kind,cut(detail,DETAIL_MAX)));
        labels.put(ref,label);
    }
    private Map<Integer,String> judges(TrainingAttempt a,int stageNo) {
        return stageAnswers.findByAttemptIdAndStageNo(a.getId(),stageNo).filter(r -> r.getAnswerJson()!=null)
                .map(r -> nz(training.decode(r.getAnswerJson(),new TypeReference<ResultAnswer>(){}).labs())).orElse(List.of()).stream()
                .collect(Collectors.toMap(LabJudge::index,LabJudge::flag,(x,y) -> x));
    }
    private TrainingCaseStage stage(TrainingCase c,int no) {
        return stages.findByCaseIdAndStageNo(c.getId(),no).orElseThrow(() -> new BusinessException(404,"阶段不存在"));
    }
    private static String optionName(OrderOption o,String code) {
        return o==null?code:o.name()+"（"+("EXAM".equals(o.kind())?"检查":"检验")+"）";
    }
    private static String reasonText(List<String> reasons) {
        List<String> r=nz(reasons);
        return r.isEmpty()?"":"（"+r.stream().map(x -> REASON.getOrDefault(x,x)).collect(Collectors.joining("、"))+"）";
    }
    private static String explanationText(ExplainResult r,Map<String,String> labels) {
        StringBuilder b=new StringBuilder(r.overview());
        for(ItemNote n:r.items()) b.append("\n").append(labels.getOrDefault(n.ref(),n.ref())).append("：").append(n.text());
        for(String t:r.takeaways()) b.append("\n要点：").append(t);
        return b.toString();
    }
    /** Checked again here: ai-service validates too, this guards what is stored and shown. */
    static boolean validExplain(ExplainResult r,Set<String> refs) {
        if(r==null || blank(r.overview()) || r.overview().length()>300 || r.items()==null || r.takeaways()==null || r.takeaways().size()>3) return false;
        for(ItemNote n:r.items()) if(n==null || !refs.contains(n.ref()) || blank(n.text()) || n.text().length()>300) return false;
        for(String t:r.takeaways()) if(t==null || t.length()>100) return false;
        return true;
    }
    static boolean validReport(ReportResult r) {
        if(r==null || blank(r.summary()) || r.summary().length()>400 || r.weaknesses()==null || r.weaknesses().size()>4
                || r.suggestions()==null || r.suggestions().size()>4) return false;
        for(Weakness w:r.weaknesses()) if(w==null || blank(w.title()) || w.title().length()>30 || blank(w.text()) || w.text().length()>200) return false;
        for(String s:r.suggestions()) if(s==null || s.length()>100) return false;
        return true;
    }

    // ---------- study report ----------

    public Report report(DoctorAccount d) {
        training.requireStudent(d);
        if (consentService != null) consentService.expirePending();
        return tx.execute(s -> reportView(d.getId()));
    }
    /** The model only writes prose from the server's statistics; recommendations are picked here, never by the model. */
    public Report generateReport(DoctorAccount d) {
        training.requireStudent(d);
        if (consentService != null) consentService.expirePending();
        record Prep(Stats stats) {}
        Prep p=tx.execute(s -> {
            Stats stats=compute(d.getId()).stats();
            String blocked=blocked(d.getId(),stats.submitted());
            if(blocked!=null) throw new BusinessException(blocked);
            return new Prep(stats);
        });
        ReportResult r=callAi(d.getId(),null,NO_CASE,"REPORT",() -> ai.reportTraining(new ReportRequest(training.encode(p.stats()))),
                TrainingTutorService::validReport,"AI 学习报告暂不可用，请稍后重试");
        tx.executeWithoutResult(s -> reports.save(new TrainingAiReport(d.getId(),training.encode(r),training.encode(p.stats()),p.stats().submitted())));
        return report(d);
    }
    private Report reportView(Long studentId) {
        Analysis c=compute(studentId);
        TrainingAiReport latest=reports.findFirstByStudentIdOrderByIdDesc(studentId).orElse(null);
        String blocked=blocked(studentId,c.stats().submitted());
        return new Report(c.stats(),c.recommendations(),latest==null?null:training.decode(latest.getContentJson(),new TypeReference<ReportResult>(){}),
                latest==null?null:latest.getCreatedAt(),latest==null?0:latest.getSubmittedCount(),blocked==null,blocked);
    }
    private String blocked(Long studentId,int submitted) {
        if(submitted<REPORT_MIN_SUBMITTED) return "至少提交 "+REPORT_MIN_SUBMITTED+" 道题后才能生成学习报告";
        TrainingAiReport latest=reports.findFirstByStudentIdOrderByIdDesc(studentId).orElse(null);
        if(latest!=null && submitted-latest.getSubmittedCount()<REPORT_EVERY)
            return "再提交 "+(REPORT_EVERY-(submitted-latest.getSubmittedCount()))+" 道题后可以更新报告";
        if(reports.countByStudentIdAndCreatedAtAfter(studentId,today())>=REPORTS_PER_DAY) return "今天已生成 "+REPORTS_PER_DAY+" 次报告，明天再试";
        if(aiCallsToday(studentId)>=AI_PER_DAY) return "今天的 AI 使用次数已用完，明天再试";
        return null;
    }
    record Analysis(Stats stats,List<Recommend> recommendations) {}
    /** Deterministic statistics over the student's own submitted attempts. */
    Analysis compute(Long studentId) {
        Set<Long> allowedCaseIds=training.allowedCaseIdsForStudent(studentId);
        List<TrainingAttempt> mine=attempts.findByStudentId(studentId).stream().filter(TrainingAttempt::submitted)
                .filter(a -> allowedCaseIds == null || allowedCaseIds.contains(a.getCaseId())).toList();
        Map<Long,TrainingCase> byId=new HashMap<>();
        record Row(String track,String group,double rate) {}
        List<Row> rows=new ArrayList<>();
        Map<String,Integer> categories=new HashMap<>(), questions=new HashMap<>(), orders=new HashMap<>(), labs=new HashMap<>();
        int[] findings=new int[2];
        for(TrainingAttempt a:mine) {
            TrainingCase c=byId.computeIfAbsent(a.getCaseId(),id -> cases.findById(id).orElse(null));
            if(c==null || "RETIRED".equals(c.getStatus())) continue;
            Double rate=training.rateFor(c,a);
            rows.add(new Row(TrainingService.trackOf(c),TrainingService.groupOf(c),rate==null?0:rate));
            if(c.isLabReading()) {
                TrainingCaseStage st=stage(c,TrainingService.LAB_STAGE);
                ReadingKey rk=training.decode(st.getKeyJson(),new TypeReference<ReadingKey>(){});
                if(rk.script()!=null) {
                    // scripted readings are counted by skill (识别/计算/可信度…) rather than by metric
                    Map<String,StepChoice> steps=steps(a);
                    for(LabNode n:rk.script().nodes()) if(LabScripts.rate(n,steps.get(n.id()))<1) labs.merge("判读步骤："+LabScripts.skillOf(n),1,Integer::sum);
                } else labErrors(labs,training.decode(st.getContentJson(),new TypeReference<ReadingContent>(){}).labs(),rk.labs(),judges(a,TrainingService.LAB_STAGE));
                continue;
            }
            if(!TrainingService.usesResultSynthesis(c)) findingErrors(findings,c,a);
            if(!c.isStaged()) continue;
            TrainingCaseStage st1=stage(c,StagedContracts.CONSULT);
            ConsultContent consult=training.decode(st1.getContentJson(),new TypeReference<ConsultContent>(){});
            if(consult.interactive()) {
                Set<String> asked=new HashSet<>(stageAnswers.findByAttemptIdAndStageNo(a.getId(),StagedContracts.CONSULT).filter(r -> r.getAnswerJson()!=null)
                        .map(r -> nz(training.decode(r.getAnswerJson(),new TypeReference<ConsultAnswer>(){}).asked())).orElse(List.of()));
                Map<String,ConsultQuestion> qs=consult.questions().stream().collect(Collectors.toMap(ConsultQuestion::id,q -> q,(x,y) -> x));
                for(String id:nz(training.decode(st1.getKeyJson(),new TypeReference<ConsultKey>(){}).keyQuestions())) {
                    ConsultQuestion q=qs.get(id);
                    if(q==null || asked.contains(id)) continue;
                    categories.merge(q.category(),1,Integer::sum);
                    questions.merge(q.prompt(),1,Integer::sum);
                }
            }
            TrainingCaseStage st2=stage(c,StagedContracts.ORDER);
            Map<String,OrderOption> options=training.decode(st2.getContentJson(),new TypeReference<OrderContent>(){}).options().stream()
                    .collect(Collectors.toMap(OrderOption::code,o -> o,(x,y) -> x));
            OrderAnswer ans=stageAnswers.findByAttemptIdAndStageNo(a.getId(),StagedContracts.ORDER).filter(r -> r.getAnswerJson()!=null)
                    .map(r -> training.decode(r.getAnswerJson(),new TypeReference<OrderAnswer>(){})).orElse(new OrderAnswer(List.of()));
            for(String code:TrainingService.scoreOrder(training.decode(st2.getKeyJson(),new TypeReference<OrderKey>(){}),new OrderAnswer(nz(ans.picks()))).missedRequired())
                orders.merge(optionName(options.get(code),code),1,Integer::sum);
            TrainingCaseStage st3=stage(c,StagedContracts.RESULT);
            if(!TrainingService.usesResultSynthesis(c)) labErrors(labs,training.decode(st3.getContentJson(),new TypeReference<ResultContent>(){}).labs(),
                    training.decode(st3.getKeyJson(),new TypeReference<ResultKey>(){}).labs(),judges(a,StagedContracts.RESULT));
        }
        Map<String,List<Row>> grouped=rows.stream().collect(Collectors.groupingBy(r -> r.track()+"/"+r.group(),LinkedHashMap::new,Collectors.toList()));
        List<GroupStat> groups=grouped.values().stream().map(list -> {
            Row f=list.get(0);
            return new GroupStat(f.track(),TrainingService.TRACKS.get(f.track()),f.group(),TrainingService.GROUPS.get(f.track()).getOrDefault(f.group(),f.group()),
                    list.size(),round4(list.stream().mapToDouble(Row::rate).average().orElse(0)));
        }).sorted(Comparator.comparingDouble(GroupStat::avgRate).thenComparing(GroupStat::track).thenComparing(GroupStat::group)).toList();
        Stats stats=new Stats(rows.size(),rows.isEmpty()?null:round4(rows.stream().mapToDouble(Row::rate).average().orElse(0)),groups,
                top(categories),top(questions),top(orders),top(labs),findings[0],findings[1]);
        return new Analysis(stats,recommend(groups,mine.stream().map(TrainingAttempt::getCaseId).collect(Collectors.toSet()),allowedCaseIds));
    }
    /** Up to {@link #RECOMMEND} published, not yet submitted cases from the weakest groups (below {@link #WEAK_RATE} first). */
    private List<Recommend> recommend(List<GroupStat> groups,Set<Long> done,Set<Long> allowedCaseIds) {
        List<GroupStat> order=new ArrayList<>(groups.stream().filter(g -> g.avgRate()<WEAK_RATE).toList());
        if(order.isEmpty()) order.addAll(groups);
        List<TrainingCase> published=cases.findByStatusOrderBySortOrderAscIdAsc("PUBLISHED");
        List<Recommend> out=new ArrayList<>();
        for(GroupStat g:order) {
            for(TrainingCase c:published.stream().filter(c -> (allowedCaseIds == null || allowedCaseIds.contains(c.getId()))
                    && !done.contains(c.getId()) && g.track().equals(TrainingService.trackOf(c))
                    && g.group().equals(TrainingService.groupOf(c))).sorted(Comparator.comparing((TrainingCase c) -> c.getDifficulty()==null?99:c.getDifficulty())
                    .thenComparingInt(TrainingCase::getSortOrder).thenComparing(TrainingCase::getId)).toList()) {
                if(out.size()>=RECOMMEND) return out;
                out.add(new Recommend(c.getId(),c.getCaseCode(),c.getTitle(),c.getCaseType(),g.track(),g.group(),g.groupLabel(),c.getDifficulty()));
            }
        }
        return out;
    }
    private void findingErrors(int[] out,TrainingCase c,TrainingAttempt a) {
        Map<Integer,String> expected=training.answerKey(c).stream().collect(Collectors.toMap(AnswerKey::findingIndex,AnswerKey::expected,(x,y) -> x));
        for(TrainingAnswer x:answers.findByAttemptIdOrderByFindingIndexAsc(a.getId())) {
            String e=expected.get(x.getFindingIndex());
            if(e==null || e.equals(x.getDecision())) continue;
            if("ACCEPT".equals(x.getDecision())) out[0]++; else out[1]++;
        }
    }
    private static void labErrors(Map<String,Integer> out,List<LabBlock> blocks,List<LabKey> keys,Map<Integer,String> judges) {
        Map<Integer,LabKey> key=nz(keys).stream().collect(Collectors.toMap(LabKey::index,k -> k,(x,y) -> x));
        for(LabBlock b:nz(blocks)) for(LabMetric m:nz(b.metrics())) {
            LabKey k=key.get(m.index());
            if(k==null || k.expected()==null || k.expected().equals(judges.get(m.index()))) continue;
            for(String t:labErrorTypes(k.expected(),judges.get(m.index()),k.note())) out.merge(t,1,Integer::sum);
        }
    }
    /** Direction of the error, plus the reason as named in the teacher's note (keywords only, nothing inferred). */
    static List<String> labErrorTypes(String expected,String flag,String note) {
        List<String> out=new ArrayList<>();
        if("NORMAL".equals(expected)) out.add("正常判为异常");
        else if(flag==null || "NORMAL".equals(flag)) out.add("异常判为正常");
        else out.add("偏高偏低判反");
        String n=Objects.toString(note,"");
        if(n.contains("临界")) out.add("临界值");
        if(n.contains("性别") || n.contains("男性") || n.contains("女性")) out.add("性别参考范围");
        if(n.contains("年龄") || n.contains("儿童") || n.contains("老年") || n.contains("新生儿")) out.add("年龄参考范围");
        return out;
    }
    private static List<Count> top(Map<String,Integer> m) {
        return m.entrySet().stream().sorted(Map.Entry.<String,Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .limit(TOP).map(e -> new Count(e.getKey(),e.getValue())).toList();
    }

    // ---------- shared ----------

    /** Every model call is logged as one AI_CALL event (scene and outcome only) in its own transaction, also when it fails. */
    private <T>T callAi(Long studentId,Long attemptId,Long caseId,String scene,Supplier<T> call,Predicate<T> valid,String unavailable) {
        T result=null;
        boolean ok=false;
        try { result=call.get(); ok=result!=null && valid.test(result); }
        catch(RuntimeException ignored) { /* the student sees a friendly message; ai-service keeps the error in its call log */ }
        boolean logged=ok;
        tx.executeWithoutResult(s -> events.save(new TrainingEvent(attemptId,caseId,studentId,TrainingService.AI_CALL,null,
                training.encode(Map.of("scene",scene,"ok",logged)),null)));
        if(!ok) throw new BusinessException(unavailable);
        return result;
    }
    private void requireDailyQuota(Long studentId) {
        if(aiCallsToday(studentId)>=AI_PER_DAY) throw new BusinessException("今天的 AI 使用次数已用完，明天再试");
    }
    private long aiCallsToday(Long studentId) {
        return events.countByStudentIdAndEventTypeAndCreatedAtAfter(studentId,TrainingService.AI_CALL,today());
    }
    private static LocalDateTime today() { return LocalDate.now().atStartOfDay(); }
    private static String text(String value,String empty) {
        String v=Objects.toString(value,"").strip();
        if(v.isEmpty()) throw new BusinessException(empty);
        if(v.length()>TEXT_MAX) throw new BusinessException("最多"+TEXT_MAX+"字");
        return v;
    }
    private static boolean blank(String s) { return s==null || s.isBlank(); }
    private static String cut(String s,int max) { return s==null || s.length()<=max?s:s.substring(0,max); }
    private static String nz(Object o) { return o==null?"":o.toString(); }
    private static <T>List<T> nz(List<T> list) { return list==null?List.of():list; }
    private static double round4(double v) { return Math.round(v*10000)/10000.0; }
}
