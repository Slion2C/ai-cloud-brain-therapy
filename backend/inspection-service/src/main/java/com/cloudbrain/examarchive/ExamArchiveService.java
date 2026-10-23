package com.cloudbrain.examarchive;

import com.cloudbrain.attachment.dto.AttachmentResponse;
import com.cloudbrain.attachment.repository.ExamAttachmentRepository;
import com.cloudbrain.attachment.service.AttachmentStorageService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.examai.ExamProfile;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.examorder.domain.ExamOrder;
import com.cloudbrain.examorder.repository.ExamOrderRepository;
import com.cloudbrain.examresult.domain.ExamResult;
import com.cloudbrain.examresult.repository.ExamResultRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.*;
import static com.cloudbrain.examarchive.ArchiveContracts.*;

@Service
@Transactional(readOnly=true)
public class ExamArchiveService {
    private final ExamOrderRepository orders;
    private final ExamArchiveMetadataRepository metadata;
    private final ExamComparisonTaskRepository tasks;
    private final ExamResultRepository results;
    private final ExamAttachmentRepository attachments;
    private final AttachmentStorageService storage;
    private final ArchivePatientRepository patients;
    private final ObjectMapper json;
    public ExamArchiveService(ExamOrderRepository orders,ExamArchiveMetadataRepository metadata,ExamComparisonTaskRepository tasks,
            ExamResultRepository results,ExamAttachmentRepository attachments,AttachmentStorageService storage,ArchivePatientRepository patients,ObjectMapper json){
        this.orders=orders;this.metadata=metadata;this.tasks=tasks;this.results=results;this.attachments=attachments;this.storage=storage;this.patients=patients;this.json=json;
    }
    public Page<PatientRow> patients(DoctorAccount doctor,String keyword,int page,int size){
        authorize(doctor);pagination(page,size);String q=Objects.toString(keyword,"").strip();
        if(q.length()>100)throw new BusinessException("搜索内容过长");
        Long id=null;try{id=Long.valueOf(q);}catch(NumberFormatException ignored){}
        var found=patients.search(q,id,PageRequest.of(page,size));
        return new Page<>(found.getContent().stream().map(p->new PatientRow(p.getId(),p.getName(),p.getAge(),p.getGender(),p.getPhone(),
                orders.countByPatientIdAndStatus(p.getId(),"COMPLETED"),orders.findFirstByPatientIdAndStatusOrderByCompletedAtDesc(p.getId(),"COMPLETED").map(ExamOrder::getCompletedAt).orElse(null))).toList(),found.getTotalElements(),page,size);
    }
    public Page<ExamRow> timeline(DoctorAccount doctor,Long patientId,String profile,int days,int page,int size,boolean relatedOnly){
        authorize(doctor);pagination(page,size);checkDays(days);
        if(profile!=null && !profile.isBlank())profile(profile);
        var found=orders.archive(patientId,Objects.toString(profile,""),days==0?LocalDateTime.of(1900,1,1,0,0):LocalDateTime.now().minusDays(days),relatedOnly,PageRequest.of(page,size));
        return new Page<>(found.getContent().stream().map(this::row).toList(),found.getTotalElements(),page,size);
    }
    public Detail detail(DoctorAccount doctor,Long orderId){
        authorize(doctor);ExamOrder order=readOrder(orderId);
        var files=attachments.findByOrderIdAndStatusOrderByCreatedAtDesc(orderId,"READY").stream()
                .filter(a->a.getPatientId().equals(order.getPatient().getId()))
                .map(a->AttachmentResponse.of(a,storage.presignedDownloadUrl(a.getBucketName(),a.getObjectKey()))).toList();
        return new Detail(row(order),files);
    }
    public List<Candidate> related(DoctorAccount doctor,Long orderId,int days){
        authorize(doctor);checkDays(days);ExamOrder current=readOrder(orderId);
        // Some legacy catalog items (for example MRI) do not yet have one of
        // the four archive profiles. They remain valid manual reporting orders;
        // there simply cannot be a structured history comparison for them.
        String code=archiveProfileOrEmpty(current.getExamItem().getExamProfileCode());
        if(code==null)return List.of();
        LocalDateTime anchor=Optional.ofNullable(meta(current.getId()).acquiredAt()).orElse(Optional.ofNullable(current.getCompletedAt()).orElse(current.getCreatedAt()));
        // Candidates are bounded, newest records first; full history remains paginated in the archive.
        return orders.archive(current.getPatient().getId(),code,days==0?LocalDateTime.of(1900,1,1,0,0):anchor.minusDays(days),false,PageRequest.of(0,100)).stream()
            .filter(o->!o.getId().equals(current.getId()))
            .filter(o->{LocalDateTime d=Optional.ofNullable(meta(o.getId()).acquiredAt()).orElse(o.getCompletedAt());return d!=null && !d.isAfter(anchor) && (days==0 || !d.isBefore(anchor.minusDays(days)));})
            .map(o->{Metadata a=meta(o.getId()),b=meta(current.getId());List<String> reasons=new ArrayList<>(List.of("同一患者 ID","相同检查类型："+code));
                if(same(a.region(),b.region()))reasons.add("共同部位："+a.region());
                if(same(a.view(),b.view()))reasons.add("相同窗位 / 导联范围："+a.view());
                if(same(o.getPurpose(),current.getPurpose()))reasons.add("相同检查目的");
                reasons.add(days==0?"全部历史范围":"所选 "+days+" 天内；时间窗非随访建议");
                return new Candidate(row(o),reasons,compatibility(code,a,b));})
            .sorted(Comparator.comparingInt((Candidate c)->rank(c.compatibility().status()))).toList();
    }
    public Compatibility compareConditions(DoctorAccount doctor,Long previous,Long current){authorize(doctor);var pair=pair(previous,current,false);return compatibility(profile(pair.get(0).getExamItem().getExamProfileCode()),meta(previous),meta(current));}
    @Transactional
    public Metadata saveMetadata(DoctorAccount doctor,Long id,Metadata input){
        authorize(doctor);orders.lock(id).orElseThrow(()->new BusinessException("检查不存在"));readOrder(id);
        validateMetadata(input);
        ExamArchiveMetadata entry=metadata.findById(id).orElseGet(()->new ExamArchiveMetadata(id));
        if(entry.revision!=input.revision())throw new BusinessException("检查条件已被更新，请刷新后核对");
        entry.revision++;entry.confirmedBy=doctor.getId();entry.updatedAt=LocalDateTime.now();
        Metadata value=new Metadata(input.acquiredAt(),input.dateSource(),input.region(),input.side(),input.view(),input.contrast(),input.plane(),input.speed(),input.gain(),input.doppler(),input.coverage(),input.confirmedFindings(),input.confirmed(),entry.revision);
        entry.dataJson=encode(value);metadata.save(entry);
        tasks.involving(id).forEach(t->{if(!Set.of("FAILED","CANCELLED","FINALIZED").contains(t.status)){t.status="STALE";t.phase="检查条件或确认所见已变更";t.revision++;}});
        return value;
    }
    Metadata meta(Long orderId){return metadata.findById(orderId).map(e->decode(e.dataJson,Metadata.class)).orElse(new Metadata(null,"","","UNKNOWN","","UNKNOWN","","","","UNKNOWN","","",false,0));}
    ExamRow row(ExamOrder order){
        ExamResult r=results.findByExamNo(order.getOrderNo()).orElse(null);
        var media=attachments.findByOrderIdAndStatusOrderByCreatedAtDesc(order.getId(),"READY");
        String thumbnail=media.stream().filter(a->a.getMimeType().startsWith("image/")&&a.getPatientId().equals(order.getPatient().getId())).findFirst()
            .map(a->storage.presignedDownloadUrl(a.getBucketName(),a.getObjectKey())).orElse("");
        return new ExamRow(order.getId(),order.getPatient().getId(),order.getPatient().getName(),order.getOrderNo(),order.getExamItem().getExamProfileCode(),order.getExamItem().getName(),order.getStatus(),
            Optional.ofNullable(order.getCompletedAt()).orElse(order.getCreatedAt()),meta(order.getId()),r==null?"":r.getSummary(),r==null?"":r.getDoctorInterpretation(),
            r==null || (r.getAcceptedAiDraftId()==null&&r.getAcceptedComparisonId()==null)?"":r.getAiInterpretation(),media.size(),r==null?null:r.getAcceptedComparisonId(),thumbnail);
    }
    ExamOrder readOrder(Long id){ExamOrder o=orders.findWithDetailById(id).orElseThrow(()->new BusinessException(404,"检查不存在"));
        if(!Set.of("PROCESSING","COMPLETED").contains(o.getStatus()))throw new BusinessException("只能查阅进行中或已完成的检查");return o;}
    List<ExamOrder> pair(Long previous,Long current,boolean lock){
        if(previous==null || current==null || previous.equals(current))throw new BusinessException("请选择两次不同检查");
        if(lock)for(Long id:new TreeSet<>(List.of(previous,current)))orders.lock(id).orElseThrow(()->new BusinessException("检查不存在"));
        ExamOrder a=readOrder(previous),b=readOrder(current);
        if(!"COMPLETED".equals(a.getStatus()))throw new BusinessException("前次必须是已归档检查");
        if(!a.getPatient().getId().equals(b.getPatient().getId()) || !profile(a.getExamItem().getExamProfileCode()).equals(profile(b.getExamItem().getExamProfileCode())))
            throw new BusinessException("必须选择同一患者、同一检查类型的两次检查");
        return List.of(a,b);
    }
    static void validateMetadata(Metadata m){
        if(m==null || m.acquiredAt()==null || m.acquiredAt().isAfter(LocalDateTime.now().plusMinutes(5)) || blank(m.dateSource()) || blank(m.region()) || blank(m.coverage())
            || (m.confirmed() && blank(m.confirmedFindings())))throw new BusinessException("请核对真实采集时间、时间来源、部位、资料覆盖范围与所见");
        for(String field:List.of(Objects.toString(m.dateSource(),""),Objects.toString(m.region(),""),Objects.toString(m.view(),""),Objects.toString(m.plane(),""),Objects.toString(m.speed(),""),Objects.toString(m.gain(),"")))
            if(field.length()>200)throw new BusinessException("条件字段最多200字");
        if(Objects.toString(m.coverage(),"").length()>2000 || Objects.toString(m.confirmedFindings(),"").length()>8000)throw new BusinessException("范围或确认所见过长");
        if(!Set.of("LEFT","RIGHT","BOTH","NA","UNKNOWN").contains(Objects.toString(m.side(),"")) || !Set.of("YES","NO","UNKNOWN").contains(Objects.toString(m.contrast(),""))
            || !Set.of("YES","NO","UNKNOWN").contains(Objects.toString(m.doppler(),"")))throw new BusinessException("侧别、增强或多普勒条件无效");
    }
    public static Compatibility compatibility(String profile,Metadata a,Metadata b){
        List<String> missing=new ArrayList<>(),limits=new ArrayList<>();
        if(a.acquiredAt()==null || b.acquiredAt()==null || blank(a.dateSource()) || blank(b.dateSource()))missing.add("真实采集时间及来源");
        else if(!a.acquiredAt().isBefore(b.acquiredAt()))return new Compatibility("INCOMPATIBLE",List.of("本次实际采集时间必须晚于前次；不可用报告完成时间代替"),List.of());
        if(blank(a.region())||blank(b.region()))missing.add("共同部位 / 器官");
        else if(!same(a.region(),b.region()))return new Compatibility("INCOMPATIBLE",List.of("部位或器官不同，缺少共同覆盖"),List.of());
        if(blank(a.side())||blank(b.side())||"UNKNOWN".equals(a.side())||"UNKNOWN".equals(b.side()))missing.add("侧别（不适用选NA）");
        else if(!a.side().equals(b.side()))return new Compatibility("INCOMPATIBLE",List.of("侧别不一致，请选择共同范围"),List.of());
        if(!a.confirmed()||!b.confirmed())missing.add("两次资料所见需医生核对确认");
        if(blank(a.coverage())||blank(b.coverage()))missing.add("资料覆盖范围");
        if(Set.of("HEAD_CT","CHEST_CT","ECG_12LEAD").contains(profile)){
            if(blank(a.view())||blank(b.view()))missing.add("窗位 / 导联范围");
            else if(!same(a.view(),b.view()))return new Compatibility("INCOMPATIBLE",List.of("窗位或导联范围不同，需选择可对应资料"),List.of());
        }
        if("CHEST_CT".equals(profile)){
            if("UNKNOWN".equals(a.contrast())||"UNKNOWN".equals(b.contrast()))missing.add("平扫 / 增强条件");
            else if(!Objects.equals(a.contrast(),b.contrast()))limits.add("增强条件不同，不能直接比较强化或密度变化");
        }
        if("ECG_12LEAD".equals(profile)){
            if(blank(a.speed())||blank(b.speed())||blank(a.gain())||blank(b.gain()))missing.add("走纸速度与增益");
            else if(!same(a.speed(),b.speed())||!same(a.gain(),b.gain()))limits.add("校准不同，不直接比较振幅和间期；仅对照已确认设备参数");
        }
        if("ABDOMINAL_US".equals(profile)){
            if(blank(a.plane())||blank(b.plane()))missing.add("对应切面与测量目标");
            else if(!same(a.plane(),b.plane()))return new Compatibility("INCOMPATIBLE",List.of("超声切面或目标不一致"),List.of());
            if(!"YES".equals(a.doppler())||!"YES".equals(b.doppler()))limits.add("缺少两次共同多普勒资料，不比较血流变化");
        }
        limits.add("仅比较医生选定并核对的图像；缺图不等于病变消失；不进行自动配准或像素测量");
        return new Compatibility(missing.isEmpty()?"PARTIAL":"NEEDS_REVIEW",limits,missing);
    }
    static boolean blank(String v){return v==null||v.isBlank();}
    static boolean same(String a,String b){return !blank(a)&&!blank(b)&&a.strip().equalsIgnoreCase(b.strip());}
    static int rank(String v){return switch(v){case "COMPARABLE"->0;case "PARTIAL"->1;case "NEEDS_REVIEW"->2;default->3;};}
    static void authorize(DoctorAccount d){if(d==null||!Boolean.TRUE.equals(d.getEnabled())||!"exam".equals(d.getRoleId()))throw new BusinessException(403,"需要检查医生权限");}
    static String profile(String code){try{return ExamProfile.valueOf(code).name();}catch(Exception e){throw new BusinessException("该项目未配置四项检查类型");}}
    static String archiveProfileOrEmpty(String code){
        if(code==null||code.isBlank())return null;
        try{return profile(code);}catch(BusinessException ignored){return null;}
    }
    static void checkDays(int days){if(!Set.of(0,30,90,180,365).contains(days))throw new BusinessException("时间范围必须为30/90/180/365天或全部");}
    static void pagination(int page,int size){if(page<0||size<1||size>100)throw new BusinessException("分页参数无效");}
    String encode(Object o){try{return json.writeValueAsString(o);}catch(Exception e){throw new IllegalStateException(e);}}
    <T>T decode(String s,Class<T> type){try{return json.readValue(s,type);}catch(Exception e){throw new IllegalStateException(e);}}
}
