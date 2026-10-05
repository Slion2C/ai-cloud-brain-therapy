package com.cloudbrain.training;

import com.cloudbrain.attachment.domain.ExamAttachment;
import com.cloudbrain.attachment.repository.ExamAttachmentRepository;
import com.cloudbrain.attachment.service.AttachmentStorageService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.examai.ExamAiContracts.*;
import com.cloudbrain.common.lab.LabContracts;
import com.cloudbrain.common.lab.LabRules;
import com.cloudbrain.examai.ExamMediaService;
import com.cloudbrain.examai.ExamWorkflowService;
import com.cloudbrain.training.StagedContracts.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import java.util.*;

/**
 * Freezes one outpatient visit into the three stages of a staged case. Everything the student will see is copied:
 * consultation text, the order dictionary, confirmed exam findings, lab values and the exam images themselves
 * (to a training/ object prefix). Patient, visit and order ids are not carried over.
 */
@Component
public class StagedCaseBuilder {
    public record Built(String profile, ConsultContent consult, ConsultKey consultKey, OrderContent order, OrderKey orderKey,
            ResultContent result, ResultKey resultKey, List<Finding> aiFindings, List<Finding> teacherFindings,
            List<TrainingService.AnswerKey> findingKey, List<Media> media, Privacy privacy, Long patientId, Long registrationId) {
        public Built(String profile, ConsultContent consult, ConsultKey consultKey, OrderContent order, OrderKey orderKey,
                     ResultContent result, ResultKey resultKey, List<Finding> aiFindings, List<Finding> teacherFindings,
                     List<TrainingService.AnswerKey> findingKey, List<Media> media, Privacy privacy) {
            this(profile, consult, consultKey, order, orderKey, result, resultKey, aiFindings, teacherFindings,
                    findingKey, media, privacy, null, null);
        }
    }

    private final TrainingVisitReader visits;
    private final ExamWorkflowService workflow;
    private final ExamAttachmentRepository attachments;
    private final AttachmentStorageService storage;
    private final ExamMediaService mediaService;
    private final ObjectMapper json;

    public StagedCaseBuilder(TrainingVisitReader visits, ExamWorkflowService workflow, ExamAttachmentRepository attachments,
            AttachmentStorageService storage, ExamMediaService mediaService, ObjectMapper json) {
        this.visits=visits; this.workflow=workflow; this.attachments=attachments; this.storage=storage; this.mediaService=mediaService; this.json=json;
    }

