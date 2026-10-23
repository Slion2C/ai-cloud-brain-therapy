package com.cloudbrain.copilot.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.AiInternalClient;
import com.cloudbrain.common.internal.client.InspectionInternalClient;
import com.cloudbrain.common.internal.client.PrescriptionInternalClient;
import com.cloudbrain.common.internal.client.RegistrationInternalClient;
import com.cloudbrain.copilot.domain.*;
import com.cloudbrain.copilot.dto.CopilotDtos;
import com.cloudbrain.copilot.repository.*;
import com.cloudbrain.medicalrecord.repository.MedicalRecordRepository;
import com.cloudbrain.outpatient.auth.CurrentDoctorContext;
import com.cloudbrain.patient.domain.Patient;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Service
public class CopilotService {
    private static final List<String> REQUIRED = List.of("chiefComplaint", "presentHistory", "diagnosis", "treatmentAdvice");
    private final CopilotSessionRepository sessions; private final CopilotTranscriptRepository segments;
    private final CopilotDraftRepository drafts; private final CopilotAlertRepository alerts; private final CopilotAuditLogRepository auditLogs;
    private final MedicalRecordRepository records; private final RegistrationInternalClient registrations;
    private final InspectionInternalClient inspections; private final PrescriptionInternalClient prescriptions;
    private final AiInternalClient ai; private final ObjectMapper json; private final EntityManager entityManager;
    private final com.cloudbrain.registration.service.TriageForPrompt triage;
    public CopilotService(CopilotSessionRepository sessions, CopilotTranscriptRepository segments, CopilotDraftRepository drafts,
                          CopilotAlertRepository alerts, CopilotAuditLogRepository auditLogs, MedicalRecordRepository records, RegistrationInternalClient registrations,
                          InspectionInternalClient inspections, PrescriptionInternalClient prescriptions, AiInternalClient ai,
                          ObjectMapper json, EntityManager entityManager, com.cloudbrain.registration.service.TriageForPrompt triage) {
        this.triage=triage;
        this.sessions=sessions; this.segments=segments; this.drafts=drafts; this.alerts=alerts; this.auditLogs=auditLogs; this.records=records;
        this.registrations=registrations; this.inspections=inspections; this.prescriptions=prescriptions; this.ai=ai; this.json=json; this.entityManager=entityManager;
    }
    @Transactional
    public CopilotDtos.SessionResponse resume(CurrentDoctorContext doctor, CopilotDtos.SessionRequest request) {
        requireDoctor(doctor); if (request==null || request.registrationId()==null || request.patientId()==null) throw new BusinessException(400,"registrationId 和 patientId 不能为空");
        RegistrationInternalClient.DoctorRegistrationAccess access = registrations.doctorAccess(request.registrationId(), doctor.doctorAccountId());
        if (access==null || !access.allowed()) throw new BusinessException(403, access==null?"无权访问该就诊记录":access.reason());
        if (!Objects.equals(access.patientId(), request.patientId())) throw new BusinessException(400,"患者与挂号记录不匹配");
        CopilotSession session=sessions.findByRegistrationId(request.registrationId()).orElseGet(() -> sessions.save(new CopilotSession("copilot-"+UUID.randomUUID(),request.registrationId(),request.patientId(),doctor.linkedDoctorId())));
        if (!Objects.equals(session.getDoctorId(),doctor.linkedDoctorId())) throw new BusinessException(403,"无权访问该接诊会话");
        if (!Objects.equals(session.getPatientId(), request.patientId())) throw new BusinessException(400,"接诊会话与患者不匹配");
        ensureAlerts(session, doctor); return response(session);
    }
    @Transactional(readOnly = true)
    public CopilotDtos.SessionResponse resumeExisting(CurrentDoctorContext doctor, String sessionId) {
        CopilotSession session = owned(doctor, sessionId);
        return response(session);
    }
    @Transactional
    public CopilotDtos.SegmentResponse append(CurrentDoctorContext doctor,String sessionId,CopilotDtos.SegmentRequest request){
        CopilotSession s=owned(doctor,sessionId); expected(s,request==null?null:request.expectedVersion()); CopilotDtos.Segment p=request==null?null:request.segment();
        if(p==null || p.text()==null || p.text().isBlank()) throw new BusinessException(400,"转写内容不能为空");
        String id="seg-"+UUID.randomUUID(); int seq=(int)segments.countBySessionId(s.getId())+1;
        CopilotTranscriptSegment saved=segments.save(new CopilotTranscriptSegment(s.getId(),id,seq,norm(p.speaker(),"UNKNOWN"),p.text().trim(),norm(p.source(),"TYPED"),p.confidence(),p.startMs(),p.endMs(),p.edited())); s.touch(); sessions.save(s); audit(s,doctor.doctorAccountId(),"TRANSCRIPT_ADDED",id); return segment(saved);
    }
    @Transactional
    public CopilotDtos.SegmentResponse editSegment(CurrentDoctorContext doctor,String sessionId,String segmentId,CopilotDtos.SegmentRequest request){
        CopilotSession s=owned(doctor,sessionId); expected(s,request==null?null:request.expectedVersion()); CopilotDtos.Segment p=request==null?null:request.segment();
        if(p==null || p.text()==null || p.text().isBlank()) throw new BusinessException(400,"转写内容不能为空");
        CopilotTranscriptSegment segment=segments.findByPublicId(segmentId).orElseThrow(()->new BusinessException(404,"转写片段不存在"));
        if(!Objects.equals(segment.getSessionId(),s.getId())) throw new BusinessException(403,"转写片段不属于当前就诊");
        segment.edit(p.text().trim(),norm(p.speaker(),"UNKNOWN")); segments.save(segment); s.touch(); sessions.save(s); audit(s,doctor.doctorAccountId(),"TRANSCRIPT_EDITED",segmentId); return segment(segment);
    }
    @Transactional
    public CopilotDtos.DraftResponse generate(CurrentDoctorContext doctor,String sessionId,CopilotDtos.DraftRequest request){
        CopilotSession s=owned(doctor,sessionId); expected(s,request==null?null:request.expectedVersion()); Patient p=entityManager.find(Patient.class,s.getPatientId());
        String transcript=segments.findBySessionIdOrderBySequenceNoAsc(s.getId()).stream().map(x->x.getSpeaker()+"："+x.getText()).reduce((a,b)->a+"\n"+b).orElse("");
        String chief=first(request==null?null:request.sections(),"chiefComplaint",""); String present=first(request==null?null:request.sections(),"presentHistory","");
        String diagnosis=first(request==null?null:request.sections(),"diagnosis",""); String treatment=first(request==null?null:request.sections(),"treatmentAdvice","");
        AiInternalClient.MedicalRecordDraft aiDraft;
        try { aiDraft=ai.generateMedicalRecord(new AiInternalClient.MedicalRecordGenerateRequest(null,s.getRegistrationId(),s.getPatientId(),p.getName(),p.getAge(),p.getGender(),chief,present,p.getPastHistory(),"",diagnosis,treatment,triage.summary(entityManager.find(com.cloudbrain.registration.domain.Registration.class,s.getRegistrationId())),historySummary(s.getPatientId()),resultSummary(s.getPatientId()),transcript)); }
        catch(RuntimeException ex){ return saveDraft(s,"FAILED",Map.of(),List.of(),List.of(),false,false,ex.getMessage()); }
        if(aiDraft==null || aiDraft.mockUsed() || !aiDraft.modelUsed()) return saveDraft(s,"FAILED",Map.of(),List.of(),List.of(),false,aiDraft!=null&&aiDraft.mockUsed(),"真实 AI 不可用，请手工完成");
        Map<String,String> sections=new LinkedHashMap<>(); sections.put("chiefComplaint",aiDraft.chiefComplaint()); sections.put("presentHistory",aiDraft.presentIllness()); sections.put("pastHistory",aiDraft.pastHistory()); sections.put("physicalExam",aiDraft.physicalExam()); sections.put("diagnosis",aiDraft.diagnosis()); sections.put("treatmentAdvice",aiDraft.treatmentAdvice());
        CopilotDtos.DraftResponse generated = saveDraft(s,"GENERATED",sections,missing(sections),List.of("本次问诊转写","患者档案","历史病历","检查/检验结果"),true,false,null); audit(s,doctor.doctorAccountId(),"DRAFT_GENERATED",generated.id()); return generated;
    }
    @Transactional
    public CopilotDtos.DraftResponse confirm(CurrentDoctorContext doctor,String sessionId,CopilotDtos.DraftRequest request){
        CopilotSession s=owned(doctor,sessionId); expected(s,request==null?null:request.expectedVersion()); CopilotDraft d=drafts.findTopBySessionIdOrderByVersionDesc(s.getId()).orElseThrow(()->new BusinessException(400,"病历草稿不存在"));
        Map<String,String> sections=request!=null&&request.sections()!=null&&!request.sections().isEmpty()?request.sections():readMap(d.getSectionsJson()); List<String> missing=missing(sections); if(!missing.isEmpty()) throw new BusinessException(400,"请补充病历必填项："+String.join("、",missing));
        d.edit(write(sections),write(missing)); d.confirm(); drafts.save(d); s.touch(); sessions.save(s); audit(s,doctor.doctorAccountId(),"DRAFT_CONFIRMED",d.getPublicId()); return draft(d);
    }
    @Transactional
    public CopilotDtos.SessionResponse acknowledge(CurrentDoctorContext doctor,String sessionId,String alertId,CopilotDtos.AlertRequest request){
        CopilotSession s=owned(doctor,sessionId); expected(s,request==null?null:request.expectedVersion()); CopilotAlert a=alerts.findByPublicId(alertId).orElseThrow(()->new BusinessException(404,"风险提醒不存在")); if(!Objects.equals(a.getSessionId(),s.getId())) throw new BusinessException(403,"风险提醒不属于当前就诊"); if(!Boolean.TRUE.equals(request.acknowledged())) throw new BusinessException(400,"高风险提醒只能确认已处理"); a.acknowledge(doctor.doctorAccountId()); alerts.save(a); s.touch(); sessions.save(s); audit(s,doctor.doctorAccountId(),"ALERT_ACKNOWLEDGED",alertId); return response(s);
    }
    @Transactional(readOnly=true)
    public CopilotDtos.CompleteStatus completionStatus(Long registrationId,String sessionId,Long doctorId,String confirmedDraftId,List<String> highRiskAlertIds){
        CopilotSession s=sessionId==null? sessions.findByRegistrationId(registrationId).orElse(null):sessions.findBySessionId(sessionId).orElse(null); if(s==null) throw new BusinessException(400,"接诊会话不存在，请返回工作台恢复当前就诊");
        if(!Objects.equals(s.getRegistrationId(),registrationId)||!Objects.equals(s.getDoctorId(),doctorId)) throw new BusinessException(403,"接诊会话与当前医生不匹配");
        if (confirmedDraftId != null && !confirmedDraftId.isBlank()) {
            CopilotDraft confirmed = drafts.findByPublicId(confirmedDraftId).orElseThrow(() -> new BusinessException(400, "确认病历草稿不存在"));
            if (!Objects.equals(confirmed.getSessionId(), s.getId()) || !"CONFIRMED".equals(confirmed.getStatus())) {
                throw new BusinessException(400, "病历草稿尚未确认或不属于当前就诊");
            }
        }
        List<String> blocking=alerts.findBySessionIdOrderByIdAsc(s.getId()).stream().filter(a->"CRITICAL".equals(a.getSeverity())&&!Boolean.TRUE.equals(a.getAcknowledged())).map(CopilotAlert::getPublicId).toList();
        if (!blocking.isEmpty() && (highRiskAlertIds == null || !highRiskAlertIds.containsAll(blocking))) {
            return new CopilotDtos.CompleteStatus(registrationId,s.getSessionId(),false,blocking,"请提交全部已确认的高风险提醒");
        }
        return new CopilotDtos.CompleteStatus(registrationId,s.getSessionId(),blocking.isEmpty(),blocking,blocking.isEmpty()?null:"请先确认全部高风险提醒");
    }
    @Transactional
    public void completeSession(Long registrationId,String sessionId,Long doctorId){
        CopilotSession s=sessionId==null?sessions.findByRegistrationId(registrationId).orElse(null):sessions.findBySessionId(sessionId).orElse(null);
        if(s==null||!Objects.equals(s.getRegistrationId(),registrationId)||!Objects.equals(s.getDoctorId(),doctorId)) throw new BusinessException(403,"接诊会话与当前医生不匹配");
        s.complete(); sessions.save(s); audit(s,doctorId,"VISIT_COMPLETED",s.getSessionId());
    }
    private CopilotDtos.DraftResponse saveDraft(CopilotSession s,String status,Map<String,String> sections,List<String> missing,List<String> refs,boolean model,boolean mock,String error){ CopilotDraft d=drafts.save(new CopilotDraft("draft-"+UUID.randomUUID(),s.getId(),s.getVersion(),status,write(sections),write(missing),write(refs),model,mock,error)); s.touch(); sessions.save(s); return draft(d); }
    private void ensureAlerts(CopilotSession s,CurrentDoctorContext doctor){ if(!alerts.findBySessionIdOrderByIdAsc(s.getId()).isEmpty()) return; Patient p=entityManager.find(Patient.class,s.getPatientId()); if(p!=null&&p.getAllergyHistory()!=null&&!p.getAllergyHistory().isBlank()) alerts.save(new CopilotAlert("alert-"+UUID.randomUUID(),s.getId(),"CRITICAL","过敏史","患者登记过敏史："+p.getAllergyHistory()+"，开具药物前需再次核对。",write(List.of("患者档案")))); try{ for(InspectionInternalClient.ClinicalResultSummary r:inspections.recentClinicalResults(s.getPatientId(),10)){if(r.abnormal()) alerts.save(new CopilotAlert("alert-"+UUID.randomUUID(),s.getId(),"WARNING","结果异常",r.itemName()+"存在异常："+r.summary(),write(List.of(r.resultType()+"结果"))));} }catch(RuntimeException ignored){} }
    private CopilotSession owned(CurrentDoctorContext d,String id){requireDoctor(d); CopilotSession s=sessions.findBySessionId(id).orElseThrow(()->new BusinessException(404,"接诊会话不存在")); if(!Objects.equals(s.getDoctorId(),d.linkedDoctorId())) throw new BusinessException(403,"无权访问该接诊会话"); return s;}
    private void expected(CopilotSession s,Long v){if(v==null||!Objects.equals(v,s.getVersion())) throw new BusinessException(409,"接诊数据已更新，请刷新后重试");}
    private void requireDoctor(CurrentDoctorContext d){if(d==null||!"doctor".equals(d.roleId())||d.linkedDoctorId()==null) throw new BusinessException(403,"仅门诊医生可使用接诊副驾");}
    private CopilotDtos.SessionResponse response(CopilotSession s){return new CopilotDtos.SessionResponse(s.getSessionId(),s.getRegistrationId(),s.getPatientId(),s.getVersion(),s.getStatus(),segments.findBySessionIdOrderBySequenceNoAsc(s.getId()).stream().map(this::segment).toList(),drafts.findTopBySessionIdOrderByVersionDesc(s.getId()).map(this::draft).orElse(null),alerts.findBySessionIdOrderByIdAsc(s.getId()).stream().map(this::alert).toList(),List.of(),context(s),s.getUpdatedAt().toString());}
    private CopilotDtos.ContextResponse context(CopilotSession s){Patient p=entityManager.find(Patient.class,s.getPatientId()); List<CopilotDtos.ContextItem> history=records.findTop2ByPatientIdOrderByVisitTimeDesc(s.getPatientId()).stream().map(r->new CopilotDtos.ContextItem("record-"+r.getId(),r.getVisitTime()==null?"":r.getVisitTime().toLocalDate().toString(),"RECORD","门诊病历",r.getDiagnosis(),"病历 "+r.getId())).toList(); List<CopilotDtos.ResultItem> results=new ArrayList<>(); try{for(InspectionInternalClient.ClinicalResultSummary r:inspections.recentClinicalResults(s.getPatientId(),10)) results.add(new CopilotDtos.ResultItem("result-"+r.resultId(),r.resultType(),r.itemName(),r.summary(),r.abnormalFlags()==null||r.abnormalFlags().isBlank()?"NORMAL":"ABNORMAL",r.abnormalFlags(),r.resultType()+"结果 "+r.resultId()));}catch(RuntimeException ignored){} return new CopilotDtos.ContextResponse(p==null?"":safe(p.getAllergyHistory(),"未登记"),p==null?"":safe(p.getPastHistory(),"未登记"),p==null?"":safe(p.getCurrentMedication(),"未登记"),history,results);}
    @Transactional(readOnly=true)
    public CopilotDtos.ContextResponse context(CurrentDoctorContext doctor,Long registrationId){
        requireDoctor(doctor); if(registrationId==null) throw new BusinessException(400,"registrationId 不能为空");
        RegistrationInternalClient.DoctorRegistrationAccess access=registrations.doctorAccess(registrationId,doctor.doctorAccountId());
        if(access==null||!access.allowed()) throw new BusinessException(403,access==null?"无权访问该就诊记录":access.reason());
        CopilotSession session=sessions.findByRegistrationId(registrationId).orElse(null);
        if(session!=null&&!Objects.equals(session.getDoctorId(),doctor.linkedDoctorId())) throw new BusinessException(403,"无权访问该接诊会话");
        if(session!=null) return context(session);
        Patient p=entityManager.find(Patient.class,access.patientId());
        List<CopilotDtos.ContextItem> history=records.findTop2ByPatientIdOrderByVisitTimeDesc(access.patientId()).stream().map(r->new CopilotDtos.ContextItem("record-"+r.getId(),r.getVisitTime()==null?"":r.getVisitTime().toLocalDate().toString(),"RECORD","门诊病历",r.getDiagnosis(),"病历 "+r.getId())).toList();
        return new CopilotDtos.ContextResponse(p==null?"":safe(p.getAllergyHistory(),"未登记"),p==null?"":safe(p.getPastHistory(),"未登记"),p==null?"":safe(p.getCurrentMedication(),"未登记"),history,List.of());
    }
    private CopilotDtos.SegmentResponse segment(CopilotTranscriptSegment s){return new CopilotDtos.SegmentResponse(s.getPublicId(),s.getSpeaker(),s.getText(),s.getSource(),s.getConfidence(),s.getStartMs(),s.getEndMs(),Boolean.TRUE.equals(s.getEdited()));}
    private CopilotDtos.DraftResponse draft(CopilotDraft d){return new CopilotDtos.DraftResponse(d.getPublicId(),d.getVersion(),d.getStatus(),readMap(d.getSectionsJson()),readList(d.getMissingFieldsJson()),readList(d.getSourceRefsJson()),d.getGeneratedAt().toString(),Boolean.TRUE.equals(d.getModelUsed()),Boolean.TRUE.equals(d.getMockUsed()),d.getErrorMessage());}
    private CopilotDtos.AlertResponse alert(CopilotAlert a){return new CopilotDtos.AlertResponse(a.getPublicId(),a.getSeverity(),a.getKind(),a.getMessage(),readList(a.getSourceRefsJson()),Boolean.TRUE.equals(a.getAcknowledged()));}
    private List<String> missing(Map<String,String> m){return REQUIRED.stream().filter(k->m.get(k)==null||m.get(k).isBlank()).toList();}
    private String historySummary(Long id){return records.findTop2ByPatientIdOrderByVisitTimeDesc(id).stream().map(r->safe(r.getDiagnosis(),"")).reduce((a,b)->a+"；"+b).orElse("");}
    private String resultSummary(Long id){try{return inspections.recentClinicalResults(id,5).stream().map(r->r.itemName()+":"+safe(r.summary(),"")).reduce((a,b)->a+"；"+b).orElse("");}catch(RuntimeException e){return "";}}
    private String first(Map<String,String> m,String k,String d){return m==null?d:safe(m.get(k),d);} private String norm(String v,String d){return v==null||v.isBlank()?d:v.trim();} private String safe(String v,String d){return v==null||v.isBlank()?d:v;}
    private String write(Object o){try{return json.writeValueAsString(o);}catch(Exception e){return "[]";}} private Map<String,String> readMap(String s){try{return json.readValue(s,new TypeReference<>(){});}catch(Exception e){return new LinkedHashMap<>();}} private List<String> readList(String s){try{return json.readValue(s,new TypeReference<>(){});}catch(Exception e){return List.of();}}
    private void audit(CopilotSession s,Long doctorId,String action,String payload){ auditLogs.save(new CopilotAuditLog(s.getId(),s.getRegistrationId(),doctorId,action,payload)); }
}
