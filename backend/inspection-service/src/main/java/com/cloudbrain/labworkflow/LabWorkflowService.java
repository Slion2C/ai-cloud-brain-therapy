package com.cloudbrain.labworkflow;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.lab.*;
import com.cloudbrain.common.internal.client.AiInternalClient;
import com.cloudbrain.common.internal.client.NotificationInternalClient;
import com.cloudbrain.common.examai.ExamAiContracts.ImageInput;
import com.cloudbrain.common.examai.ExamAiContracts.Source;
import com.cloudbrain.common.examai.ExamAiContracts.Selection;
import com.cloudbrain.attachment.service.AttachmentStorageService;
import com.cloudbrain.config.StorageProperties;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.examai.ExamMediaService;
import com.cloudbrain.laborder.domain.LabOrder;
import com.cloudbrain.laborder.dto.LabDoctorOrderDetailResponse;
import com.cloudbrain.laborder.repository.LabOrderRepository;
import com.cloudbrain.labresult.domain.LabResult;
import com.cloudbrain.labresult.dto.LabResultResponse;
import com.cloudbrain.labresult.repository.LabResultRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static com.cloudbrain.common.lab.LabContracts.*;
import static com.cloudbrain.common.lab.LabRules.*;
import static com.cloudbrain.labworkflow.LabWorkflowContracts.*;