    public Built build(Long registrationId) {
        TrainingVisitReader.Visit v=visits.read(registrationId);
        if(v.examOrders().isEmpty() && v.labOrders().isEmpty()) throw new BusinessException("该次挂号没有检查或检验单，不能生成分阶段案例");
        Privacy privacy=TrainingPrivacy.tokens(v.identifiers());
        TrainingVisitReader.Consult c=v.consult();

        ConsultContent consult=new ConsultContent(v.age(),v.gender(),v.allergyHistory(),c.chiefComplaint(),c.presentIllness(),c.pastHistory(),c.physicalExam());
        ConsultKey consultKey=new ConsultKey(c.initialDiagnosis(),null);

        List<OrderOption> options=new ArrayList<>();
        v.examItems().forEach(i -> options.add(new OrderOption("EXAM:"+i.id(),"EXAM",i.name(),i.category())));
        v.labItems().forEach(i -> options.add(new OrderOption("LAB:"+i.id(),"LAB",i.name(),i.category())));
        Set<String> ordered=new HashSet<>();
        v.examOrders().forEach(o -> ordered.add("EXAM:"+o.itemId()));
        v.labOrders().forEach(o -> ordered.add("LAB:"+o.itemId()));
        for(String code:ordered) if(options.stream().noneMatch(o -> o.code().equals(code)))
            throw new BusinessException("本次开单的项目已停用，请先在字典中启用后再生成案例");
        OrderKey orderKey=new OrderKey(options.stream().map(o -> new OrderKeyItem(o.code(),ordered.contains(o.code())?"REQUIRED":"UNNECESSARY",null)).toList(),null);

        // Exams: latest confirmed analysis per order, images copied so the case no longer depends on the order.
        List<ExamBlock> exams=new ArrayList<>();
        List<TeacherExam> teacherExams=new ArrayList<>();
        List<Finding> allAi=new ArrayList<>(), allTeacher=new ArrayList<>();
        List<Media> media=new ArrayList<>();
        Map<Long,String> mediaIds=new HashMap<>();
        String profile=null;
        for(TrainingVisitReader.OrderRef o:v.examOrders()) {
            ExamWorkflowService.TrainingSnapshot snap=workflow.latestConfirmedSnapshot(o.orderId());
            if(snap==null) throw new BusinessException("检查「"+o.itemName()+"」还没有已确认的影像所见，请先完成确认");
            if(profile==null) profile=snap.profile();
            Map<String,String> refMap=new HashMap<>();
            List<Source> sources=new ArrayList<>();
            for(Source s:snap.sources()) {
                String mid=mediaIds.computeIfAbsent(s.attachmentId(),id -> copy(o.orderId(),id,media));
                String ref=mid+":"+s.page();
                refMap.put(s.ref(),ref);
                sources.add(new Source(ref,null,s.page(),s.purpose(),s.view(),s.organ()));
            }
            List<Finding> ai=remap(snap.aiFindings(),refMap), teacher=remap(snap.confirmedFindings(),refMap);
            exams.add(new ExamBlock(o.itemName(),snap.profile(),allAi.size(),sources,ai,
                    Objects.requireNonNullElse(snap.qualityIssues(),List.of()),Objects.requireNonNullElse(snap.missingInformation(),List.of())));
            teacherExams.add(new TeacherExam(o.itemName(),teacher));
            allAi.addAll(ai); allTeacher.addAll(teacher);
        }
        // Default finding key: findings the teacher kept are ACCEPT, the rest need the teacher's reason before publishing.
        List<TrainingService.AnswerKey> findingKey=new ArrayList<>();
        for(int i=0;i<allAi.size();i++) {
            Finding f=allAi.get(i);
            boolean kept=allTeacher.stream().anyMatch(t -> Objects.equals(t.structure(),f.structure()) && Objects.equals(t.description(),f.description()));
            if(kept) findingKey.add(new TrainingService.AnswerKey(i,"ACCEPT",List.of(),null));
        }

        List<LabBlock> labs=new ArrayList<>();
        List<LabKey> labKeys=new ArrayList<>();
        labs(v,labs,labKeys);

        mediaIssues(media,privacy);
        return new Built(profile==null?"STAGED":profile,consult,consultKey,new OrderContent(options),orderKey,
                new ResultContent(exams,labs),new ResultKey(labKeys,teacherExams),allAi,allTeacher,findingKey,media,privacy,
                v.patientId(), v.registrationId());
    }

    public record LabBuilt(ReadingContent content, ReadingKey key, Privacy privacy, Long patientId, Long registrationId) {
        public LabBuilt(ReadingContent content, ReadingKey key, Privacy privacy) {
            this(content, key, privacy, null, null);
        }
    }
    /** A single-exam case with its own media copies; refs are remapped to "M{n}:{page}" as in staged cases. */
    public record ExamBuilt(List<Source> sources, List<Finding> aiFindings, List<Finding> teacherFindings, List<Media> media, Privacy privacy) {}
    /** Copies each attachment once, even when several sources (pages) use it. Call outside a DB transaction. */
    public ExamBuilt buildExam(ExamWorkflowService.TrainingSnapshot snap) {
        List<Media> media=new ArrayList<>();
        Map<Long,String> mediaIds=new HashMap<>();
        Map<String,String> refMap=new HashMap<>();
        List<Source> sources=new ArrayList<>();
        for(Source source:Objects.requireNonNullElse(snap.sources(),List.<Source>of())) {
            if(source.attachmentId()==null) throw new BusinessException("检查附件已不可用，请重新确认所见");
            String id=mediaIds.computeIfAbsent(source.attachmentId(),aid -> copy(snap.orderId(),aid,media));
            String ref=id+":"+source.page();
            refMap.put(source.ref(),ref);
            sources.add(new Source(ref,null,source.page(),source.purpose(),source.view(),source.organ()));
        }
        mediaIssues(media,snap.privacy());
        return new ExamBuilt(sources,remap(snap.aiFindings(),refMap),remap(snap.confirmedFindings(),refMap),media,snap.privacy());
    }
    /** Lab-reading case: only the lab results of the visit, plus age, gender and the chief complaint as the scene. */
    public LabBuilt buildLabReading(Long registrationId) {
        TrainingVisitReader.Visit v=visits.read(registrationId);
        if(v.labOrders().isEmpty()) throw new BusinessException("该次挂号没有检验单，不能生成检验判读题");
        List<LabBlock> labs=new ArrayList<>();
        List<LabKey> keys=new ArrayList<>();
        labs(v,labs,keys);
        if(keys.isEmpty()) throw new BusinessException("检验结果中没有指标，不能生成检验判读题");
        return new LabBuilt(new ReadingContent(v.age(),v.gender(),v.consult().chiefComplaint(),labs),new ReadingKey(keys,null),
                TrainingPrivacy.tokens(v.identifiers()), v.patientId(), v.registrationId());
    }

