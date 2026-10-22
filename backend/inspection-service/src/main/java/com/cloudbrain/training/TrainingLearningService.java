package com.cloudbrain.training;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.training.LearningContracts;
import com.cloudbrain.common.training.LearningContracts.*;
import com.cloudbrain.common.training.TutorContracts.*;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.training.StagedContracts.*;
import com.fasterxml.jackson.core.type.TypeReference;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class TrainingLearningService {
    private static final ReasoningDocument EMPTY = new ReasoningDocument(List.of(),List.of());
    private final TrainingService training;
    private final TrainingTutorService tutor;
    private final TrainingResultReviewService reviews;
    private final TrainingAttemptRepository attempts;
    private final TrainingCaseStageRepository stages;
    private final TrainingStageAnswerRepository answers;
    private final TrainingReasoningRepository reasoning;
    private final TrainingLearningRevisionRepository revisions;
    private final TransactionTemplate tx;
    private final boolean enabled;
    private final String rules;

    public TrainingLearningService(TrainingService training,TrainingTutorService tutor,TrainingResultReviewService reviews,
            TrainingAttemptRepository attempts,TrainingCaseStageRepository stages,TrainingStageAnswerRepository answers,
            TrainingReasoningRepository reasoning,TrainingLearningRevisionRepository revisions,PlatformTransactionManager tm,
            @Value("${cloudbrain.training.learning.enabled:false}") boolean enabled,
            @Value("${cloudbrain.training.flow.model:Qwen/Qwen2.5-14B-Instruct}") String flowModel,
            @Value("${cloudbrain.training.model:Qwen/Qwen2.5-72B-Instruct}") String reviewModel) {
        this.training=training;this.tutor=tutor;this.reviews=reviews;this.attempts=attempts;this.stages=stages;this.answers=answers;
        this.reasoning=reasoning;this.revisions=revisions;this.tx=new TransactionTemplate(tm);this.enabled=enabled;
        this.rules=LearningContracts.RULE_VERSION+":"+flowModel+":"+reviewModel+":result-review-v3";
    }

    public record Capability(boolean enabled) {}
    public record ReasoningView(String sourceHash,List<ReviewSource> sources,ReasoningDocument document,
            boolean confirmed,boolean stale,boolean frozen,boolean writable) {}
    public record SaveReasoning(String sourceHash,ReasoningDocument document,boolean confirmed) {}
    public record RevisionInput(String draftToken,String summary,String changeReason) {}
    public record ReviewPair(String referenceHash,TrainingResultReviewService.View original,TrainingResultReviewService.View revised) {}
    public record LearningRevision(Long id,String draftToken,Integer version,String summary,String changeReason,
            LocalDateTime submittedAt,ReviewPair review) {}
    public record RevisionList(String originalSummary,List<LearningRevision> revisions) {}
    private record Scope(DoctorAccount doctor,TrainingCase c,TrainingAttempt a,int no,TrainingStageAnswer answer,TrainingLearningRevision revision) {}
    private record Prepared(Scope scope,ReasoningRequest request,String hash) {}

    public Capability capability(DoctorAccount d,Long id) {
        var detail=training.stagedDetail(d,id);
        return new Capability(enabled && "AUTHORIZED_DEIDENTIFIED".equals(detail.provenanceType()));
    }
    public ReasoningView get(DoctorAccount d,Long id,int no,String token) {
        return tx.execute(s -> view(prepare(scope(d,id,no,token,false))));
    }
    public ReasoningView save(DoctorAccount d,Long id,int no,String token,SaveReasoning input) {
        return tx.execute(s -> {
            Prepared p=prepare(scope(d,id,no,token,true));
            writable(p.scope());
            if(input==null || !p.hash().equals(input.sourceHash())) throw new BusinessException("正文或资料已变化，请重新核对整理");
            if(!LearningContracts.valid(input.document(),p.request(),false)) throw new BusinessException("引用必须来自本阶段可见原文，且诊断须出现在你的原句中");
            persist(p,input.document(),input.confirmed(),false);
            return view(p);
        });
    }
    public ReasoningView generate(DoctorAccount d,Long id,int no,String token) {
        Prepared p=tx.execute(s -> {
            Prepared x=prepare(scope(d,id,no,token,false));writable(x.scope());return x;
        });
        ReasoningView old=tx.execute(s -> view(p));
        boolean cached=tx.execute(s -> p.scope().revision()!=null?p.scope().revision().reasoningGenerated:
                reasoning.findByAttemptIdAndStageNo(p.scope().a().getId(),no).map(r -> r.generated).orElse(false));
        if(!old.stale() && (cached || !old.document().equals(EMPTY))) return old;
        String own=p.request().sources().stream().filter(x -> x.id().equals(no==1?"S1":"S3")).map(ReviewSource::text).findFirst().orElse("");
        if(own.isBlank()) throw new BusinessException("请先写下并保存你的判断");
        ReasoningDocument document=tutor.organize(d,p.scope().c(),p.scope().a(),p.request());
        return tx.execute(s -> {
            Prepared fresh=prepare(scope(d,id,no,token,true));writable(fresh.scope());
            if(!fresh.hash().equals(p.hash())) throw new BusinessException("生成期间正文或资料已变化，请重新整理");
            // A confirmation in another tab wins over a late model response.
            ReasoningView current=view(fresh);
            if(current.confirmed() && !current.stale()) return current;
            persist(fresh,document,false,true);return view(fresh);
        });
    }

    /** Called inside the original stage submission transaction; optional organization never blocks submission. */
    void freeze(DoctorAccount d,Long caseId,int no) {
        if(!enabled || !Set.of(1,3).contains(no)) return;
        TrainingAttempt a=attempts.findByCaseIdAndStudentId(caseId,d.getId()).orElse(null);
        if(a==null) return;
        TrainingReasoningRecord row=reasoning.findByAttemptIdAndStageNo(a.getId(),no).orElse(null);
        if(row==null || !row.confirmed || row.frozenAt!=null) return;
        Prepared p=prepare(scope(d,caseId,no,null,false));
        if(row.sourceHash.equals(p.hash())) { row.frozenAt=LocalDateTime.now();reasoning.save(row); }
    }

    public RevisionList list(DoctorAccount d,Long id) {
        return tx.execute(s -> {
            Scope sc=completed(d,id,false);
            String reference=referenceHash(reviews.get(d,id).sources());
            return new RevisionList(summary(sc.answer()),revisions.findByAttemptIdOrderByIdAsc(sc.a().getId()).stream()
                    .map(r -> revisionView(r,reference)).toList());
        });
    }
    public LearningRevision saveDraft(DoctorAccount d,Long id,RevisionInput input) {
        return tx.execute(s -> {
            Scope sc=completed(d,id,true);
            if(input==null || input.draftToken()==null) throw new BusinessException("缺少修订草稿标识");
            try { UUID.fromString(input.draftToken()); } catch(Exception e) { throw new BusinessException("修订草稿标识无效"); }
            TrainingLearningRevision row=revisions.findByAttemptIdAndDraftToken(sc.a().getId(),input.draftToken()).orElse(null);
            if(row!=null && row.submittedAt!=null) throw new BusinessException("修订版本已提交，请新建修订");
            if(row==null) {
                if(revisions.findByAttemptIdOrderByIdAsc(sc.a().getId()).stream().anyMatch(r -> r.submittedAt==null))
                    throw new BusinessException("已有未完成的修订草稿，请继续编辑");
                row=new TrainingLearningRevision(sc.a().getId(),input.draftToken());
                row.reasoningJson=training.encode(EMPTY);
            }
            row.summary=text(input.summary(),3000,"修订总结");row.changeReason=text(input.changeReason(),1000,"修改原因");
            row.updatedAt=LocalDateTime.now();
            if(row.sourceHash==null) row.sourceHash=prepare(withRevision(sc,row)).hash();
            revisions.save(row);
            return revisionView(row,referenceHash(reviews.get(d,id).sources()));
        });
    }
    public LearningRevision submitRevision(DoctorAccount d,Long id,RevisionInput input) {
        return tx.execute(s -> {
            Scope sc=completed(d,id,true);
            TrainingLearningRevision existing=input==null?null:revisions.findByAttemptIdAndDraftToken(sc.a().getId(),input.draftToken()).orElse(null);
            if(existing!=null && existing.submittedAt!=null) return revisionView(existing,referenceHash(reviews.get(d,id).sources()));
            saveDraft(d,id,input);
            TrainingLearningRevision row=revisions.findByAttemptIdAndDraftToken(sc.a().getId(),input.draftToken()).orElseThrow();
            if(row.summary.strip().length()<20 || row.changeReason.isBlank()) throw new BusinessException("修订总结至少20字，并填写修改原因");
            row.versionNo=revisions.findByAttemptIdOrderByIdAsc(sc.a().getId()).stream().map(r -> r.versionNo).filter(Objects::nonNull).max(Integer::compareTo).orElse(0)+1;
            row.submittedAt=LocalDateTime.now();row.updatedAt=row.submittedAt;
            revisions.save(row);
            return revisionView(row,referenceHash(reviews.get(d,id).sources()));
        });
    }
    public LearningRevision reviewRevision(DoctorAccount d,Long id,Long revisionId) {
        record ReviewPrep(Scope scope,TrainingLearningRevision row,List<ReviewSource> sources,String hash) {}
        ReviewPrep p=tx.execute(s -> {
            Scope sc=completed(d,id,false);
            TrainingLearningRevision row=revisions.findByIdAndAttemptId(revisionId,sc.a().getId()).filter(r -> r.submittedAt!=null)
                    .orElseThrow(() -> new BusinessException(404,"修订版本不存在或尚未提交"));
            List<ReviewSource> sources=reviews.get(d,id).sources();
            return new ReviewPrep(sc,row,sources,referenceHash(sources));
        });
        if(p.hash().equals(p.row().reviewHash) && p.row().reviewJson!=null) return revisionView(p.row(),p.hash());
        TrainingResultReviewService.View original=reviews.generate(d,id);
        List<ReviewSource> revisedSources=p.sources().stream().filter(x -> !Set.of("S3","SLEGACY").contains(x.id())).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        revisedSources.removeIf(x -> "S3A".equals(x.id()));
        revisedSources.add(new ReviewSource("S3","STUDENT","学生修订结果解读 · 版本 "+p.row().versionNo,p.row().summary));
        Prepared organized=prepare(withRevision(p.scope(),p.row()));
        if(p.row().reasoningConfirmed && p.row().sourceHash.equals(organized.hash()))
            add(revisedSources,"S3A","STUDENT","本次修订确认的依据整理（学生表达，不是病例事实）",p.row().reasoningJson);
        ReviewResult result=tutor.reviewResult(d,p.scope().c(),p.scope().a(),new ReviewRequest(revisedSources));
        ReviewPair pair=new ReviewPair(p.hash(),original,new TrainingResultReviewService.View(List.copyOf(revisedSources),result,LocalDateTime.now(),"UNSCORABLE"));
        return tx.execute(s -> {
            Scope fresh=completed(d,id,true);
            String hash=referenceHash(reviews.get(d,id).sources());
            if(!hash.equals(p.hash()) || !referenceHash(original.sources()).equals(hash)) throw new BusinessException("教师资料已更新，请重新复评");
            TrainingLearningRevision row=revisions.findByIdAndAttemptId(revisionId,fresh.a().getId()).orElseThrow();
            row.reviewHash=hash;row.reviewJson=training.encode(pair);revisions.save(row);return revisionView(row,hash);
        });
    }

    private Scope scope(DoctorAccount d,Long id,int no,String token,boolean lock) {
        training.requireStudent(d);
        if(!enabled) throw new BusinessException(404,"学习记录功能尚未开放");
        if(!Set.of(1,3).contains(no)) throw new BusinessException("仅支持初步判断和结果判断");
        TrainingAttempt a=(lock?attempts.lock(id,d.getId()):attempts.findByCaseIdAndStudentId(id,d.getId()))
                .orElseThrow(() -> new BusinessException("请先开始作答"));
        TrainingCase c=training.stagedVisible(d,id,a);
        if(!TrainingService.usesResultSynthesis(c)) throw new BusinessException("本题不支持学习记录");
        if(!a.submitted() && a.getCurrentStage()<no) throw new BusinessException(403,"请先完成上一阶段");
        TrainingStageAnswer answer=answers.findByAttemptIdAndStageNo(a.getId(),no).orElse(null);
        TrainingLearningRevision revision=null;
        if(token!=null) {
            if(no!=3 || !a.submitted()) throw new BusinessException(403,"全部阶段提交后才能修订");
            revision=revisions.findByAttemptIdAndDraftToken(a.getId(),token).orElseThrow(() -> new BusinessException(404,"修订草稿不存在"));
        }
        return new Scope(d,c,a,no,answer,revision);
    }
    private Scope completed(DoctorAccount d,Long id,boolean lock) {
        Scope sc=scope(d,id,3,null,lock);
        if(!sc.a().submitted()) throw new BusinessException(403,"全部阶段提交后才能修订");
        return sc;
    }
    private Scope withRevision(Scope sc,TrainingLearningRevision row) { return new Scope(sc.doctor(),sc.c(),sc.a(),3,sc.answer(),row); }
    private void writable(Scope sc) {
        if(sc.revision()!=null?sc.revision().submittedAt!=null:sc.answer()!=null && sc.answer().submitted())
            throw new BusinessException("本次作答已提交，新增内容请保存为学习修订");
    }
    private Prepared prepare(Scope sc) {
        List<ReviewSource> sources=new ArrayList<>();
        ConsultContent consult=training.decode(stage(sc.c(),1).getContentJson(),new TypeReference<ConsultContent>(){});
        add(sources,"C0","CASE","问诊与查体",training.encode(consult));
        String initial=answers.findByAttemptIdAndStageNo(sc.a().getId(),1).map(r -> training.decode(r.getAnswerJson(),new TypeReference<ConsultAnswer>(){}).impression()).orElse("");
        add(sources,"S1","STUDENT","你的初步判断",initial);
        if(sc.no()==3) {
            ResultContent result=training.decode(stage(sc.c(),3).getContentJson(),new TypeReference<ResultContent>(){});
            int i=0;
            for(LabBlock block:nz(result.labs())) for(LabMetric metric:nz(block.metrics()))
                add(sources,"L"+i++,"CASE",block.itemName()+" · "+metric.name(),metric.name()+" "+metric.value()+" "+Objects.toString(metric.unit(),"")+"；参考范围 "+Objects.toString(metric.reference(),"未提供"));
            i=0;
            for(ExamBlock exam:nz(result.exams())) add(sources,"E"+i++,"CASE",exam.itemName(),"所见："+training.encode(nz(exam.findings()))+"；资料局限："+String.join("；",nz(exam.qualityIssues()))+"；缺失："+String.join("；",nz(exam.missingInformation())));
            add(sources,"S3","STUDENT",sc.revision()==null?"你的结果判断":"你的修订总结",sc.revision()==null?summary(sc.answer()):sc.revision().summary);
        }
        ReasoningRequest request=new ReasoningRequest(sc.no(),List.copyOf(sources));
        if(sources.size()>120 || training.encode(request).length()>40000) throw new BusinessException("本题资料较多，请与教师人工复盘");
        return new Prepared(sc,request,sha(rules+training.encode(request)));
    }
    private ReasoningView view(Prepared p) {
        Scope sc=p.scope();
        TrainingReasoningRecord row=sc.revision()==null?reasoning.findByAttemptIdAndStageNo(sc.a().getId(),sc.no()).orElse(null):null;
        String savedHash=sc.revision()!=null?sc.revision().sourceHash:row==null?null:row.sourceHash;
        String document=sc.revision()!=null?sc.revision().reasoningJson:row==null?null:row.documentJson;
        boolean confirmed=sc.revision()!=null?sc.revision().reasoningConfirmed:row!=null && row.confirmed;
        boolean stale=savedHash!=null && !p.hash().equals(savedHash);
        boolean frozen=sc.revision()!=null?sc.revision().submittedAt!=null:row!=null && row.frozenAt!=null;
        List<ReviewSource> sources=frozen && row!=null?training.decode(row.sourcesJson,new TypeReference<List<ReviewSource>>(){}):p.request().sources();
        return new ReasoningView(p.hash(),sources,document==null?EMPTY:training.decode(document,new TypeReference<ReasoningDocument>(){}),
                confirmed && !stale,stale,frozen,sc.revision()!=null?sc.revision().submittedAt==null:sc.answer()==null || !sc.answer().submitted());
    }
    private void persist(Prepared p,ReasoningDocument document,boolean confirmed,boolean generated) {
        Scope sc=p.scope();
        if(sc.revision()!=null) {
            var row=sc.revision();row.reasoningJson=training.encode(document);row.sourceHash=p.hash();row.reasoningConfirmed=confirmed;row.reasoningGenerated=generated;
            row.updatedAt=LocalDateTime.now();revisions.save(row);
        } else {
            var row=reasoning.findByAttemptIdAndStageNo(sc.a().getId(),sc.no()).orElseGet(() -> new TrainingReasoningRecord(sc.a().getId(),sc.no()));
            row.save(p.hash(),training.encode(p.request().sources()),training.encode(document),confirmed);row.generated=generated;reasoning.save(row);
        }
    }
    private LearningRevision revisionView(TrainingLearningRevision row,String reference) {
        ReviewPair review=row.reviewJson==null || !reference.equals(row.reviewHash)?null:training.decode(row.reviewJson,new TypeReference<ReviewPair>(){});
        return new LearningRevision(row.id,row.draftToken,row.versionNo,row.summary,row.changeReason,row.submittedAt,review);
    }
    private String referenceHash(List<ReviewSource> sources) { return sha(rules+training.encode(sources.stream().filter(s -> !"STUDENT".equals(s.kind())).toList())); }
    private String summary(TrainingStageAnswer row) { return row==null?"":Objects.toString(training.decode(row.getAnswerJson(),new TypeReference<ResultAnswer>(){}).summary(),""); }
    private TrainingCaseStage stage(TrainingCase c,int no) { return stages.findByCaseIdAndStageNo(c.getId(),no).orElseThrow(() -> new BusinessException("阶段不存在")); }
    private static void add(List<ReviewSource> sources,String id,String kind,String label,String text) { if(text!=null && !text.isBlank()) sources.add(new ReviewSource(id,kind,label,text)); }
    private static <T> List<T> nz(List<T> list) { return list==null?List.of():list; }
    private static String text(String value,int max,String label) {
        String clean=Objects.toString(value,"").strip();if(clean.length()>max) throw new BusinessException(label+"最多"+max+"字");return clean;
    }
    private static String sha(String text) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))); }
        catch(Exception e) { throw new IllegalStateException(e); }
    }
}
