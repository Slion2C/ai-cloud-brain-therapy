package com.cloudbrain.training;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.training.TutorContracts;
import com.cloudbrain.common.training.TutorContracts.*;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.training.StagedContracts.*;
import com.fasterxml.jackson.core.type.TypeReference;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.*;

/** Reviews only submitted, visible work. The graph describes written evidence and decisions, never private reasoning. */
@Service
public class TrainingResultReviewService {
    static final String KIND="RESULT_REVIEW";
    private final TrainingService training;
    private final TrainingTutorService tutor;
    private final TrainingAttemptRepository attempts;
    private final TrainingCaseStageRepository stages;
    private final TrainingStageAnswerRepository answers;
    private final TrainingAiNoteRepository notes;
    private final TransactionTemplate tx;
    @org.springframework.beans.factory.annotation.Autowired(required=false)
    private TrainingReasoningRepository reasoning;

    public TrainingResultReviewService(TrainingService training,TrainingTutorService tutor,TrainingAttemptRepository attempts,
            TrainingCaseStageRepository stages,TrainingStageAnswerRepository answers,TrainingAiNoteRepository notes,PlatformTransactionManager tm) {
        this.training=training;this.tutor=tutor;this.attempts=attempts;this.stages=stages;this.answers=answers;this.notes=notes;
        this.tx=new TransactionTemplate(tm);
    }
    public record View(List<ReviewSource> sources,ReviewResult review,LocalDateTime generatedAt,String assessment) {}
    private record Prepared(TrainingCase c,TrainingAttempt a,ReviewRequest request,String hash,TrainingAiNote cached) {}