    /** One global metric index across all lab orders of the visit; the default key is the computed flag. */
    private void labs(TrainingVisitReader.Visit v,List<LabBlock> labs,List<LabKey> labKeys) {
        int metricIndex=0;
        for(TrainingVisitReader.LabRef o:v.labOrders()) {
            if(o.snapshotJson()==null) throw new BusinessException("检验「"+o.itemName()+"」还没有完成的结果，请先完成检验");
            LabContracts.Data data;
            try { data=json.readValue(o.snapshotJson(),LabContracts.Data.class); } catch(Exception e) { throw new BusinessException("检验「"+o.itemName()+"」结果格式无法读取"); }
            List<LabMetric> metrics=new ArrayList<>();
            for(LabContracts.Metric m:Objects.requireNonNullElse(data.metrics(),List.<LabContracts.Metric>of())) {
                metrics.add(new LabMetric(metricIndex,m.name(),m.rawValue(),m.unit(),m.referenceText()));
                labKeys.add(new LabKey(metricIndex,defaultFlag(m),null));
                metricIndex++;
            }
            labs.add(new LabBlock(o.itemName(),metrics));
        }
    }

    /** Computed flag when the value can be checked against its range; otherwise the reported flag if it is one we know. */
    static String defaultFlag(LabContracts.Metric m) {
        String f;
        try { f=LabRules.flag(m); } catch(RuntimeException e) { f="UNKNOWN"; }
        if("HIGH".equals(f) || "LOW".equals(f)) return f;
        if("WITHIN_RANGE".equals(f)) return "NORMAL";
        String reported=Objects.toString(m.reportedFlag(),"").strip().toUpperCase(Locale.ROOT);
        return StagedContracts.LAB_FLAGS.contains(reported)?reported:null;
    }
    private String copy(Long orderId,Long attachmentId,List<Media> media) {
        ExamAttachment a=attachments.findById(attachmentId).orElseThrow(() -> new BusinessException("检查附件已不可用，请重新确认所见"));
        if(!orderId.equals(a.getOrderId()) || !a.isReady()) throw new BusinessException("检查附件已不可用，请重新确认所见");
        String id="M"+(media.size()+1);
        String name=a.getObjectKey();
        int dot=name.lastIndexOf('.');
        String ext=dot>=0 && name.length()-dot<=6?name.substring(dot):"";
        String key="training/"+UUID.randomUUID()+"/"+id+ext;
        storage.copyObject(a.getBucketName(),a.getObjectKey(),key);
        media.add(new Media(id,a.getBucketName(),key,a.getMimeType()));
        return id;
    }
    /** PDF text layers are shown to students with the preview, so they are scanned too. Burned-in image text cannot be. */
    private void mediaIssues(List<Media> media,Privacy privacy) {
        for(Media m:media) {
            if(!"application/pdf".equals(m.mime())) continue;
            ExamMediaService.Preview first=mediaService.preview(m.bucket(),m.key(),m.mime(),1);
            for(int page=1;page<=first.pageCount();page++) {
                ExamMediaService.Preview p=page==1?first:mediaService.preview(m.bucket(),m.key(),m.mime(),page);
                if(TrainingPrivacy.contains(privacy,p.extractedText())) privacy.mediaIssues().add(m.id()+" 第"+page+"页文字层");
            }
        }
    }
    private static List<Finding> remap(List<Finding> findings,Map<String,String> refs) {
        if(findings==null) return List.of();
        return findings.stream().map(f -> new Finding(f.structure(),f.status(),f.description(),f.measurement(),f.origin(),
                f.sourceRefs()==null?List.of():f.sourceRefs().stream().map(r -> refs.getOrDefault(r,r)).toList(),f.limitation(),f.lesion3d())).toList();
    }
}
