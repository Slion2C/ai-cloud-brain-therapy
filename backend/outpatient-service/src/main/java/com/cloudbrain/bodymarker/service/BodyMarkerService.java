package com.cloudbrain.bodymarker.service;

import com.cloudbrain.bodymarker.domain.*;
import com.cloudbrain.bodymarker.dto.*;
import com.cloudbrain.bodymarker.repository.*;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.outpatient.auth.*;
import com.cloudbrain.registration.domain.Registration;
import com.cloudbrain.registration.repository.RegistrationRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service
public class BodyMarkerService {
    private final BodyMarkerRepository markers;
    private final BodyMarkerAuditRepository audits;
    private final RegistrationRepository registrations;
    private final BodyAnatomyCatalog catalog;
    private final ObjectMapper json;
    public BodyMarkerService(BodyMarkerRepository markers, BodyMarkerAuditRepository audits,
            RegistrationRepository registrations, BodyAnatomyCatalog catalog, ObjectMapper json) {
        this.markers=markers;this.audits=audits;this.registrations=registrations;this.catalog=catalog;this.json=json;
    }
    @Transactional(readOnly=true)
    public List<BodyMarkerResponse> patientList(CurrentPatientContext patient,Long registrationId) {
        patientAccess(patient, registration(registrationId,false));
        return markers.findByRegistrationIdOrderByCreatedAtAsc(registrationId).stream()
            .filter(m -> "CONFIRMED".equals(m.getStatus()) || ("PATIENT".equals(m.getSource())
                && ("PATIENT_PENDING".equals(m.getStatus()) || "RETURNED".equals(m.getStatus()))))
            .map(m -> BodyMarkerResponse.of(m,true)).toList();
    }
    @Transactional(readOnly=true)
    public List<BodyMarkerResponse> doctorList(CurrentDoctorContext doctor,Long registrationId) {
        doctorAccess(doctor,registration(registrationId,false));
        return markers.findByRegistrationIdOrderByCreatedAtAsc(registrationId).stream()
            .filter(m -> !"DELETED".equals(m.getStatus())).map(m -> BodyMarkerResponse.of(m,false)).toList();
    }
    @Transactional
    public BodyMarkerResponse patientCreate(CurrentPatientContext p,Long registrationId,BodyMarkerRequests.Create q) {
        Registration r=registration(registrationId,true);patientAccess(p,r);limit(r);
        if (!"SYMPTOM".equals(q.markerType())) throw new BusinessException(400,"患者只能提交症状位置");
        var part=validate(q.anatomyId(),q.side(),q.surface(),q.layer(),q.description(),q.severity(),q.onset(),q.doctorNote());
        BodyMarker m=new BodyMarker(r,"PATIENT","SYMPTOM","PATIENT_PENDING",part.id(),part.label(),q.side(),q.surface(),q.layer(),
            q.description().trim(),q.severity(),q.onset(),null,String.valueOf(p.patientId()),model(q.modelVersion()));
        markers.save(m);audit(m,"CREATE","PATIENT",p.patientId());return BodyMarkerResponse.of(m,true);
    }
    @Transactional
    public BodyMarkerResponse doctorCreate(CurrentDoctorContext d,Long registrationId,BodyMarkerRequests.Create q) {
        Registration r=registration(registrationId,true);doctorAccess(d,r);limit(r);
        if (!"LESION".equals(q.markerType())) throw new BusinessException(400,"医生草稿必须是病灶");
        var part=validate(q.anatomyId(),q.side(),q.surface(),q.layer(),q.description(),q.severity(),q.onset(),q.doctorNote());
        BodyMarker m=new BodyMarker(r,"DOCTOR","LESION","DOCTOR_DRAFT",part.id(),part.label(),q.side(),q.surface(),q.layer(),
            q.description().trim(),q.severity(),q.onset(),q.doctorNote(),String.valueOf(d.doctorAccountId()),model(q.modelVersion()));
        markers.save(m);audit(m,"CREATE","DOCTOR",d.doctorAccountId());return BodyMarkerResponse.of(m,false);
    }
    @Transactional
    public BodyMarkerResponse update(CurrentDoctorContext d,Long id,BodyMarkerRequests.Update q) {
        BodyMarker m=editable(d,id);ownDraft(d,m);
        var part=validate(q.anatomyId(),q.side(),q.surface(),q.layer(),q.description(),q.severity(),q.onset(),q.doctorNote());
        m.update(part.id(),part.label(),q.side(),q.surface(),q.layer(),q.description().trim(),q.severity(),q.onset(),q.doctorNote());
        audit(m,"EDIT","DOCTOR",d.doctorAccountId());return BodyMarkerResponse.of(m,false);
    }
    @Transactional
    public void delete(CurrentDoctorContext d,Long id) {
        BodyMarker m=editable(d,id);ownDraft(d,m);m.deleteDraft();audit(m,"DELETE","DOCTOR",d.doctorAccountId());
    }
    @Transactional
    public BodyMarkerResponse review(CurrentDoctorContext d,Long id,BodyMarkerRequests.Review q) {
        BodyMarker m=editable(d,id);
        if (!"CONFIRM".equals(q.action()) && !"RETURN".equals(q.action())) throw new BusinessException(400,"审核动作无效");
        if (!"PATIENT_PENDING".equals(m.getStatus()) && !"DOCTOR_DRAFT".equals(m.getStatus()))
            throw new BusinessException(409,"该标记已处理，不能重复审核");
        if ("DOCTOR_DRAFT".equals(m.getStatus())) {
            ownDraft(d,m);
            if (!"CONFIRM".equals(q.action())) throw new BusinessException(400,"医生草稿只能确认发布或删除");
        }
        text(q.reason(),1000,"退回原因",false);
        if ("RETURN".equals(q.action())) text(q.reason(),1000,"退回原因",true);
        m.review(q.action(),d.doctorAccountId(),"RETURN".equals(q.action())?q.reason().trim():null);
        audit(m,q.action(),"DOCTOR",d.doctorAccountId());return BodyMarkerResponse.of(m,false);
    }
    @Transactional(readOnly=true)
    public List<BodyMarkerAudit> history(CurrentDoctorContext d,Long id) {
        BodyMarker m=markers.findById(id).orElseThrow(() -> new BusinessException(404,"人体标记不存在"));
        doctorAccess(d,m.getRegistration());return audits.findByMarkerIdOrderByIdAsc(id);
    }
    private BodyMarker editable(CurrentDoctorContext d,Long id) {
        BodyMarker m=markers.findForUpdate(id).orElseThrow(() -> new BusinessException(404,"人体标记不存在"));
        doctorAccess(d,m.getRegistration());return m;
    }
    private void ownDraft(CurrentDoctorContext d,BodyMarker m) {
        if (!"DOCTOR".equals(m.getSource()) || !"DOCTOR_DRAFT".equals(m.getStatus()))
            throw new BusinessException(409,"只有医生草稿可以修改或删除，已发布版本保留不变");
        if (!Objects.equals(m.getCreatedBy(),d.doctorAccountId())) throw new BusinessException(403,"只能操作自己的草稿");
    }
    private Registration registration(Long id,boolean lock) {
        if (id==null || id<=0) throw new BusinessException(400,"就诊记录不能为空");
        return (lock?registrations.findForBodyMarkerUpdate(id):registrations.findById(id))
            .orElseThrow(() -> new BusinessException(404,"就诊记录不存在"));
    }
    private void patientAccess(CurrentPatientContext p,Registration r) {
        if (r.getPatient()==null || !Objects.equals(r.getPatient().getId(),p.patientId())) throw new BusinessException(403,"无权访问该就诊记录");
    }
    private void doctorAccess(CurrentDoctorContext d,Registration r) {
        if (d.linkedDoctorId()==null || r.getDoctor()==null || !Objects.equals(r.getDoctor().getId(),d.linkedDoctorId()))
            throw new BusinessException(403,"无权访问该就诊记录");
    }
    private void limit(Registration r) {
        if (markers.countByRegistrationId(r.getId())>=100) throw new BusinessException(400,"本次就诊标记已达100条上限");
    }
    private BodyAnatomyCatalog.Part validate(String id,String side,String surface,String layer,String description,String severity,String onset,String note) {
        text(description,2000,"描述",true);text(severity,32,"严重程度",false);text(onset,120,"持续时间",false);text(note,2000,"内部关联说明",false);
        if (severity!=null && !severity.isBlank() && !Set.of("MILD","MODERATE","SEVERE").contains(severity))
            throw new BusinessException(400,"严重程度无效");
        return catalog.validate(id,side,surface,layer);
    }
    private void text(String s,int max,String field,boolean required) {
        if ((required && (s==null || s.isBlank())) || (s!=null && s.length()>max)) throw new BusinessException(400,field+"为空或超过长度限制");
    }
    private String model(String value) { text(value,64,"模型版本",true);return value.trim(); }
    private void audit(BodyMarker m,String action,String role,Long actor) {
        try { audits.save(new BodyMarkerAudit(m.getId(),action,role,actor,json.writeValueAsString(BodyMarkerResponse.of(m,false)))); }
        catch (JsonProcessingException e) { throw new IllegalStateException("人体标记审计失败",e); }
    }
}
