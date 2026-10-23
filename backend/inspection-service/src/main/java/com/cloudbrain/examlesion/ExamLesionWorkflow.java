package com.cloudbrain.examlesion;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.examai.ExamAiContracts.*;
import com.cloudbrain.common.examai.LesionContracts.*;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.examai.ExamWorkflowService;
import com.cloudbrain.examorder.domain.ExamOrder;
import com.cloudbrain.examorder.repository.ExamOrderRepository;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import java.util.*;
import java.util.concurrent.*;
import java.time.LocalDateTime;

/** Order lock is shared with ordinary report adoption and final completion. */
@Service
public class ExamLesionWorkflow {
    public record Select(int version,String seriesId,boolean patientConfirmed,boolean pixelsReviewed){}
    public record Review(int version,JsonNode lesions){}
    private final LesionSessionRepository sessions;
    private final ExamOrderRepository orders;
    private final LesionGatewayClient gateway;
    private final ObjectProvider<ExamWorkflowService> workflow;
    private final ObjectMapper json;
    private final TransactionTemplate tx;
    private final ThreadPoolExecutor queue=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(8),
        r->{Thread t=new Thread(r,"exam-lesion");t.setDaemon(true);return t;},new ThreadPoolExecutor.AbortPolicy());
    public ExamLesionWorkflow(LesionSessionRepository sessions,ExamOrderRepository orders,LesionGatewayClient gateway,
        ObjectProvider<ExamWorkflowService> workflow,ObjectMapper json,PlatformTransactionManager tm){
        this.sessions=sessions;this.orders=orders;this.gateway=gateway;this.workflow=workflow;this.json=json;this.tx=new TransactionTemplate(tm);
    }
    @PreDestroy void stop(){queue.shutdownNow();}
    @EventListener(ApplicationReadyEvent.class) public void recover(){
        tx.executeWithoutResult(t->sessions.findByStatusIn(List.of("QUEUED","RUNNING")).forEach(s->{s.state("FAILED","任务因服务重启中断");s.errorMessage="请重新发起，已保存核对数据保留";}));
    }
    public Object status(DoctorAccount doctor,Long orderId){
        authorize(doctor);
        return withRuntime(tx.execute(t->{order(orderId,false);var s=sessions.findById(orderId);if(s.isPresent())return view(s.get());
            Map<String,Object> empty=new LinkedHashMap<>();empty.put("enabled",gateway.enabled());empty.put("status","EMPTY");return empty;}));
    }
    public Object upload(DoctorAccount doctor,Long orderId,MultipartFile[] files){
        authorize(doctor);gateway.available();
        Integer expected=tx.execute(t->{order(orderId,true);return sessions.findById(orderId).map(s->s.revision).orElse(-1);});
        JsonNode imported=gateway.upload(files);
        Object result=tx.execute(t->{order(orderId,true);LesionSession s=sessions.findById(orderId).orElseGet(LesionSession::new);
            if((s.orderId==null?-1:s.revision)!=expected)throw new BusinessException("处理期间资料已变更，请刷新");
            invalidate(doctor,orderId,s);s.orderId=orderId;s.doctorId=doctor.getId();s.importJson=encode(imported);
            s.seriesId=null;s.pixelsReviewed=false;s.patientConfirmed=false;s.lesionsJson="[]";s.state("IMPORTED","请选择序列并核对患者与像素身份信息");
            audit(s,doctor,"IMPORT");sessions.saveAndFlush(s);return view(s);});
        return withRuntime(result);
    }
    public Object select(DoctorAccount doctor,Long orderId,Select input){
        authorize(doctor);
        Object result=tx.execute(t->{order(orderId,true);LesionSession s=current(orderId,input.version());
            series(s,input.seriesId());if(!input.patientConfirmed())throw new BusinessException("请核对DICOM患者与当前订单患者的对应关系");
            invalidate(doctor,orderId,s);s.seriesId=input.seriesId();s.patientConfirmed=true;s.pixelsReviewed=input.pixelsReviewed();s.lesionsJson="[]";
            s.state("READY",s.pixelsReviewed?"序列已选择，可检测或手工添加ROI":"请核对全部切片的像素身份信息");
            audit(s,doctor,"SELECT");return view(s);});
        return withRuntime(result);
    }
    public Object preview(DoctorAccount doctor,Long orderId,String series,int index,double width,double center){
        authorize(doctor);
        String route=tx.execute(t->{order(orderId,false);var s=sessions.findById(orderId).orElseThrow(()->new BusinessException("请先导入资料"));
            series(s,series);return "/dicom/"+tree(s.importJson).path("batchId").asText()+"/"+series+"/slices/"+index+"?width="+width+"&center="+center;});
        return gateway.get(route);
    }
    public Object detect(DoctorAccount doctor,Long orderId,int version){return launch(doctor,orderId,version,false);}
    public Object retrieve(DoctorAccount doctor,Long orderId,int version){return launch(doctor,orderId,version,true);}
    private Object launch(DoctorAccount doctor,Long orderId,int version,boolean retrieval){
        authorize(doctor);gateway.available();
        int revision=tx.execute(t->{order(orderId,true);var s=current(orderId,version);
            if(s.seriesId==null || !s.patientConfirmed || !s.pixelsReviewed)throw new BusinessException("请先选择序列并完成患者及像素身份核对");
            if(retrieval && !Set.of("CONFIRMED","RETRIEVED").contains(s.status))throw new BusinessException("请先确认当前病灶数据");
            if(Set.of("QUEUED","RUNNING").contains(s.status))throw new BusinessException("任务正在进行，请等待或取消");
            invalidate(doctor,orderId,s);s.state("QUEUED",retrieval?"等待编码与病例检索":"等待肺结节检测");audit(s,doctor,retrieval?"RETRIEVE":"DETECT");return s.revision;});
        try{queue.execute(()->run(doctor,orderId,revision,retrieval));}
        catch(RejectedExecutionException e){fail(orderId,revision,"任务队列已满，请稍后重试");}
        return status(doctor,orderId);
    }
    private void run(DoctorAccount doctor,Long orderId,int revision,boolean retrieval){
        try{
            Map<String,Object> input=tx.execute(t->{order(orderId,true);var s=current(orderId,revision);if(!"QUEUED".equals(s.status))return null;
                s.state("RUNNING",retrieval?"多尺度编码、病例检索与重排序":"三维肺结节检测");
                Map<String,Object> body=new LinkedHashMap<>();body.put("batchId",tree(s.importJson).path("batchId").asText());body.put("seriesId",s.seriesId);body.put("pixelsReviewed",s.pixelsReviewed);
                if(retrieval){body.put("lesions",tree(s.lesionsJson));body.put("excludedSubjects",List.of(tree(s.importJson).path("patientIdentifier").asText()));}return body;});
            if(input==null)return;
            JsonNode output=gateway.post(retrieval?"/retrieve":"/detect",input);
            tx.executeWithoutResult(t->{order(orderId,true);var s=current(orderId,revision);if(!"RUNNING".equals(s.status))return;
                if(retrieval){
                    s.retrievalJson=encode(output);s.state("RETRIEVED","病例检索完成，可生成报告");
                    String scope="胸部CT肺结节；仅所选DICOM序列；三维检测框不等同于临床长径";
                    List<Finding> findings=confirmedFindings(s);
                    s.analysisTaskId=workflow.getObject().registerLesionAnalysis(doctor,orderId,findings,scope,
                        List.of("仅检测肺结节，不代表全胸完整判读", "相似病例不是当前患者诊断", "病例检索状态："+output.path("status").asText()),
                        "DICOM-"+orderId+"-"+s.revision);
                }else{
                    s.lesionsJson=encode(output.path("lesions"));s.state("DETECTED",output.path("outputLimitReached").asBoolean()?"达到检测输出上限，请补充人工检查":"检测完成，请核对候选ROI");
                }
                audit(s,doctor,retrieval?"RETRIEVED":"DETECTED");
                ArrayNode history=(ArrayNode)tree(s.auditJson);
                ObjectNode event=(ObjectNode)history.get(history.size()-1);
                if(output.has("timings"))event.set("timings",output.get("timings"));
                if(output.has("modelVersion"))event.set("modelVersion",output.get("modelVersion"));
                if(output.has("warnings"))event.set("warnings",output.get("warnings"));
                s.auditJson=encode(history);
            });
        }catch(Exception e){fail(orderId,revision,e instanceof BusinessException?e.getMessage():"影像处理失败，已保存资料保留；可手工处理");}
    }
    public Object confirm(DoctorAccount doctor,Long orderId,Review input){
        authorize(doctor);
        Object result=tx.execute(t->{order(orderId,true);var s=current(orderId,input.version());
            if(s.seriesId==null || !s.patientConfirmed)throw new BusinessException("请先选择并核对序列");
            if(Set.of("QUEUED","RUNNING").contains(s.status))throw new BusinessException("请等待或取消当前任务");
            JsonNode shape=series(s,s.seriesId).path("shape");
            JsonNode checked=validateLesions(input.lesions(),tree(s.lesionsJson),shape,json);
            invalidate(doctor,orderId,s);s.lesionsJson=encode(checked);s.state("CONFIRMED","病灶数据已确认，可检索相似病例");audit(s,doctor,"CONFIRM");return view(s);});
        return withRuntime(result);
    }
    public Object cancel(DoctorAccount doctor,Long orderId,int version){
        authorize(doctor);Object result=tx.execute(t->{order(orderId,true);var s=current(orderId,version);invalidate(doctor,orderId,s);
            s.state("CANCELLED","任务已取消，已有数据保留；远端在途计算结果将被丢弃");audit(s,doctor,"CANCEL");return view(s);});
        return withRuntime(result);
    }
    public Object cases(DoctorAccount doctor,Long orderId,String lesionId){
        authorize(doctor);return tx.execute(t->{order(orderId,false);var s=sessions.findById(orderId).orElseThrow();
            if(s.retrievalJson==null) return Map.of("cases",List.of());
            for(JsonNode match:tree(s.retrievalJson).path("matches"))if(lesionId.equals(match.path("lesionId").asText()))return match;
            return Map.of("cases",List.of());});
    }
    public void validateAnalysis(Long orderId,Long analysisId){
        var s=sessions.findByAnalysisTaskId(analysisId).orElseThrow(()->new BusinessException("病灶资料已变更，报告已失效"));
        if(!s.orderId.equals(orderId) || !"RETRIEVED".equals(s.status))throw new BusinessException("病灶所见或序列已变更");
        List<String> ids=new ArrayList<>();
        for(JsonNode match:tree(s.retrievalJson).path("matches"))for(JsonNode c:match.path("cases"))ids.add(c.path("evidenceId").asText());
        if(!ids.isEmpty() && !gateway.post("/evidence/validate",Map.of("ids",ids)).path("valid").asBoolean())throw new BusinessException("引用病例已停用，需重新检索并生成草稿");
    }
    public ReportInput reportInput(Long orderId,Long analysisId,ReportRequest facts){
        validateAnalysis(orderId,analysisId);
        var s=sessions.findByAnalysisTaskId(analysisId).orElseThrow();JsonNode result=tree(s.retrievalJson);
        List<Comparison> comparisons=new ArrayList<>();
        for(JsonNode match:result.path("matches")){
            String id=match.path("lesionId").asText();JsonNode images=null,lesion=null;
            for(JsonNode row:result.path("images"))if(id.equals(row.path("lesionId").asText()))images=row.path("representatives");
            for(JsonNode row:tree(s.lesionsJson))if(id.equals(row.path("lesionId").asText()))lesion=row;
            if(images==null || images.isEmpty() || lesion==null)throw new BusinessException("病灶来源图像缺失");
            JsonNode image=images.get(images.size()/2);List<CaseEvidence> evidence=new ArrayList<>();
            for(JsonNode c:match.path("cases"))evidence.add(new CaseEvidence(c.path("evidenceId").asText(),c.path("caseId").asText(),c.path("historicalLesionId").asText(),
                c.path("evidenceType").asText(),c.path("source").asText(),c.path("version").asText(),c.path("excerpt").asText(),c.path("roiImage").asText()));
            Set<String> allowedIds=new HashSet<>();evidence.forEach(c->allowedIds.add(c.evidenceId()));
            List<LocationEvidence> prior=new ArrayList<>();
            for(JsonNode location:match.path("positionPrior").path("locations")){
                List<String> caseIds=new ArrayList<>(), evidenceIds=new ArrayList<>();
                location.path("caseIds").forEach(v->caseIds.add(v.asText()));
                location.path("evidenceIds").forEach(v->evidenceIds.add(v.asText()));
                if(evidenceIds.size()!=location.path("count").asInt() || !allowedIds.containsAll(evidenceIds))
                    throw new BusinessException("检索位置先验与病例证据不一致");
                prior.add(new LocationEvidence(location.path("anatomy").asText(),location.path("count").asInt(),caseIds,evidenceIds));
            }
            String reviewContext = "";
            String retrievalStatus = match.path("retrievalStatus").asText("");
            if ("REVIEW_REQUIRED".equals(retrievalStatus)) {
                reviewContext = "；检索状态：REVIEW_REQUIRED，需医生复核；拒答原因："
                    + match.path("abstainReason").asText("未提供")
                    + "；不得将相似病例作为确定性诊断";
            }
            comparisons.add(new Comparison(id,lesion.path("anatomy").asText()+"；"+lesion.path("description").asText()+"；"+lesion.path("measurement").asText()+reviewContext,image.path("full").asText(),image.path("context").asText(),evidence,prior));
        }
        return new ReportInput(facts,result.path("snapshot").asText(),comparisons);
    }
    static JsonNode validateLesions(JsonNode rows,JsonNode originals,JsonNode shape,ObjectMapper json){
        if(rows==null || !rows.isArray() || rows.size()>300 || shape.size()!=3)throw new BusinessException("病灶列表无效，最多300条");
        Set<String> ids=new HashSet<>();Map<String,JsonNode> old=new HashMap<>();originals.forEach(n->old.put(n.path("lesionId").asText(),n));
        ArrayNode checked=json.createArrayNode();
        for(JsonNode row:rows){
            String id=row.path("lesionId").asText(),description=row.path("description").asText(),anatomy=row.path("anatomy").asText();
            if(!id.matches("[A-Za-z0-9_-]{1,64}") || !ids.add(id) || description.isBlank() || description.length()>2000 || anatomy.isBlank() || anatomy.length()>100
                || row.path("measurement").asText().length()>500 || row.path("box").size()!=6)throw new BusinessException("病灶ID、描述或ROI字段无效");
            JsonNode box=row.path("box");
            for(int i=0;i<3;i++)if(!box.get(i).isNumber() || !box.get(i+3).isNumber() || !Double.isFinite(box.get(i).asDouble()) || !Double.isFinite(box.get(i+3).asDouble())
                || box.get(i).asDouble()<0 || box.get(i).asDouble()>=box.get(i+3).asDouble() || box.get(i+3).asDouble()>shape.get(i).asDouble())throw new BusinessException("ROI超出体数据范围");
            JsonNode original=old.get(id);boolean same=original!=null && original.path("box").equals(box) && "DETECTOR".equals(original.path("origin").asText());
            ObjectNode accepted=json.createObjectNode();accepted.put("lesionId",id);accepted.set("box",box);accepted.put("description",description);accepted.put("anatomy",anatomy);
            accepted.put("measurement",row.path("measurement").asText());accepted.put("origin",same?"DETECTOR":"DOCTOR");accepted.put("confidence",same?original.path("confidence").asDouble():1);
            if(row.hasNonNull("sizeMm")){
                if(!row.path("sizeMm").isNumber() || !Double.isFinite(row.path("sizeMm").asDouble()) || row.path("sizeMm").asDouble()<=0 || row.path("sizeMm").asDouble()>500)
                    throw new BusinessException("病灶长径必须是有效的毫米测量值");
                accepted.put("sizeMm",row.path("sizeMm").asDouble());
            }
            if(row.has("morphology") && row.path("morphology").isObject()) accepted.set("morphology",row.path("morphology"));
            accepted.putNull("mask");accepted.put("lowConfidence",same && original.path("confidence").asDouble()<.5);checked.add(accepted);
        }return checked;
    }
    private List<Finding> confirmedFindings(LesionSession s){
        List<Finding> values=new ArrayList<>();for(JsonNode l:tree(s.lesionsJson))values.add(new Finding(l.path("anatomy").asText(),"ABNORMAL",
            l.path("lesionId").asText()+"："+l.path("description").asText(),l.path("measurement").asText(),"DOCTOR",List.of(),"对应已核对的DICOM三维ROI"));
        if(values.isEmpty())values.add(new Finding("肺结节候选","NOT_EVALUABLE","本次未保留肺结节候选；不代表全胸正常或排除肺结节","","DOCTOR",List.of(),"需人工完整阅片"));
        return values;
    }
    private void invalidate(DoctorAccount d,Long id,LesionSession s){workflow.getObject().invalidate(d,id);s.revision++;s.retrievalJson=null;s.analysisTaskId=null;}
    private void fail(Long id,int revision,String error){tx.executeWithoutResult(t->{orders.lock(id);sessions.findById(id).filter(s->s.revision==revision && Set.of("RUNNING","QUEUED").contains(s.status)).ifPresent(s->{s.state("FAILED","处理失败");s.errorMessage=error.substring(0,Math.min(error.length(),1000));});});}
    private LesionSession current(Long id,int revision){var s=sessions.findById(id).orElseThrow(()->new BusinessException("请先导入DICOM"));if(s.revision!=revision)throw new BusinessException("资料版本已变更，请刷新后重试");return s;}
    private ExamOrder order(Long id,boolean edit){var o=orders.lock(id).orElseThrow(()->new BusinessException("检查订单不存在"));
        if(!"CHEST_CT".equals(o.getExamItem().getExamProfileCode()))throw new BusinessException("病灶工作区仅支持胸部CT");
        if(edit && !"PROCESSING".equals(o.getStatus()))throw new BusinessException("仅进行中的检查可以修改，归档报告只读");return o;}
    private JsonNode series(LesionSession s,String id){for(JsonNode n:tree(s.importJson).path("series"))if(n.path("id").asText().equals(id))return n;throw new BusinessException("序列不属于当前订单");}
    private void authorize(DoctorAccount d){if(d==null || !Boolean.TRUE.equals(d.getEnabled()) || !"exam".equals(d.getRoleId()))throw new BusinessException(403,"需要检查医生权限");}
    private void audit(LesionSession s,DoctorAccount d,String action){ArrayNode history=(ArrayNode)tree(s.auditJson);var a=history.addObject();a.put("action",action);a.put("doctorId",d.getId());a.put("version",s.revision);a.put("time",LocalDateTime.now().toString());a.put("seriesId",s.seriesId);a.set("lesions",tree(s.lesionsJson));a.set("import",tree(s.importJson));if(s.retrievalJson!=null)a.put("indexVersion",tree(s.retrievalJson).path("snapshot").asText());s.auditJson=encode(history);}
    private Object view(LesionSession s){Map<String,Object> v=new LinkedHashMap<>();v.put("enabled",gateway.enabled());v.put("status",s.status);v.put("phase",s.phase);v.put("version",s.revision);
        v.put("import",tree(s.importJson));v.put("seriesId",s.seriesId);v.put("pixelsReviewed",s.pixelsReviewed);v.put("patientConfirmed",s.patientConfirmed);v.put("lesions",tree(s.lesionsJson));
        v.put("analysisTaskId",s.analysisTaskId);v.put("error",s.errorMessage);v.put("updatedAt",s.updatedAt);v.put("retrievalStatus",s.retrievalJson==null?null:tree(s.retrievalJson).path("status").asText());return v;}
    @SuppressWarnings("unchecked") private Object withRuntime(Object value){
        if(!(value instanceof Map<?,?> map))return value;
        Map<String,Object> result=new LinkedHashMap<>();
        map.forEach((key,item)->result.put(String.valueOf(key),item));
        Map<String,Object> runtime=gateway.runtimeSummary();
        if(runtime!=null)result.putAll(runtime);
        return result;
    }
    private JsonNode tree(String s){try{return json.readTree(s);}catch(Exception e){throw new BusinessException("病灶资料读取失败");}}
    private String encode(Object o){try{return json.writeValueAsString(o);}catch(Exception e){throw new BusinessException("病灶资料保存失败");}}
}
