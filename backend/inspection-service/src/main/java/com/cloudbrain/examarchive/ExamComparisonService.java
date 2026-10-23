package com.cloudbrain.examarchive;

import com.cloudbrain.attachment.domain.ExamAttachment;
import com.cloudbrain.attachment.repository.ExamAttachmentRepository;
import com.cloudbrain.attachment.service.AttachmentStorageService;
import com.cloudbrain.examorder.repository.ExamOrderRepository;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.examai.ExamAiContracts.*;
import com.cloudbrain.common.examai.ExamComparisonContracts;
import com.cloudbrain.common.examai.ExamComparisonContracts.*;
import com.cloudbrain.common.internal.client.AiInternalClient;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.examai.ExamMediaService;
import com.cloudbrain.examai.ExamAiTaskRepository;
import jakarta.annotation.PreDestroy;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import static com.cloudbrain.examarchive.ArchiveContracts.*;

@Service
public class ExamComparisonService {
    private final ExamArchiveService archive;
    private final ExamAttachmentRepository attachments;
    private final AttachmentStorageService storage;
    private final ExamOrderRepository orders;
    private final ExamArchiveMetadataRepository metadata;
    private final ExamComparisonTaskRepository tasks;
    private final ExamAiTaskRepository analysisTasks;
    private final ExamMediaService media;
    private final AiInternalClient ai;
    private final TransactionTemplate tx;
    private final ThreadPoolExecutor workers=new ThreadPoolExecutor(2,2,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(8),r->{Thread t=new Thread(r,"exam-comparison");t.setDaemon(true);return t;},new ThreadPoolExecutor.AbortPolicy());
    public ExamComparisonService(ExamArchiveService archive,ExamComparisonTaskRepository tasks,ExamAiTaskRepository analysisTasks,ExamMediaService media,AiInternalClient ai,PlatformTransactionManager tm,
            ExamAttachmentRepository attachments,AttachmentStorageService storage,ExamOrderRepository orders,ExamArchiveMetadataRepository metadata){
        this.archive=archive;this.tasks=tasks;this.analysisTasks=analysisTasks;this.media=media;this.ai=ai;this.tx=new TransactionTemplate(tm);
        this.attachments=attachments;this.storage=storage;this.orders=orders;this.metadata=metadata;
    }
    @PreDestroy public void stop(){workers.shutdownNow();}
    @EventListener(ApplicationReadyEvent.class) public void recover(){tx.executeWithoutResult(s->tasks.findByStatusIn(List.of("PENDING","RUNNING")).forEach(t->t.fail("服务重启中断任务，请重新生成；手工资料已保留")));}
    public TaskView start(DoctorAccount doctor,Start input){
        ExamArchiveService.authorize(doctor);validateInput(input);
        Long id=tx.execute(s->{
            var pair=archive.pair(input.previousOrderId(),input.currentOrderId(),true);
            Metadata before=archive.meta(input.previousOrderId()),after=archive.meta(input.currentOrderId());
            if(before.revision()!=input.previousRevision() || after.revision()!=input.currentRevision())throw new BusinessException("检查条件版本已变化，请刷新");
            String profile=ExamArchiveService.profile(pair.get(0).getExamItem().getExamProfileCode());
            Compatibility compatibility=ExamArchiveService.compatibility(profile,before,after);
            if(!Set.of("PARTIAL","COMPARABLE").contains(compatibility.status()))throw new BusinessException("资料不可比较或待核对："+String.join("；",compatibility.missing())+String.join("；",compatibility.reasons()));
            for(Pair p:input.pairs()){attachment(input.previousOrderId(),p.previous());attachment(input.currentOrderId(),p.current());}
            // New attempts replace unfinished/unused drafts, but never rewrite a finalized historical report.
            tasks.findByCurrentOrderIdOrderByIdDesc(input.currentOrderId()).forEach(t->{if(Objects.equals(t.doctorId,doctor.getId())&&!Set.of("FINALIZED","FAILED","CANCELLED").contains(t.status)){t.status="STALE";t.revision++;}});
            ExamComparisonTask t=new ExamComparisonTask();t.previousOrderId=input.previousOrderId();t.currentOrderId=input.currentOrderId();t.doctorId=doctor.getId();t.profile=profile;
            t.inputJson=archive.encode(input);t.fingerprint=fingerprint(input);
            t.contextJson=archive.encode(List.of(context(pair.get(0).getOrderNo(),before,archive.row(pair.get(0)).report()),context(pair.get(1).getOrderNo(),after,archive.row(pair.get(1)).report()),String.join("；",compatibility.reasons())));
            return tasks.saveAndFlush(t).id;
        });
        try{workers.execute(()->run(id));}catch(RejectedExecutionException e){tx.executeWithoutResult(s->tasks.findById(id).orElseThrow().fail("对比队列已满，请稍后重试"));}
        return get(doctor,id);
    }
    public TaskView get(DoctorAccount doctor,Long id){ExamArchiveService.authorize(doctor);return tx.execute(s->{ExamComparisonTask t=locked(id);refresh(t);return view(t);});}
    public List<TaskView> list(DoctorAccount doctor,Long orderId){
        ExamArchiveService.authorize(doctor);
        return tx.execute(s->{archive.readOrder(orderId);return tasks.findByCurrentOrderIdOrderByIdDesc(orderId).stream().limit(30).map(this::view).toList();});
    }
    public TaskView confirm(DoctorAccount doctor,Long id,Review review){
        ExamArchiveService.authorize(doctor);
        return tx.execute(s->{ExamComparisonTask t=locked(id);owner(t,doctor);requireFresh(t);
            if(review==null || review.version()!=t.revision || !Set.of("SUCCEEDED","CONFIRMED").contains(t.status))throw new BusinessException("对比结果已变更或不能确认，请刷新");
            Start input=input(t);validateChanges(review.changes(),input);
            t.confirmedJson=archive.encode(review.changes());t.confirmedBy=doctor.getId();t.confirmedAt=LocalDateTime.now();t.status="CONFIRMED";t.phase="医生已确认";t.revision++;
            audit(t,"CONFIRM",doctor.getId(),review.changes());return view(t);
        });
    }
    public TaskView edit(DoctorAccount doctor,Long id,Version version){
        ExamArchiveService.authorize(doctor);return tx.execute(s->{ExamComparisonTask t=locked(id);owner(t,doctor);requireFresh(t);version(t,version);
            if(!Set.of("CONFIRMED","APPLIED","SUCCEEDED").contains(t.status))throw new BusinessException("此结果不能编辑");
            if(t.confirmedJson!=null)t.resultJson=t.confirmedJson;t.confirmedJson=null;t.status="SUCCEEDED";t.phase="待重新核对";t.revision++;audit(t,"EDIT",doctor.getId(),List.of());return view(t);
        });
    }
    public TaskView cancel(DoctorAccount doctor,Long id,Version version){
        ExamArchiveService.authorize(doctor);return tx.execute(s->{ExamComparisonTask t=locked(id);owner(t,doctor);version(t,version);
            if("FINALIZED".equals(t.status))throw new BusinessException("已归档采用结果不能取消");
            t.status="CANCELLED";t.phase="已取消";t.revision++;return view(t);
        });
    }
    public Applied apply(DoctorAccount doctor,Long id,Version version){
        ExamArchiveService.authorize(doctor);return tx.execute(s->{ExamComparisonTask t=locked(id);owner(t,doctor);requireFresh(t);version(t,version);
            if(!"PROCESSING".equals(archive.readOrder(t.currentOrderId).getStatus()))throw new BusinessException("历史报告只读，不能应用摘要");
            if(!Set.of("CONFIRMED","APPLIED").contains(t.status) || t.confirmedJson==null)throw new BusinessException("请先确认保留项");
            if(!"APPLIED".equals(t.status)){t.status="APPLIED";t.phase="已应用，待最终提交";t.appliedBy=doctor.getId();t.appliedAt=LocalDateTime.now();audit(t,"APPLY",doctor.getId(),changes(t));}
            return new Applied(t.id,t.revision,summary(t));
        });
    }
    /** Called before the completion order lock, in the same transaction, using a stable lock order. */
    public String acceptForCompletion(Long orderId,Long id,Integer revision){
        if(id==null)return null;
        ExamComparisonTask t=locked(id);
        if(!Objects.equals(t.currentOrderId,orderId))throw new BusinessException("对比结果不属于本次检查");
        requireFresh(t);
        if(revision==null || revision!=t.revision || !"APPLIED".equals(t.status) || t.confirmedJson==null)throw new BusinessException("对比结果未确认采用或版本过期，请重新核对");
        t.status="FINALIZED";t.phase="已随最终报告归档";return summary(t);
    }
    public void authorizeCompletion(DoctorAccount doctor,Long id){
        if(id==null)return;
        ExamArchiveService.authorize(doctor);
        owner(tasks.findById(id).orElseThrow(()->new BusinessException("对比任务不存在")),doctor);
    }
    public void invalidateForOrder(DoctorAccount doctor,Long orderId){
        ExamArchiveService.authorize(doctor);tx.executeWithoutResult(s->{orders.lock(orderId).orElseThrow();archive.readOrder(orderId);
            metadata.findById(orderId).ifPresent(m->{Metadata old=archive.decode(m.dataJson,Metadata.class);m.revision++;m.updatedAt=LocalDateTime.now();m.dataJson=archive.encode(new Metadata(old.acquiredAt(),old.dateSource(),old.region(),old.side(),old.view(),old.contrast(),old.plane(),old.speed(),old.gain(),old.doppler(),old.coverage(),old.confirmedFindings(),false,m.revision));});
            tasks.involving(orderId).forEach(t->{if(!Set.of("FINALIZED","FAILED","CANCELLED").contains(t.status)){t.status="STALE";t.phase="本次资料已修改";t.revision++;}});
        });
    }
    private void run(Long id){
        try{
            ExamComparisonTask snapshot=tx.execute(s->{ExamComparisonTask t=locked(id);if(!"PENDING".equals(t.status))return null;requireFresh(t);t.status="RUNNING";t.phase="读取所选影像";return t;});
            if(snapshot==null)return;
            Start input=input(snapshot);List<ImagePair> pairs=new ArrayList<>();long bytes=0;
            for(Pair p:input.pairs()){
                if(!running(id))return;
                ExamAttachment a=tx.execute(s->attachment(input.previousOrderId(),p.previous())),b=tx.execute(s->attachment(input.currentOrderId(),p.current()));
                ImageInput previous=media.prepare(a,p.previous(),1).get(0),current=media.prepare(b,p.current(),1).get(0);
                bytes+=previous.dataUrl().length()+current.dataUrl().length();if(bytes>96L*1024*1024)throw new BusinessException("图像编码超过96MB，请缩小对比范围");
                pairs.add(new ImagePair(previous,current));
            }
            String[] context=archive.decode(snapshot.contextJson,String[].class);List<Change> changes=new ArrayList<>();
            for(int i=0;i<pairs.size();i+=3){
                final int batch=i/3+1;
                boolean active=tx.execute(s->{var t=locked(id);if(!"RUNNING".equals(t.status))return false;requireFresh(t);t.phase="对照第 "+batch+" / "+((pairs.size()+2)/3)+" 批影像";return true;});
                if(!active)return;
                Response response=ai.compareExams(new Request(snapshot.profile,context[0],context[1],input.commonScope()+"；"+context[2],pairs.subList(i,Math.min(i+3,pairs.size()))));
                changes.addAll(response.changes());
            }
            validateChanges(changes,input);
            tx.executeWithoutResult(s->{var t=locked(id);if(!"RUNNING".equals(t.status))return;requireFresh(t);t.resultJson=archive.encode(changes);t.status="SUCCEEDED";t.phase="待医生核对";t.revision++;});
        }catch(Exception e){tx.executeWithoutResult(s->{var t=locked(id);if(Set.of("PENDING","RUNNING").contains(t.status))t.fail(e instanceof BusinessException?e.getMessage():"模型或存储服务调用失败，请重试；可继续手工处理，未生成模拟结果");});}
    }
    private boolean running(Long id){return tx.execute(s->tasks.findById(id).map(t->"RUNNING".equals(t.status)).orElse(false));}
    private ExamComparisonTask locked(Long id){
        var snapshot=tasks.findById(id).orElseThrow(()->new BusinessException(404,"对比任务不存在"));
        archive.pair(snapshot.previousOrderId,snapshot.currentOrderId,true);
        return tasks.lock(id).orElseThrow();
    }
    private void refresh(ExamComparisonTask t){if(Set.of("FAILED","CANCELLED","STALE","FINALIZED").contains(t.status))return;
        try{requireFresh(t);}catch(BusinessException e){t.status="STALE";t.phase="资料版本已变化";t.errorMessage=e.getMessage();t.revision++;}}
    private void requireFresh(ExamComparisonTask t){if("STALE".equals(t.status) || !Objects.equals(t.fingerprint,fingerprint(input(t))))throw new BusinessException("影像、检查条件或确认所见已变化，对比结果已过期");}
    private String fingerprint(Start input){
        StringBuilder value=new StringBuilder(archive.encode(input));
        for(Long id:List.of(input.previousOrderId(),input.currentOrderId())){
            value.append(archive.encode(archive.meta(id)));
            var order=archive.readOrder(id);value.append(order.getExamItem().getExamProfileCode());
            // Include the full ready attachment set: adding/deleting media also changes the material version.
            attachments.findByOrderIdAndStatusOrderByCreatedAtDesc(id,"READY").stream().sorted(Comparator.comparing(ExamAttachment::getId)).forEach(a->value.append(a.getId()).append(a.getObjectKey()).append(a.getConfirmedAt()).append(storage.objectFingerprint(a.getBucketName(),a.getObjectKey())));
            analysisTasks.findByOrderIdOrderByIdDesc(id).stream().filter(t->"ANALYSIS".equals(t.getKind())).findFirst().ifPresent(t->value.append(t.getId()).append(t.getConfirmedVersion()).append(t.getConfirmedJson()).append(t.getStatus()));
        }
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.toString().getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}
    }
    private ExamAttachment attachment(Long orderId,Selection selected){
        var order=archive.readOrder(orderId);var a=attachments.findById(selected.attachmentId()).orElseThrow(()->new BusinessException("附件不存在"));
        if(!a.isReady()||!orderId.equals(a.getOrderId())||!order.getPatient().getId().equals(a.getPatientId()))throw new BusinessException(403,"附件不属于所选检查或不可用");
        if(!"application/pdf".equals(a.getMimeType())&&!selected.pages().equals(List.of(1)))throw new BusinessException("图片只能选择第1页");return a;
    }
    static void validateInput(Start input){
        if(input==null||input.previousOrderId()==null||input.currentOrderId()==null||!input.correspondenceConfirmed()||ExamArchiveService.blank(input.commonScope())||input.commonScope().length()>2000||input.pairs()==null||input.pairs().isEmpty()||input.pairs().size()>12)
            throw new BusinessException("请核对共同范围并选择1–12组前后对应图像，总计最多24张/页");
        Set<String> pairKeys=new HashSet<>();
        for(Pair pair:input.pairs()){
            if(pair==null)throw new BusinessException("配对不能为空");
            for(Selection s:Arrays.asList(pair.previous(),pair.current())){
                if(s==null||s.attachmentId()==null||s.pages()==null||s.pages().size()!=1||s.pages().get(0)==null||s.pages().get(0)<1||!Set.of("ORIGINAL_IMAGE","EXISTING_REPORT").contains(Objects.toString(s.purpose(),""))
                    ||Objects.toString(s.view(),"").length()>200||Objects.toString(s.organ(),"").length()>200)throw new BusinessException("每侧须明确附件、用途与一个有效页码");
            }
            if(!pairKeys.add(ref(pair.previous())+"/"+ref(pair.current())))throw new BusinessException("重复配对不能作为多次检查");
        }
    }
    static void validateChanges(List<Change> changes,Start input){
        Set<String> previous=new HashSet<>(),current=new HashSet<>(),reports=new HashSet<>();
        input.pairs().forEach(p->{previous.add(ref(p.previous()));current.add(ref(p.current()));for(Selection s:List.of(p.previous(),p.current()))if("EXISTING_REPORT".equals(s.purpose()))reports.add(ref(s));});
        ExamComparisonContracts.validate(changes,previous,current);
        for(Change c:changes)if(!Set.of("REPORT","DOCTOR").contains(c.origin())&&java.util.stream.Stream.concat(c.previousRefs().stream(),c.currentRefs().stream()).anyMatch(reports::contains))throw new BusinessException("报告引用不能标记为独立影像观察");
    }
    static String ref(Selection s){return s.attachmentId()+":"+s.pages().get(0);}
    private String context(String no,Metadata m,String report){return "检查号："+no+"；医生核对事实："+archive.encode(m)+"；既有最终报告（不是独立图像识别）："+Objects.toString(report,"");}
    private Start input(ExamComparisonTask t){return archive.decode(t.inputJson,Start.class);}
    private List<Change> changes(ExamComparisonTask t){String data=t.confirmedJson!=null?t.confirmedJson:t.resultJson;return data==null?List.of():Arrays.asList(archive.decode(data,Change[].class));}
    private void owner(ExamComparisonTask t,DoctorAccount d){if(!Objects.equals(t.doctorId,d.getId()))throw new BusinessException(403,"只能确认或应用本人发起的对比任务");}
    private void version(ExamComparisonTask t,Version version){if(version==null||version.version()!=t.revision)throw new BusinessException("任务版本已变更，请刷新");}
    private String summary(ExamComparisonTask t){return "【前后检查对比】\n"+String.join("\n",changes(t).stream().map(c->c.structure()+"："+c.summary()+"（"+c.limitation()+"）").toList());}
    private void audit(ExamComparisonTask t,String action,Long doctor,List<Change> changes){List<Object> history=new ArrayList<>(Arrays.asList(archive.decode(t.auditJson,Object[].class)));history.add(Map.of("action",action,"version",t.revision,"doctorId",doctor,"at",LocalDateTime.now().toString(),"changes",changes));t.auditJson=archive.encode(history);}
    private TaskView view(ExamComparisonTask t){return new TaskView(t.id,t.previousOrderId,t.currentOrderId,t.status,t.phase,t.revision,input(t),changes(t),t.errorMessage,t.createdAt,"PROCESSING".equals(archive.readOrder(t.currentOrderId).getStatus()));}
}