@Service
public class LabWorkflowService {
    private final LabOrderRepository orders;
    private final LabResultRepository results;
    private final LabWorkspaceRepository workspaces;
    private final LabAttachmentRepository attachments;
    private final LabTaskRepository tasks;
    private final LabImportRepository imports;
    private final LabPatientRepository patients;
    private final AttachmentStorageService storage;
    private final StorageProperties properties;
    private final ExamMediaService media;
    private final AiInternalClient ai;
    private final NotificationInternalClient notifications;
    private final LabCriticalValues critical;
    private LabDeviceService labDevices;
    private final ObjectMapper json;
    private final TransactionTemplate tx;
    private final ThreadPoolExecutor workers=new ThreadPoolExecutor(2,2,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(8),r->{Thread t=new Thread(r,"lab-ai");t.setDaemon(true);return t;},new ThreadPoolExecutor.AbortPolicy());
    public LabWorkflowService(LabOrderRepository orders,LabResultRepository results,LabWorkspaceRepository workspaces,
        LabAttachmentRepository attachments,LabTaskRepository tasks,LabPatientRepository patients,AttachmentStorageService storage,
        StorageProperties properties,ExamMediaService media,AiInternalClient ai,NotificationInternalClient notifications,ObjectMapper json,PlatformTransactionManager tm,LabImportRepository imports,LabCriticalValues critical){
        this.orders=orders;this.results=results;this.workspaces=workspaces;this.attachments=attachments;this.tasks=tasks;this.patients=patients;
        this.storage=storage;this.properties=properties;this.media=media;this.ai=ai;this.notifications=notifications;this.json=json;this.tx=new TransactionTemplate(tm);this.imports=imports;this.critical=critical;
    }
    @org.springframework.beans.factory.annotation.Autowired
    void setLabDeviceService(LabDeviceService labDevices){this.labDevices=labDevices;}
    @PreDestroy public void stop(){workers.shutdownNow();}
    @EventListener(ApplicationReadyEvent.class) public void recover(){tx.executeWithoutResult(s->tasks.findByStatusIn(List.of("PENDING","RUNNING")).forEach(t->fail(t,"服务重启中断任务，请重试；手工资料已保留")));}
    static void authorize(DoctorAccount doctor){if(doctor==null||!Boolean.TRUE.equals(doctor.getEnabled())||!"lab".equals(doctor.getRoleId()))throw new BusinessException(403,"需要检验医生权限");}
    private LabOrder order(Long id,boolean lock){
        if(id==null)throw new BusinessException("订单不能为空");
        if(lock)orders.lock(id).orElseThrow(()->new BusinessException(404,"检验订单不存在"));
        return orders.findWithDetailById(id).orElseThrow(()->new BusinessException(404,"检验订单不存在"));
    }
    private void mutable(LabOrder o){if(!"PROCESSING".equals(o.getStatus()))throw new BusinessException("只能编辑进行中的检验，已完成报告只读");}
    private LabProfile profile(LabOrder o){
        String code=o.getLabItem()==null?null:o.getLabItem().getLabProfileCode();
        if(code==null||code.isBlank())return null;
        try{return LabProfile.valueOf(code);}catch(IllegalArgumentException ignored){return null;}
    }
    private String profileName(LabOrder o){LabProfile p=profile(o);return p==null?"UNSTRUCTURED":p.name();}
    private String comparisonMode(LabOrder o,Data data){if(data==null||data.sampling()==null||data.metrics()==null||data.metrics().isEmpty())return "NONE";return profile(o)==null?"MANUAL":"STANDARD";}
    private String metricName(Metric metric){return text(metric.name()).toLowerCase(Locale.ROOT);}
    private boolean sameMetric(Metric previous,Metric current){
        if(!text(current.code()).isEmpty()||!text(previous.code()).isEmpty())return !text(current.code()).isEmpty()&&Objects.equals(current.code(),previous.code());
        return !metricName(current).isEmpty()&&Objects.equals(metricName(current),metricName(previous));
    }
    private LabWorkspace workspace(LabOrder o){return workspaces.findById(o.getId()).orElseGet(()->new LabWorkspace(o.getId(),encode(new Data(new Sampling(null,"",Objects.toString(o.getLabItem().getSampleType(),""),"UNKNOWN","",false),List.of(),"","",""))));}
    private Workspace view(LabWorkspace w){return new Workspace(w.revision,w.confirmed,decode(w.dataJson,Data.class));}
    private Detail detail(LabOrder o){
        LabResult result=results.findByLabOrderId(o.getId()).orElse(null);Workspace workspace=view(workspace(o));
        if(result!=null&&result.getSnapshotJson()!=null)workspace=new Workspace(workspace.version(),true,decode(result.getSnapshotJson(),Data.class));
        return new Detail(LabDoctorOrderDetailResponse.of(o),o.getLabItem().getLabProfileCode(),workspace,files(o.getId()),result==null?null:LabResultResponse.of(result),result==null?null:result.getAcceptedDraftId(),result==null?null:result.getAcceptedComparisonId());
    }
    public Detail detail(DoctorAccount d,Long id){authorize(d);return tx.execute(s->detail(order(id,false)));}
    public Workbench workbench(DoctorAccount d,String status,String keyword,int page,int size){
        authorize(d);pagination(page,size);if(!Set.of("ALL","PENDING","PROCESSING","COMPLETED","CANCELLED").contains(status))throw new BusinessException("状态无效");
        String q=text(keyword);if(q.length()>100)throw new BusinessException("搜索内容过长");
        return tx.execute(s->{var found=orders.workbench(status,q,PageRequest.of(page,size));Map<String,Long> counts=new LinkedHashMap<>();
            for(String key:List.of("PENDING","PROCESSING","COMPLETED","CANCELLED"))counts.put(key,0L);
            orders.counts(q).forEach(row->counts.put((String)row[0],(Long)row[1]));counts.put("ALL",counts.values().stream().mapToLong(Long::longValue).sum());
            return new Workbench(new Page<>(found.map(LabDoctorOrderDetailResponse::of).getContent(),found.getTotalElements(),page,size),counts);});
    }
    public Detail startOrder(DoctorAccount d,Long id){return startOrder(d,id,null);}
    public Detail startOrder(DoctorAccount d,Long id,Long deviceId){authorize(d);if(labDevices!=null)labDevices.start(d,id,deviceId);return tx.execute(s->{LabOrder o=order(id,true);if(!"PENDING".equals(o.getStatus()))throw new BusinessException("只有待检验订单可以开始");o.startProcessing();return detail(o);});}
    public Workspace save(DoctorAccount doctor,Long id,Save request){
        authorize(doctor);return tx.execute(s->{LabOrder o=order(id,true);mutable(o);LabWorkspace w=workspace(o);
            if(request==null||w.revision!=request.version())throw new BusinessException("草稿已被更新，请刷新并核对本地修改");
            LabRules.validate(request.data(),profile(o),false);validateRefs(o,request.data());Data old=decode(w.dataJson,Data.class);
            boolean changed=!Objects.equals(old.sampling(),request.data().sampling())||!Objects.equals(old.metrics(),request.data().metrics())||!Objects.equals(old.verificationNote(),request.data().verificationNote());
            if(changed){
                for(Metric before:old.metrics())if("LIS_IMPORT".equals(before.origin()))request.data().metrics().stream().filter(m->m.id().equals(before.id())).forEach(m->{if(!m.origin().equals(before.origin())||!m.refs().equals(before.refs()))throw new BusinessException("导入指标的来源不可更换；可更正指标值并保留来源记录");});
                List<Object> history=new ArrayList<>(Arrays.asList(decode(Objects.toString(w.confirmationHistory,"[]"),Object[].class)));
                history.add(Map.of("action","EDIT_DATA","doctorId",doctor.getId(),"at",LocalDateTime.now().toString(),"before",old,"after",request.data()));w.confirmationHistory=encode(history);
            }
            w.dataJson=encode(request.data());w.revision++;w.updatedAt=LocalDateTime.now();
            if(changed){w.confirmed=false;w.confirmedBy=null;invalidate(id);}
            workspaces.save(w);return view(w);});
    }
    public Workspace confirmData(DoctorAccount doctor,Long id,Version v){
        authorize(doctor);return tx.execute(s->{LabOrder o=order(id,true);mutable(o);LabWorkspace w=workspace(o);
            if(v==null||v.version()!=w.revision)throw new BusinessException("资料版本已变化，请刷新");Data data=decode(w.dataJson,Data.class);
            LabRules.validate(data,profile(o),true);validateRefs(o,data);
            boolean warnings=data.metrics().stream().anyMatch(m->"REPORT".equals(m.origin()))&&tasks.findTop30ByOrderIdOrderByIdDesc(id).stream().filter(t->"ANALYSIS".equals(t.kind)&&"SUCCEEDED".equals(t.status)&&t.resultJson!=null).findFirst().map(t->!decode(t.resultJson,Analysis.class).warnings().isEmpty()).orElse(false);
            if(warnings&&text(data.verificationNote()).isEmpty())throw new BusinessException("识别发现资料缺口或冲突，请填写核对处理说明");
            w.confirmed=true;w.confirmedBy=doctor.getId();w.revision++;w.updatedAt=LocalDateTime.now();
            List<Object> history=new ArrayList<>(Arrays.asList(decode(Objects.toString(w.confirmationHistory,"[]"),Object[].class)));
            history.add(Map.of("version",w.revision,"doctorId",doctor.getId(),"at",w.updatedAt.toString(),"data",data));w.confirmationHistory=encode(history);
            workspaces.save(w);return view(w);});
    }
    private List<Attachment> files(Long id){return attachments.findByOrderIdAndStatusOrderByIdAsc(id,"READY").stream().map(a->new Attachment(a.id,a.originalName,a.mimeType,a.sizeBytes)).toList();}
    private LabAttachment attachment(LabOrder o,Long id){LabAttachment a=attachments.findById(id).orElseThrow(()->new BusinessException(404,"附件不存在"));
        if(!Objects.equals(a.orderId,o.getId())||!Objects.equals(a.patientId,o.getPatient().getId()))throw new BusinessException(403,"附件不属于此检验患者或订单");return a;}
    private LabAttachment ready(LabOrder o,Long id){LabAttachment a=attachment(o,id);if(!"READY".equals(a.status))throw new BusinessException("附件尚未确认或已删除");return a;}
    public SignedUpload upload(DoctorAccount d,Long id,Upload request){
        authorize(d);return tx.execute(s->{LabOrder o=order(id,true);mutable(o);
            if(request==null||text(request.originalName()).isEmpty()||request.originalName().length()>255||!Set.of("image/jpeg","image/png","image/webp","application/pdf").contains(text(request.mimeType()))||request.sizeBytes()<1||request.sizeBytes()>50L*1024*1024)throw new BusinessException("仅支持50MB以内的JPG、PNG、WebP和PDF");
            LabAttachment a=new LabAttachment();a.orderId=id;a.patientId=o.getPatient().getId();a.doctorId=d.getId();a.originalName=request.originalName();a.mimeType=request.mimeType();a.sizeBytes=request.sizeBytes();
            a.bucketName=properties.getMinio().getLabBucket();a.objectKey="lab/"+id+"/"+UUID.randomUUID();a.stagingKey=a.objectKey;attachments.saveAndFlush(a);
            return new SignedUpload(a.id,storage.presignedUploadUrl(a.bucketName,a.objectKey,a.mimeType));});
    }
    public List<Attachment> confirmUpload(DoctorAccount d,Long id,Long attachmentId){
        authorize(d);return tx.execute(s->{LabOrder o=order(id,true);mutable(o);LabAttachment a=attachment(o,attachmentId);
            if(!Objects.equals(a.doctorId,d.getId()))throw new BusinessException(403,"只能确认本人上传的附件");
            if("READY".equals(a.status))return files(id);if(!"PENDING".equals(a.status))throw new BusinessException("附件已删除");
            if(storage.statObjectSize(a.bucketName,a.objectKey).orElse(0L)!=a.sizeBytes)throw new BusinessException("上传文件大小不匹配");
            a.objectKey=storage.sealObject(a.bucketName,a.objectKey);media.preview(a.bucketName,a.objectKey,a.mimeType,1);a.status="READY";touchMaterials(o);return files(id);});
    }
    public void deleteAttachment(DoctorAccount d,Long id,Long attachmentId){authorize(d);tx.executeWithoutResult(s->{LabOrder o=order(id,true);mutable(o);LabAttachment a=attachment(o,attachmentId);
        a.status="DELETED";touchMaterials(o);storage.deleteObject(a.bucketName,a.objectKey);storage.deleteObject(a.bucketName,a.stagingKey);});}
    public ExamMediaService.Preview preview(DoctorAccount d,Long id,Long aid,int page){authorize(d);return tx.execute(s->{LabAttachment a=ready(order(id,false),aid);return media.preview(a.bucketName,a.objectKey,a.mimeType,page);});}
    private void touchMaterials(LabOrder o){LabWorkspace w=workspace(o);w.confirmed=false;w.confirmedBy=null;w.revision++;w.updatedAt=LocalDateTime.now();workspaces.save(w);invalidate(o.getId());}
    private void validateRefs(LabOrder o,Data data){
        Map<Long,Integer> pageCounts=new HashMap<>();
        for(Metric m:data.metrics())for(String ref:m.refs()){
            if("LIS_IMPORT".equals(m.origin())){
                String[] parts=ref.split(":");LabImportBatch b=imports.findById(Long.valueOf(parts[1])).orElseThrow(()->new BusinessException("导入来源不存在"));
                if(!b.orderId.equals(o.getId())||!b.patientId.equals(o.getPatient().getId())||!"IMPORTED".equals(b.status))throw new BusinessException("导入来源未确认或不属于当前患者订单");
                if(!m.id().equals("lis-"+parts[1]+"-"+parts[2])||decode(b.parsedJson,LabImportContracts.Parsed.class).rows().stream().noneMatch(r->r.row()==Integer.parseInt(parts[2])))throw new BusinessException("导入指标来源行无效");
                continue;
            }
            String[] parts=ref.split(":");Long aid;int page;try{aid=Long.valueOf(parts[0]);page=Integer.parseInt(parts[1]);}catch(Exception e){throw new BusinessException("附件页码来源无效");}
            int count=pageCounts.computeIfAbsent(aid,k->{LabAttachment a=ready(o,k);return media.preview(a.bucketName,a.objectKey,a.mimeType,1).pageCount();});
            if(page>count)throw new BusinessException("指标引用的页码不存在");
        }
    }
    private void invalidate(Long id){tasks.involving(id).forEach(t->{if(!Set.of("FINALIZED","FAILED","CANCELLED","STALE").contains(t.status)){t.status="STALE";t.phase="资料已变更";t.revision++;}});}
    private Data facts(LabOrder o){
        if("COMPLETED".equals(o.getStatus()))return results.findByLabOrderId(o.getId()).filter(r->r.getSnapshotJson()!=null).map(r->decode(r.getSnapshotJson(),Data.class)).orElseThrow(()->new BusinessException("历史报告未结构化，仅供查阅"));
        LabWorkspace w=workspace(o);if(!w.confirmed)throw new BusinessException("请先确认本次指标数据");return decode(w.dataJson,Data.class);
    }
    private List<LabOrder> pair(Long previous,Long current,boolean lock){
        if(previous==null||current==null||previous.equals(current))throw new BusinessException("请选择两次不同检验");
        if(lock)for(Long id:new TreeSet<>(List.of(previous,current)))order(id,true);
        LabOrder a=order(previous,false),b=order(current,false);
        if(!"COMPLETED".equals(a.getStatus())||!Set.of("PROCESSING","COMPLETED").contains(b.getStatus()))throw new BusinessException("前次需已归档，本次需进行中或已完成");
        if(!a.getPatient().getId().equals(b.getPatient().getId())||a.getLabItem()==null||b.getLabItem()==null||!Objects.equals(a.getLabItem().getId(),b.getLabItem().getId()))throw new BusinessException("需为同一患者、同一检验项目");return List.of(a,b);
    }
    private List<Difference> differences(LabOrder a,LabOrder b){
        Data x=facts(a),y=facts(b);List<Difference> rows=new ArrayList<>();
        String profileCode=profile(a)==null?"UNSTRUCTURED":profile(a).name();
        for(Metric current:y.metrics()){
            if(profile(a)!=null&&text(current.code()).isEmpty())continue;
            List<Metric> matches=x.metrics().stream().filter(previous->sameMetric(previous,current)).toList();
            if(matches.size()!=1||y.metrics().stream().filter(m->sameMetric(m,current)).count()!=1)continue;
            Metric previous=matches.get(0);rows.add(LabRules.difference(profileCode,x.sampling(),y.sampling(),previous,current,a.getId()+":"+previous.id(),b.getId()+":"+current.id()));
        }
        return rows;
    }
    public PairView compareConditions(DoctorAccount d,Long previous,Long current){authorize(d);return tx.execute(s->{var pair=pair(previous,current,false);return new PairView(detail(pair.get(0)),detail(pair.get(1)),differences(pair.get(0),pair.get(1)));});}
    private String fingerprint(Long id,Long previous){
        StringBuilder value=new StringBuilder();for(Long oid:previous==null?List.of(id):List.of(previous,id)){
            LabOrder o=order(oid,false);Data data="COMPLETED".equals(o.getStatus())?facts(o):decode(workspace(o).dataJson,Data.class);
            value.append(encode(List.of(data.sampling(),data.metrics(),text(data.verificationNote())))).append(profileName(o));
            attachments.findByOrderIdAndStatusOrderByIdAsc(oid,"READY").forEach(a->value.append(a.id).append(storage.objectFingerprint(a.bucketName,a.objectKey)));
        }
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.toString().getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}
    }
    private void fresh(LabTask t){if("STALE".equals(t.status)||!t.fingerprint.equals(fingerprint(t.orderId,t.previousOrderId)))throw new BusinessException("资料或附件已变化，此任务已过期");}
    private LabTask lockedTask(Long id){
        // Read only immutable routing fields before taking the order lock. Loading the entity
        // here would cache a version that an async worker can update while this thread waits.
        var route=tasks.coordinates(id).orElseThrow(()->new BusinessException(404,"任务不存在"));
        if(route.getPreviousOrderId()==null)order(route.getOrderId(),true);else pair(route.getPreviousOrderId(),route.getOrderId(),true);
        return tasks.lock(id).orElseThrow(()->new BusinessException(404,"任务不存在"));}
    private void owner(LabTask t,DoctorAccount d){if(!Objects.equals(t.doctorId,d.getId()))throw new BusinessException(403,"只能修改本人发起的任务");}
    private void version(LabTask t,int version){if(t.revision!=version)throw new BusinessException("任务版本已更新，请刷新");}
    private TaskView taskView(LabTask t){return new TaskView(t.id,t.orderId,t.previousOrderId,t.kind,t.status,t.phase,t.revision,t.resultJson==null?null:decode(t.confirmedJson==null?t.resultJson:t.confirmedJson,Object.class),t.errorMessage,t.createdAt,decode(t.inputJson,Start.class),Math.max(0,Duration.between(t.createdAt,LocalDateTime.now()).getSeconds()));}
    public TaskView task(DoctorAccount d,Long id){authorize(d);return tx.execute(s->{LabTask t=lockedTask(id);if(!Set.of("FINALIZED","FAILED","STALE","CANCELLED").contains(t.status))try{fresh(t);}catch(BusinessException e){t.status="STALE";t.phase="资料已变更";t.revision++;}return taskView(t);});}
    public List<TaskView> tasks(DoctorAccount d,Long id){authorize(d);List<Long> ids=tx.execute(s->{order(id,false);return tasks.findTop30ByOrderIdOrderByIdDesc(id).stream().map(t->t.id).toList();});return ids.stream().map(t->task(d,t)).toList();}
    public TaskView startTask(DoctorAccount d,Long id,Start input){
        authorize(d);if(input==null||!Set.of("ANALYSIS","REPORT","COMPARISON").contains(text(input.kind())))throw new BusinessException("任务类型无效");
        Long taskId=tx.execute(s->{
            LabOrder o;if("COMPARISON".equals(input.kind()))o=pair(input.previousOrderId(),id,true).get(1);else{o=order(id,true);mutable(o);}
            if(workspace(o).revision!=input.version())throw new BusinessException("草稿版本已变化，请保存并刷新");
            if(!"COMPARISON".equals(input.kind())&&profile(o)==null)throw new BusinessException("此检验项目尚未配置结构化检验类型，仅支持手工录入");
            if("COMPARISON".equals(input.kind())&&profile(o)==null)throw new BusinessException("无标准检验类型仅支持人工前后对比，不生成AI摘要");
            if("ANALYSIS".equals(input.kind())){validateSelections(o,input.selections());touchMaterials(o);}else facts(o);
            if("COMPARISON".equals(input.kind()))selectedDifferences(input,id);
            tasks.findTop30ByOrderIdOrderByIdDesc(id).stream().filter(t->t.kind.equals(input.kind())&&Objects.equals(t.doctorId,d.getId())).forEach(t->{if(!Set.of("FINALIZED","FAILED","CANCELLED","STALE").contains(t.status)){t.status="STALE";t.revision++;}});
            LabTask t=new LabTask();t.orderId=id;t.previousOrderId="COMPARISON".equals(input.kind())?input.previousOrderId():null;t.kind=input.kind();t.doctorId=d.getId();t.inputJson=encode(input);t.fingerprint=fingerprint(id,t.previousOrderId);
            Map<String,Object> snapshot=new LinkedHashMap<>();snapshot.put("action","START");snapshot.put("doctorId",d.getId());snapshot.put("version",input.version());snapshot.put("data",decode(workspace(o).dataJson,Data.class));snapshot.put("input",input);
            if(t.previousOrderId!=null)snapshot.put("previousData",facts(order(t.previousOrderId,false)));t.auditJson=encode(List.of(snapshot));tasks.saveAndFlush(t);return t.id;
        });
        try{workers.execute(()->run(taskId));}catch(RejectedExecutionException e){tx.executeWithoutResult(s->fail(lockedTask(taskId),"任务队列已满，请稍后重试"));}return task(d,taskId);
    }
    private void validateSelections(LabOrder o,List<Selection> selected){
        if(selected==null||selected.isEmpty())throw new BusinessException("请选择需要识别的报告页");Set<String> seen=new HashSet<>();
        for(Selection selection:selected){if(selection==null||selection.attachmentId()==null||selection.pages()==null||selection.pages().isEmpty())throw new BusinessException("请明确选择每份附件的页码范围");
            LabAttachment a=ready(o,selection.attachmentId());int count=media.preview(a.bucketName,a.objectKey,a.mimeType,1).pageCount();
            for(Integer page:selection.pages())if(page==null||page<1||page>count||!seen.add(a.id+":"+page))throw new BusinessException("选中页码无效或重复");}
        if(seen.size()>24)throw new BusinessException("单次最多24张或页，不会自动截断");
    }
    private List<Difference> selectedDifferences(Start input,Long id){
        if(!input.correspondenceConfirmed())throw new BusinessException("请先核对前后采样、标本、单位和方法限制");
        if(input.codes()==null||input.codes().isEmpty()||input.codes().size()>50||new HashSet<>(input.codes()).size()!=input.codes().size())throw new BusinessException("请选择1–50项不重复的共同指标");
        var p=pair(input.previousOrderId(),id,false);List<Difference> all=differences(p.get(0),p.get(1));List<Difference> selected=new ArrayList<>();
        for(String code:input.codes()){Difference row=all.stream().filter(x->x.code().equals(code)).findFirst().orElseThrow(()->new BusinessException("所选指标不在共同范围内"));if("INCOMPATIBLE".equals(row.status()))throw new BusinessException(row.name()+"："+row.limitation());selected.add(row);}return selected;
    }
    private void run(Long id){
        try{
            LabTask snapshot=tx.execute(s->{LabTask t=lockedTask(id);if(!"PENDING".equals(t.status))return null;fresh(t);t.status="RUNNING";t.phase="准备资料";return t;});if(snapshot==null)return;
            Start input=decode(snapshot.inputJson,Start.class);Object output;
            if("ANALYSIS".equals(snapshot.kind)){
                List<ImageInput> images=new ArrayList<>();long bytes=0;
                for(Selection selection:input.selections())for(int page:selection.pages()){
                    if(!phase(id,"读取报告页 "+(images.size()+1)))return;
                    LabAttachment a=tx.execute(s->ready(order(snapshot.orderId,false),selection.attachmentId()));
                    var preview=media.preview(a.bucketName,a.objectKey,a.mimeType,page);bytes+=preview.dataUrl().length();if(bytes>96L*1024*1024)throw new BusinessException("报告编码超过96MB，请缩小范围");
                    images.add(new ImageInput(new Source(a.id+":"+page,a.id,page,"EXISTING_REPORT","",""),preview.dataUrl(),preview.extractedText()));
                }
                // The patient's name is kept for the local post-check only. The
                // external model receives the profile and project, never identity text.
                String[] context=tx.execute(s->{LabOrder o=order(snapshot.orderId,false);return new String[]{profileName(o),"项目："+o.getLabItem().getName(),o.getPatient().getName()};});
                List<Metric> metrics=new ArrayList<>();List<String> warnings=new ArrayList<>(),times=new ArrayList<>(),samples=new ArrayList<>(),names=new ArrayList<>();
                for(int i=0;i<images.size();i+=6){if(!phase(id,"识别报告第 "+(i/6+1)+" / "+((images.size()+5)/6)+" 批"))return;
                    Analysis result=ai.analyzeLab(new AnalysisRequest(context[0],context[1],images.subList(i,Math.min(i+6,images.size()))));metrics.addAll(result.metrics());warnings.addAll(result.warnings());times.add(text(result.sampleTimeText()));samples.add(text(result.sampleTypeText()));names.add(text(result.patientLabel()));}
                if(metrics.size()>200)throw new BusinessException("识别指标超过200项，请缩小范围");
                Set<String> codes=new HashSet<>();for(Metric m:metrics)if(!text(m.code()).isEmpty()&&!codes.add(m.code()))warnings.add("同一指标出现多行，请核对采样批次并删除重复项："+m.name());
                if(times.stream().filter(t->!t.isEmpty()).distinct().count()>1)warnings.add("多批报告采样文字不一致，请核对是否为同次采样");
                if(names.stream().filter(t->!t.isEmpty()).distinct().count()>1)warnings.add("报告患者标识不一致，请逐页核对患者身份");
                if(names.stream().anyMatch(t->!t.isEmpty()&&!Objects.equals(t,context[2])))warnings.add("报告患者标识与订单不一致，请逐页核对患者身份");
                if(samples.stream().filter(t->!t.isEmpty()).distinct().count()>1)warnings.add("报告标本类型不一致，请核对是否可归入同次检验");
                output=new Analysis(metrics,warnings.stream().distinct().toList(),String.join("；",times),String.join("；",samples),String.join("；",names));
            }else if("REPORT".equals(snapshot.kind)){
                if(!phase(id,"检索检验知识并生成报告"))return;
                ReportRequest request=tx.execute(s->{LabOrder o=order(snapshot.orderId,false);return new ReportRequest(profileName(o),facts(o),text(o.getClinicalDiagnosis())+"；"+text(o.getPurpose()));});output=ai.reportLab(request);
            }else{
                if(!phase(id,"分析已核对的前后指标"))return;
                ComparisonRequest request=tx.execute(s->{var p=pair(snapshot.previousOrderId,snapshot.orderId,false);return new ComparisonRequest(profileName(p.get(0)),facts(p.get(0)).sampling(),facts(p.get(1)).sampling(),selectedDifferences(input,snapshot.orderId));});
                output=ai.compareLab(request);validateChanges(((Comparison)output).changes(),request.differences());
            }
            tx.executeWithoutResult(s->{LabTask t=lockedTask(id);if(!"RUNNING".equals(t.status))return;fresh(t);t.resultJson=encode(output);t.status="SUCCEEDED";t.phase="待医生核对";t.revision++;});
        }catch(Exception e){tx.executeWithoutResult(s->{tasks.lock(id).ifPresent(t->{if(Set.of("PENDING","RUNNING").contains(t.status))fail(t,e instanceof BusinessException?e.getMessage():"模型或存储服务不可用，请重试；可继续手工填写，未生成模拟结果");});});}
    }
    private boolean phase(Long id,String phase){return tx.execute(s->{LabTask t=lockedTask(id);if(!"RUNNING".equals(t.status))return false;fresh(t);t.phase=phase;return true;});}
    private void fail(LabTask t,String message){t.status="FAILED";t.phase="处理失败";t.errorMessage=Objects.toString(message,"处理失败").substring(0,Math.min(1000,Objects.toString(message,"处理失败").length()));}
    static void validateChanges(List<Change> changes,List<Difference> differences){
        if(changes==null||changes.isEmpty()||changes.size()>differences.size())throw new BusinessException("请保留有效对比项");Set<String> seen=new HashSet<>();
        for(Change c:changes){if(c==null)throw new BusinessException("对比项不能为空");Difference row=differences.stream().filter(d->d.code().equals(c.code())).findFirst().orElseThrow(()->new BusinessException("对比指标不存在"));
            if(!seen.add(c.code())||!Objects.equals(row.previousRef(),c.previousRef())||!Objects.equals(row.currentRef(),c.currentRef())||text(c.summary()).isEmpty()||c.summary().length()>2000||!Objects.equals(row.limitation(),c.limitation()))throw new BusinessException("对比来源、摘要或不可省略的适用限制无效");}
    }
    private void audit(LabTask t,String action,DoctorAccount d){List<Object> history=new ArrayList<>(Arrays.asList(decode(t.auditJson,Object[].class)));Map<String,Object> entry=new LinkedHashMap<>();entry.put("action",action);entry.put("doctorId",d.getId());entry.put("version",t.revision);entry.put("at",LocalDateTime.now().toString());if(t.resultJson!=null)entry.put("candidate",decode(t.resultJson,Object.class));if(t.confirmedJson!=null)entry.put("confirmed",decode(t.confirmedJson,Object.class));history.add(entry);t.auditJson=encode(history);}
    public TaskView confirmTask(DoctorAccount d,Long id,Review review){authorize(d);return tx.execute(s->{LabTask t=lockedTask(id);owner(t,d);fresh(t);version(t,review.version());
        if(!Set.of("SUCCEEDED","CONFIRMED").contains(t.status)||"ANALYSIS".equals(t.kind))throw new BusinessException("请在指标表核对识别数据，报告或对比需先生成成功");
        if("COMPARISON".equals(t.kind)){validateChanges(review.changes(),selectedDifferences(decode(t.inputJson,Start.class),t.orderId));t.confirmedJson=encode(new Comparison(review.changes()));}else t.confirmedJson=t.resultJson;
        t.status="CONFIRMED";t.phase="医生已确认";t.revision++;audit(t,"CONFIRM",d);return taskView(t);});}
    public TaskView editTask(DoctorAccount d,Long id,Version v){authorize(d);return tx.execute(s->{LabTask t=lockedTask(id);owner(t,d);fresh(t);version(t,v.version());
        if(!Set.of("CONFIRMED","APPLIED").contains(t.status))throw new BusinessException("此任务不能撤销确认");t.resultJson=t.confirmedJson;t.confirmedJson=null;t.status="SUCCEEDED";t.phase="待重新核对";t.revision++;audit(t,"EDIT",d);return taskView(t);});}
    public TaskView cancelTask(DoctorAccount d,Long id,Version v){authorize(d);return tx.execute(s->{LabTask t=lockedTask(id);owner(t,d);version(t,v.version());if("FINALIZED".equals(t.status))throw new BusinessException("归档采用结果不可取消");t.status="CANCELLED";t.phase="已取消";t.revision++;audit(t,"CANCEL",d);return taskView(t);});}
    public Applied apply(DoctorAccount d,Long id,Version v){authorize(d);return tx.execute(s->{LabTask t=lockedTask(id);owner(t,d);fresh(t);version(t,v.version());mutable(order(t.orderId,false));facts(order(t.orderId,false));
        if(!Set.of("CONFIRMED","APPLIED").contains(t.status)||t.confirmedJson==null)throw new BusinessException("请先确认报告或对比结果");
        if(!"APPLIED".equals(t.status)){t.status="APPLIED";t.phase="已采用，待最终提交";audit(t,"APPLY",d);}return new Applied(t.id,t.revision,taskText(t),"REPORT".equals(t.kind)?decode(t.confirmedJson,Report.class):null);});}
    private String taskText(LabTask t){
        if("REPORT".equals(t.kind)){Report r=decode(t.confirmedJson,Report.class);return String.join("\n",text(r.summary()),text(r.interpretation()),text(r.recommendations()),text(r.limitations()));}
        return "【前后检验对比】\n"+String.join("\n",decode(t.confirmedJson,Comparison.class).changes().stream().map(c->c.code()+"："+c.summary()+"（"+c.limitation()+"）").toList());
    }
    private String accept(DoctorAccount d,Long orderId,Long id,Integer version,String kind){
        if(id==null)return "";LabTask t=lockedTask(id);owner(t,d);fresh(t);
        if(!Objects.equals(t.orderId,orderId)||!kind.equals(t.kind)||version==null||version!=t.revision||!"APPLIED".equals(t.status)||t.confirmedJson==null)throw new BusinessException("采用结果不属于本次检验、未确认或版本过期");
        t.status="FINALIZED";t.phase="已随最终报告归档";audit(t,"FINALIZE",d);return taskText(t);
    }
    private record Completed(LabResultResponse result,List<LabCriticalValues.Hit> hits){}
    public LabResultResponse complete(DoctorAccount d,Long id,Complete input){
        authorize(d);Completed done=tx.execute(s->{
            if(input==null)throw new BusinessException("提交内容不能为空");
            // Lock the previous/current pair before the current order to match every comparison mutation.
            if(input.acceptedComparisonId()!=null){LabTask t=tasks.findById(input.acceptedComparisonId()).orElseThrow(()->new BusinessException("对比任务不存在"));pair(t.previousOrderId,id,true);}
            LabOrder o=order(id,true);mutable(o);LabWorkspace w=workspace(o);if(w.revision!=input.version()||!w.confirmed)throw new BusinessException("数据未确认或版本过期，请重新核对");
            if(labDevices!=null)labDevices.complete(d,id);
            Data data=decode(w.dataJson,Data.class);LabRules.validate(data,profile(o),true);validateRefs(o,data);
            if(o.getDoctor()==null)throw new BusinessException("历史订单的开单医生资料缺失，请先修复订单关联后提交");
            if(text(data.summary()).isEmpty()||text(data.interpretation()).isEmpty())throw new BusinessException("请填写结果摘要与医生解读");
            String report=accept(d,id,input.acceptedDraftId(),input.draftVersion(),"REPORT"),comparison=accept(d,id,input.acceptedComparisonId(),input.comparisonVersion(),"COMPARISON");
            String flags=String.join("；",data.metrics().stream().filter(m->Set.of("HIGH","LOW").contains(flag(m))).map(m->m.name()+":"+flag(m)).toList());
            // Critical values only from the department's rule table; the "危急值" marker drives criticalFlag in the result views.
            List<LabCriticalValues.Hit> hits=LabCriticalValues.match(critical.rules(),profileName(o),data,o.getPatient().getAge(),o.getPatient().getGender());
            if(!hits.isEmpty())flags=(flags.isEmpty()?"":flags+"；")+"危急值："+String.join("、",hits.stream().map(LabCriticalValues.Hit::text).toList());
            LabResult r=new LabResult(o.getPatient(),o.getDoctor(),o.getDepartment(),o.getRegistration(),o,o.getOrderNo(),o.getLabItem().getName(),data.sampling().sampleType(),data.sampling().collectedAt(),data.summary(),flags,data.interpretation(),String.join("\n",report,comparison).strip(),"LAB_DOCTOR_ENTRY");
            r.acceptWorkflow(encode(data),input.acceptedDraftId(),input.acceptedComparisonId());o.complete();
            LabResult saved=results.saveAndFlush(r);
            critical.record(saved.getId(),o.getId(),o.getPatient().getId(),o.getDoctor().getId(),d.getId(),hits);
            return new Completed(LabResultResponse.of(saved),hits);});
        LabResultResponse result=done.result();
        if(!done.hits().isEmpty())notifyCritical(id,result,done.hits());
        try {
            Long patientId=tx.execute(s->order(id,false).getPatient().getId());
            notifications.create(new NotificationInternalClient.CreateNotificationRequest("PATIENT",patientId,"LAB_RESULT_COMPLETED","检验结果已完成","您的 "+result.labItemName()+" 检验结果已完成，请及时查看。"));
        } catch (RuntimeException ignored) { /* A notification failure must not roll back a committed report. */ }
        return result;
    }
    /** Sent after commit to every account of the ordering doctor; the event stays OPEN until that doctor acknowledges it. */
    private void notifyCritical(Long orderId,LabResultResponse result,List<LabCriticalValues.Hit> hits){
        try {
            Long doctorId=tx.execute(s->order(orderId,false).getDoctor().getId());
            String patient=tx.execute(s->order(orderId,false).getPatient().getName());
            String text="患者 "+patient+" 的 "+result.labItemName()+" 出现危急值："+String.join("、",hits.stream().map(LabCriticalValues.Hit::text).toList())+"。请立即处置，并在「危急值」页确认。";
            boolean sent=false;
            for(Long account:critical.doctorAccounts(doctorId)) {
                notifications.create(new NotificationInternalClient.CreateNotificationRequest("DOCTOR",account,"LAB_CRITICAL_VALUE","检验危急值",text));
                sent=true;
            }
            if(sent)critical.markNotified(result.labId());
        } catch (RuntimeException ignored) { /* The event is stored; an unsent notice stays visible as notified=0 on the critical-value page. */ }
    }
    public Page<PatientRow> patients(DoctorAccount d,String keyword,int page,int size){authorize(d);pagination(page,size);String q=text(keyword);if(q.length()>100)throw new BusinessException("搜索过长");Long number=null;try{number=Long.valueOf(q);}catch(Exception ignored){}final Long patientId=number;
        return tx.execute(s->{var found=patients.search(q,patientId,PageRequest.of(page,size));return new Page<>(found.stream().map(p->new PatientRow(p.getId(),p.getName(),p.getAge(),p.getGender(),p.getPhone(),results.countByPatientId(p.getId()))).toList(),found.getTotalElements(),page,size);});}
    private ArchiveRow row(LabResult r){LabOrder o=r.getLabOrder();Data data=r.getSnapshotJson()==null?null:decode(r.getSnapshotJson(),Data.class);return new ArchiveRow(o==null?null:o.getId(),r.getId(),r.getLabNo(),o==null?null:o.getLabItem().getId(),o==null?null:o.getLabItem().getLabProfileCode(),r.getLabItemName(),r.getCreatedAt(),data,r.getResultSummary(),r.getDoctorInterpretation(),data!=null,o==null?"NONE":comparisonMode(o,data));}
    public Page<ArchiveRow> archive(DoctorAccount d,Long patient,String profile,int days,boolean related,int page,int size){authorize(d);pagination(page,size);checkDays(days);if(!text(profile).isEmpty())LabProfile.require(profile);
        return tx.execute(s->{var found=results.archive(patient,text(profile),since(days),related,PageRequest.of(page,size));return new Page<>(found.stream().map(this::row).toList(),found.getTotalElements(),page,size);});}
    public List<Candidate> related(DoctorAccount d,Long id,int days){authorize(d);checkDays(days);return tx.execute(s->{LabOrder o=order(id,false);Data current=decode(workspace(o).dataJson,Data.class);LocalDateTime anchor=current.sampling().collectedAt();if(anchor==null)anchor=Optional.ofNullable(o.getCompletedAt()).orElse(o.getCreatedAt());final LocalDateTime time=anchor;
        return results.findByPatientIdOrderByCreatedAtDesc(o.getPatient().getId()).stream().filter(r->r.getLabOrder()!=null&&!id.equals(r.getLabOrder().getId())&&Objects.equals(o.getLabItem().getId(),r.getLabOrder().getLabItem().getId()))
            .map(this::row).filter(r->{LocalDateTime t=r.data()==null||r.data().sampling().collectedAt()==null?r.recordDate():r.data().sampling().collectedAt();return !t.isAfter(time)&&(days==0||!t.isBefore(time.minusDays(days)));})
            .map(r->new Candidate(r,List.of("同一患者与检验类型",r.structured()?"已保存结构化指标，仍需核对采样与单位":"历史报告未结构化，仅供查阅",days==0?"全部历史":"所选"+days+"天内；非随访建议"))).limit(100).toList();});}
    public List<TrendPoint> trend(DoctorAccount d,Long patient,String profile,String code,int days){return trend(d,patient,profile,code,"","",days);}
    public List<TrendPoint> trend(DoctorAccount d,Long patient,String profile,String code,String itemName,String requestedMetric,int days){authorize(d);checkDays(days);String pCode=text(profile),standardCode=text(code),requestedItem=text(itemName),metric=text(requestedMetric);LabProfile p=pCode.isEmpty()?null:LabProfile.require(pCode);if(p!=null&&!p.contains(standardCode))throw new BusinessException("请选择已映射的标准指标");if(p==null&&(requestedItem.isEmpty()||metric.isEmpty()||requestedItem.length()>100||metric.length()>500))throw new BusinessException("请选择检验项目和手工指标");
        return tx.execute(s->{List<TrendPoint> points=new ArrayList<>();for(LabResult r:results.findByPatientIdOrderByCreatedAtDesc(patient)){
            if(r.getLabOrder()==null||r.getSnapshotJson()==null)continue;
            if(p!=null&&!pCode.equals(r.getLabOrder().getLabItem().getLabProfileCode()))continue;
            if(p==null&&(profile(r.getLabOrder())!=null||!requestedItem.equals(r.getLabOrder().getLabItem().getName())))continue;
            Data data=decode(r.getSnapshotJson(),Data.class);Sampling sample=data.sampling();if(sample.collectedAt()==null||(days!=0&&sample.collectedAt().isBefore(since(days))))continue;
            for(Metric m:data.metrics())if((p!=null?standardCode.equals(m.code()):text(m.code()).isEmpty()&&metric.equalsIgnoreCase(text(m.name())))&&m.reviewed()){
                boolean conditions=sample.patientVerified()&&!text(sample.dateSource()).isEmpty()&&!text(sample.sampleType()).isEmpty()&&(!"GLUCOSE".equals(pCode)||!Set.of("","UNKNOWN").contains(text(sample.timing())));
                String group=encode(List.of(p==null?requestedItem:pCode,p==null?metric.toLowerCase(Locale.ROOT):standardCode,text(sample.sampleType()),text(m.unit()),text(sample.timing()),text(sample.method())));
                boolean plottable=conditions&&"NUMERIC".equals(m.valueType())&&exact(m.rawValue())!=null&&!text(m.unit()).isEmpty()&&!text(sample.method()).isEmpty();
                points.add(new TrendPoint(r.getLabOrder().getId(),r.getLabNo(),sample.collectedAt(),m,flag(m),group,plottable?"仅比较同组条件，升降不代表病情变化":"条件、方法或精确数值不足，仅展示原始记录",plottable));
            }
        }points.sort(Comparator.comparing(TrendPoint::collectedAt));return points;});}
    private void pagination(int page,int size){if(page<0||size<1||size>100)throw new BusinessException("分页参数无效");}
    private void checkDays(int days){if(!Set.of(0,30,90,180,365).contains(days))throw new BusinessException("时间范围无效");}
    private LocalDateTime since(int days){return days==0?LocalDateTime.of(1900,1,1,0,0):LocalDateTime.now().minusDays(days);}
    private String encode(Object v){try{return json.writeValueAsString(v);}catch(Exception e){throw new IllegalStateException(e);}}
    private <T>T decode(String v,Class<T> type){try{return json.readValue(v,type);}catch(Exception e){throw new IllegalStateException(e);}}
}