    public View get(DoctorAccount doctor,Long caseId) {
        training.requireStudent(doctor);
        return tx.execute(s -> view(prepare(doctor,caseId)));
    }
    /** Read/call/write: no database transaction is held while waiting for the model. */
    public View generate(DoctorAccount doctor,Long caseId) {
        training.requireStudent(doctor);
        Prepared p=tx.execute(s -> prepare(doctor,caseId));
        if(p.cached()!=null) return view(p);
        ReviewResult result=tutor.reviewResult(doctor,p.c(),p.a(),p.request());
        return tx.execute(s -> {
            Prepared fresh=prepare(doctor,caseId);
            if(!fresh.hash().equals(p.hash())) throw new BusinessException("对照资料已更新，请重新生成复盘");
            if(fresh.cached()==null) notes.save(new TrainingAiNote(p.a().getId(),doctor.getId(),caseId,3,KIND,p.hash(),training.encode(result)));
            return view(prepare(doctor,caseId));
        });
    }
    private View view(Prepared p) {
        ReviewResult result=p.cached()==null?null:training.decode(p.cached().getContentJson(),new TypeReference<ReviewResult>(){});
        return new View(p.request().sources(),result,p.cached()==null?null:p.cached().getCreatedAt(),"UNSCORABLE");
    }
    private Prepared prepare(DoctorAccount doctor,Long caseId) {
        TrainingAttempt a=attempts.findByCaseIdAndStudentId(caseId,doctor.getId()).orElseThrow(() -> new BusinessException("请先开始作答"));
        TrainingCase c=training.stagedVisible(doctor,caseId,a);
        if(!TrainingService.usesResultSynthesis(c)) throw new BusinessException("本题不支持综合判断复盘");
        TrainingStageAnswer answer=answers.findByAttemptIdAndStageNo(a.getId(),3).filter(TrainingStageAnswer::submitted)
                .orElseThrow(() -> new BusinessException(403,"提交结果判断后才能查看对照复盘"));
        if(!a.submitted()) throw new BusinessException(403,"请先完成全部阶段");
        ConsultContent consult=training.decode(stage(c,1).getContentJson(),new TypeReference<ConsultContent>(){});
        ConsultKey consultKey=training.decode(stage(c,1).getKeyJson(),new TypeReference<ConsultKey>(){});
        ResultContent result=training.decode(stage(c,3).getContentJson(),new TypeReference<ResultContent>(){});
        ResultKey resultKey=training.decode(stage(c,3).getKeyJson(),new TypeReference<ResultKey>(){});
        ResultAnswer own=training.decode(answer.getAnswerJson(),new TypeReference<ResultAnswer>(){});
        List<ReviewSource> sources=new ArrayList<>();
        add(sources,"C0","CASE","问诊查体",training.encode(consult));
        int i=0;
        for(LabBlock block:nz(result.labs())) for(LabMetric metric:nz(block.metrics()))
            add(sources,"L"+i++,"CASE",block.itemName()+" · "+metric.name(),metric.name()+" "+metric.value()+" "+Objects.toString(metric.unit(),"")+"；参考范围 "+Objects.toString(metric.reference(),"未提供"));
        i=0;
        for(ExamBlock exam:nz(result.exams())) add(sources,"E"+i++,"CASE",exam.itemName(),
                "所见："+training.encode(nz(exam.findings()))+"；资料局限："+String.join("；",nz(exam.qualityIssues()))
                +"；缺失："+String.join("；",nz(exam.missingInformation()))+"；"+(nz(exam.sources()).isEmpty()?"无影像附件":"有影像附件；仅使用提供的文字所见，不声称已阅读原图"));
        String initial=answers.findByAttemptIdAndStageNo(a.getId(),1).filter(TrainingStageAnswer::submitted)
                .map(r -> training.decode(r.getAnswerJson(),new TypeReference<ConsultAnswer>(){}).impression()).orElse(null);
        add(sources,"S1","STUDENT","学生初步判断",initial);
        add(sources,"S3","STUDENT","学生结果解读原文",own.summary());
        if(reasoning!=null) {
            for(int no:List.of(1,3)) reasoning.findByAttemptIdAndStageNo(a.getId(),no)
                    .filter(r -> r.confirmed && r.frozenAt!=null)
                    .ifPresent(r -> add(sources,"S"+no+"A","STUDENT","首次提交时确认的阶段"+no+"依据整理（学生表达，不是病例事实）",r.documentJson));
        }
        if(own.summary()==null || own.summary().isBlank()) add(sources,"SLEGACY","STUDENT","历史作答说明","此作答提交于综合总结功能上线之前，未提供结果解读文字，不得据此判断学生推理能力。");
        add(sources,"T1","TEACHER","教师初步判断原文",consultKey.impression());
        add(sources,"T1N","TEACHER","教师判断依据与说明原文",consultKey.note());
        add(sources,"T3","TEACHER","教师结果解读原答案",resultKey.summary());
        add(sources,"T3R","TEACHER","教师诊断依据与步骤原文",resultKey.rationale());
        if(resultKey.summary()==null || resultKey.summary().isBlank())
            add(sources,"TNOTE","CASE","教师答案范围说明","教师尚未填写阶段3完整结果解读；下面只可使用已发布的初步判断、说明、指标答案和所见，不能伪造教师最终答案或未表达的步骤。");
        i=0;
        Map<Integer,LabMetric> metrics=new HashMap<>();
        for(LabBlock block:nz(result.labs())) for(LabMetric metric:nz(block.metrics())) metrics.put(metric.index(),metric);
        for(LabKey key:nz(resultKey.labs())) {
            LabMetric metric=metrics.get(key.index());
            add(sources,"TK"+i++,"TEACHER","教师指标答案 · "+(metric==null?key.index():metric.name()),
                    (metric==null?"指标 "+key.index():metric.name())+"："+Map.of("HIGH","偏高","LOW","偏低","NORMAL","正常").getOrDefault(Objects.toString(key.expected(),""),"未提供")
                    +(key.note()==null?"":"；"+key.note()));
        }
        i=0;
        for(TeacherExam exam:nz(resultKey.teacherFindings())) add(sources,"TF"+i++,"TEACHER","教师确认所见 · "+exam.itemName(),training.encode(nz(exam.findings())));
        ReviewRequest request=new ReviewRequest(List.copyOf(sources));
        String encoded=training.encode(request);
        if(encoded.length()>40000 || sources.size()>120) throw new BusinessException("本题对照资料较多，请与教师人工复盘");
        String hash=sha("result-review-v3:"+encoded);
        TrainingAiNote cached=notes.findByAttemptIdAndStageNoOrderByIdAsc(a.getId(),3).stream()
                .filter(n -> KIND.equals(n.getKind()) && hash.equals(n.getQuestion())).findFirst().orElse(null);
        if(cached!=null && !TutorContracts.validReview(training.decode(cached.getContentJson(),new TypeReference<ReviewResult>(){}),request)) cached=null;
        return new Prepared(c,a,request,hash,cached);
    }
    private TrainingCaseStage stage(TrainingCase c,int no) {
        return stages.findByCaseIdAndStageNo(c.getId(),no).orElseThrow(() -> new BusinessException("阶段不存在"));
    }
    private static void add(List<ReviewSource> sources,String id,String kind,String label,String text) {
        if(text!=null && !text.isBlank()) sources.add(new ReviewSource(id,kind,label,text));
    }
    private static <T>List<T> nz(List<T> list) { return list==null?List.of():list; }
    private static String sha(String text) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))); }
        catch(Exception e) { throw new IllegalStateException(e); }
    }
}
