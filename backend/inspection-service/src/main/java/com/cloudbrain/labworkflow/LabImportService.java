package com.cloudbrain.labworkflow;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.lab.*;
import com.cloudbrain.common.lab.LabContracts.*;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.laborder.domain.LabOrder;
import com.cloudbrain.laborder.repository.LabOrderRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.*;
import static com.cloudbrain.labworkflow.LabImportContracts.*;
import static com.cloudbrain.common.lab.LabRules.text;

@Service
public class LabImportService {
    private final LabImportRepository imports;
    private final LabOrderRepository orders;
    private final LabImportParser parser;
    private final LabWorkflowService workflow;
    private final ObjectMapper json;
    public LabImportService(LabImportRepository imports,LabOrderRepository orders,LabImportParser parser,LabWorkflowService workflow,ObjectMapper json){this.imports=imports;this.orders=orders;this.parser=parser;this.workflow=workflow;this.json=json;}
    private LabOrder order(DoctorAccount d,Long id,boolean write){LabWorkflowService.authorize(d);if(write)orders.lock(id).orElseThrow(()->new BusinessException("订单不存在"));LabOrder o=orders.findWithDetailById(id).orElseThrow(()->new BusinessException("订单不存在"));if(write&&!"PROCESSING".equals(o.getStatus()))throw new BusinessException("只能向进行中的订单导入，已归档报告不可覆盖");return o;}
    private LabImportBatch batch(Long orderId,Long id){LabImportBatch b=imports.findById(id).orElseThrow(()->new BusinessException(404,"导入记录不存在"));if(!b.orderId.equals(orderId))throw new BusinessException(403,"导入记录不属于当前订单");return b;}
    private Parsed parsed(LabImportBatch b){try{return json.readValue(b.parsedJson,Parsed.class);}catch(Exception e){throw new IllegalStateException(e);}}
    private String encode(Object v){try{return json.writeValueAsString(v);}catch(Exception e){throw new IllegalStateException(e);}}
    private View view(LabImportBatch b){try{return new View(b.id,b.orderId,b.originalName,b.status,parsed(b),b.fileHash,Arrays.asList(json.readValue(b.auditJson,Object[].class)));}catch(Exception e){throw new IllegalStateException(e);}}
    static String hash(byte[] bytes){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}catch(Exception e){throw new IllegalStateException(e);}}
    private String hash(Object value){return hash(encode(value).getBytes(StandardCharsets.UTF_8));}
    @Transactional(readOnly=true) public View get(DoctorAccount d,Long orderId,Long id){order(d,orderId,false);return view(batch(orderId,id));}
    @Transactional(readOnly=true) public List<View> list(DoctorAccount d,Long orderId){order(d,orderId,false);return imports.findTop30ByOrderIdOrderByIdDesc(orderId).stream().map(this::view).toList();}
    @Transactional public View preview(DoctorAccount d,Long orderId,String filename,byte[] bytes){
        LabOrder o=order(d,orderId,true);if(filename==null||filename.isBlank()||filename.length()>255)throw new BusinessException("文件名称无效");
        Parsed p=parser.parse(filename,bytes,o.getPatient().getId(),o.getOrderNo(),LabProfile.require(o.getLabItem().getLabProfileCode()));
        LabImportBatch b=new LabImportBatch();b.orderId=orderId;b.patientId=o.getPatient().getId();b.doctorId=d.getId();b.originalName=filename;b.originalFile=bytes;b.fileHash=hash(bytes);b.contentHash=hash(p.rows().stream().map(Row::values).toList());b.parsedJson=encode(p);
        if(!LabImportParser.blocked(p)){b.sourceKey=hash(List.of(p.metadata().get("sourceSystem"),p.metadata().get("reportId")));b.sourceVersion=Long.valueOf(p.metadata().get("reportVersion"));}
        else b.status="INVALID";
        b.auditJson=encode(List.of(Map.of("action","PREVIEW","doctorId",d.getId(),"at",LocalDateTime.now().toString())));
        imports.saveAndFlush(b);return view(b);
    }
    @Transactional public Applied confirm(DoctorAccount d,Long orderId,Long id,Confirm input){
        LabOrder o=order(d,orderId,true);LabImportBatch b=batch(orderId,id);Parsed p=parsed(b);
        if(input==null||LabImportParser.blocked(p)||b.sourceKey==null)throw new BusinessException("导入校验未通过，请修正原文件后重新预览");
        String accepted=hash(List.of(b.sourceKey,b.sourceVersion));
        var existing=imports.findByAcceptedKey(accepted);
        if(existing.isPresent()){
            LabImportBatch old=existing.get();if(!old.orderId.equals(orderId)||!old.patientId.equals(o.getPatient().getId()))throw new BusinessException("来源报告已关联其他患者或订单");
            if(!old.contentHash.equals(b.contentHash))throw new BusinessException("同一来源报告版本内容不同，请核对来源版本");
            return new Applied(old.id,true,workflow.detail(d,orderId).workspace());
        }
        var latest=imports.findFirstBySourceKeyAndStatusOrderBySourceVersionDesc(b.sourceKey,"IMPORTED");
        if(latest.isPresent()){LabImportBatch prev=latest.get();if(!prev.orderId.equals(orderId))throw new BusinessException("该来源报告已关联其他订单");if(prev.sourceVersion>=b.sourceVersion)throw new BusinessException("不能导入早于已接收记录的来源版本");}
        var w=workflow.detail(d,orderId).workspace();if(input.version()!=w.version())throw new BusinessException("草稿版本已变化，请重新预览替换内容");
        if(!w.data().metrics().isEmpty()&&!input.replaceConfirmed())throw new BusinessException("本次已有指标，请明确确认替换");
        LabProfile profile=LabProfile.require(o.getLabItem().getLabProfileCode());
        if(input.mappings()==null||input.mappings().size()!=p.rows().size())throw new BusinessException("请为每行明确选择标准指标或自定义");
        Map<Integer,String> mapping=new HashMap<>();for(Mapping m:input.mappings()){if(m==null||m.code()==null||mapping.putIfAbsent(m.row(),m.code())!=null)throw new BusinessException("指标映射无效或重复");}
        List<Metric> metrics=new ArrayList<>();
        for(Row row:p.rows()){
            String code=mapping.get(row.row());if(code==null||(!code.isEmpty()&&!profile.contains(code)))throw new BusinessException("标准指标不属于当前检验类型");
            var v=row.values();metrics.add(new Metric("lis-"+b.id+"-"+row.row(),code,v.get("name"),v.get("valueType"),v.get("rawValue"),v.get("unit"),v.get("referenceText"),"","",v.get("reportedFlag"),"LIS_IMPORT",List.of("lis:"+b.id+":"+row.row()),false,text(v.get("rawValue")).isEmpty()?"来源报告未提供结果":""));
        }
        var meta=p.metadata();Sampling sample=new Sampling(LabImportParser.parseTime(meta.get("collectedAt")),"LIS导出报告采样时间",meta.get("sampleType"),meta.get("timing"),meta.get("method"),false);
        Data data=new Data(sample,metrics,w.data().verificationNote(),w.data().summary(),w.data().interpretation());LabRules.validate(data,profile,false);
        b.status="IMPORTED";b.acceptedKey=accepted;b.confirmedBy=d.getId();b.confirmedAt=LocalDateTime.now();
        try{List<Object> audit=new ArrayList<>(Arrays.asList(json.readValue(b.auditJson,Object[].class)));audit.add(Map.of("action","IMPORT","doctorId",d.getId(),"at",b.confirmedAt.toString(),"mappings",input.mappings(),"replacedData",w.data(),"data",data));b.auditJson=encode(audit);}catch(Exception e){throw new IllegalStateException(e);}
        imports.saveAndFlush(b);
        var saved=workflow.save(d,orderId,new LabWorkflowContracts.Save(input.version(),data));return new Applied(b.id,false,saved);
    }
}
