package com.cloudbrain.bodymarker;

import com.cloudbrain.bodymarker.domain.*;
import com.cloudbrain.bodymarker.dto.*;
import com.cloudbrain.bodymarker.repository.*;
import com.cloudbrain.bodymarker.service.*;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.outpatient.auth.*;
import com.cloudbrain.registration.domain.Registration;
import com.cloudbrain.registration.repository.RegistrationRepository;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.doctor.domain.Doctor;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class BodyMarkerServiceTest {
    BodyMarkerRepository markers=mock(BodyMarkerRepository.class);
    BodyMarkerAuditRepository audits=mock(BodyMarkerAuditRepository.class);
    RegistrationRepository registrations=mock(RegistrationRepository.class);
    ObjectMapper json=new ObjectMapper().findAndRegisterModules();
    BodyMarkerService service=new BodyMarkerService(markers,audits,registrations,new BodyAnatomyCatalog(),json);
    CurrentPatientContext patient=new CurrentPatientContext(10L,"p","p",30,"MALE",null,null,null,null);
    CurrentDoctorContext doctor=new CurrentDoctorContext(70L,"d","d","doctor","doctor",null,null,20L);
    Registration registration=mock(Registration.class);
    List<BodyMarker> saved=new ArrayList<>();
    List<BodyMarkerAudit> history=new ArrayList<>();
    @BeforeEach void setup(){
        Patient p=mock(Patient.class);Doctor d=mock(Doctor.class);
        when(p.getId()).thenReturn(10L);when(d.getId()).thenReturn(20L);
        when(registration.getId()).thenReturn(1L);when(registration.getPatient()).thenReturn(p);when(registration.getDoctor()).thenReturn(d);
        when(registrations.findById(1L)).thenReturn(Optional.of(registration));
        when(registrations.findForBodyMarkerUpdate(1L)).thenReturn(Optional.of(registration));
        when(markers.findByRegistrationIdOrderByCreatedAtAsc(1L)).thenAnswer(i->saved);
        when(markers.save(any())).thenAnswer(i->{BodyMarker m=i.getArgument(0);ReflectionTestUtils.setField(m,"id",(long)saved.size()+1);saved.add(m);return m;});
        when(markers.findForUpdate(anyLong())).thenAnswer(i->saved.stream().filter(m->m.getId().equals(i.getArgument(0))).findFirst());
        when(markers.findById(anyLong())).thenAnswer(i->saved.stream().filter(m->m.getId().equals(i.getArgument(0))).findFirst());
        when(audits.save(any())).thenAnswer(i->{BodyMarkerAudit a=i.getArgument(0);history.add(a);return a;});
        when(audits.findByMarkerIdOrderByIdAsc(anyLong())).thenAnswer(i->history.stream().filter(a->a.getMarkerId().equals(i.getArgument(0))).toList());
    }
    BodyMarkerRequests.Create input(String type){return new BodyMarkerRequests.Create(type,"chest","untrusted label","LEFT","FRONT","SUPERFICIAL","疼痛","MILD","2天","private note","standard-v1");}
    BodyMarkerRequests.Update update(){return new BodyMarkerRequests.Update("chest","untrusted","RIGHT","BACK","DEEP","更正","MODERATE","3天","private edit");}
    void code(Runnable action,int expected){assertThatThrownBy(action::run).isInstanceOfSatisfying(BusinessException.class,e->assertThat(e.getCode()).isEqualTo(expected));}
    @Test void patientCannotReadOrWriteAnotherEncounter(){
        var other=new CurrentPatientContext(99L,"x","x",30,"MALE",null,null,null,null);
        code(()->service.patientList(other,1L),403);code(()->service.patientCreate(other,1L,input("SYMPTOM")),403);assertThat(saved).isEmpty();
    }
    @Test void nonResponsibleDoctorCannotReadCreateUpdateReviewDeleteOrReadHistory(){
        var other=new CurrentDoctorContext(99L,"x","x","doctor","doctor",null,null,99L);
        var m=service.doctorCreate(doctor,1L,input("LESION"));
        code(()->service.doctorList(other,1L),403);code(()->service.doctorCreate(other,1L,input("LESION")),403);
        code(()->service.update(other,m.id(),update()),403);code(()->service.review(other,m.id(),new BodyMarkerRequests.Review("CONFIRM",null)),403);
        code(()->service.delete(other,m.id()),403);code(()->service.history(other,m.id()),403);
    }
    @Test void doctorDraftHiddenThenPublishedWithoutInternalFields() throws Exception {
        var m=service.doctorCreate(doctor,1L,input("LESION"));assertThat(service.patientList(patient,1L)).isEmpty();
        service.review(doctor,m.id(),new BodyMarkerRequests.Review("CONFIRM",null));
        var visible=service.patientList(patient,1L);assertThat(visible).hasSize(1);assertThat(visible.get(0).status()).isEqualTo("CONFIRMED");
        assertThat(visible.get(0).anatomyLabel()).isEqualTo("胸部");assertThat(json.writeValueAsString(visible)).doesNotContain("doctorNote","private note","reviewedBy","createdBy");
        assertThat(service.doctorList(doctor,1L).get(0).doctorNote()).isEqualTo("private note");
    }
    @Test void patientCannotCreateLesions(){code(()->service.patientCreate(patient,1L,input("LESION")),400);}
    @Test void patientSubmissionPendingAndDoctorCanConfirmWithoutConvertingToLesion(){
        var m=service.patientCreate(patient,1L,input("SYMPTOM"));assertThat(m.status()).isEqualTo("PATIENT_PENDING");assertThat(m.doctorNote()).isNull();
        var confirmed=service.review(doctor,m.id(),new BodyMarkerRequests.Review("CONFIRM",null));assertThat(confirmed.markerType()).isEqualTo("SYMPTOM");
        assertThat(confirmed.source()).isEqualTo("PATIENT");assertThat(service.patientList(patient,1L)).hasSize(1);
    }
    @Test void returnRequiresReasonAndOnlyPendingMayBeReviewed(){
        var m=service.patientCreate(patient,1L,input("SYMPTOM"));code(()->service.review(doctor,m.id(),new BodyMarkerRequests.Review("RETURN"," ")),400);
        service.review(doctor,m.id(),new BodyMarkerRequests.Review("RETURN","请补充持续时间"));
        assertThat(service.patientList(patient,1L).get(0).returnReason()).isEqualTo("请补充持续时间");
        code(()->service.review(doctor,m.id(),new BodyMarkerRequests.Review("CONFIRM",null)),409);
        var resubmitted=service.patientCreate(patient,1L,input("SYMPTOM"));assertThat(resubmitted.id()).isNotEqualTo(m.id());assertThat(service.patientList(patient,1L)).hasSize(2);
    }
    @Test void repeatConfirmAndEditingPublishedMarkerAreRejected(){
        var m=service.doctorCreate(doctor,1L,input("LESION"));service.review(doctor,m.id(),new BodyMarkerRequests.Review("CONFIRM",null));
        code(()->service.review(doctor,m.id(),new BodyMarkerRequests.Review("CONFIRM",null)),409);code(()->service.update(doctor,m.id(),update()),409);code(()->service.delete(doctor,m.id()),409);
    }
    @Test void onlyDraftOwnerMayEdit(){
        var m=service.doctorCreate(doctor,1L,input("LESION"));var alternateAccount=new CurrentDoctorContext(71L,"d","d","doctor","doctor",null,null,20L);
        code(()->service.update(alternateAccount,m.id(),update()),403);
    }
    @Test void deletesDraftButPreservesAuditHistory(){
        var m=service.doctorCreate(doctor,1L,input("LESION"));service.delete(doctor,m.id());assertThat(service.doctorList(doctor,1L)).isEmpty();
        assertThat(service.history(doctor,m.id())).extracting(BodyMarkerAudit::getAction).containsExactly("CREATE","DELETE");
    }
    @Test void snapshotsPreservePreviousVersionsAndActors() throws Exception {
        var m=service.doctorCreate(doctor,1L,input("LESION"));service.update(doctor,m.id(),update());service.review(doctor,m.id(),new BodyMarkerRequests.Review("CONFIRM",null));
        var records=service.history(doctor,m.id());assertThat(records).extracting(BodyMarkerAudit::getAction).containsExactly("CREATE","EDIT","CONFIRM");
        assertThat(json.readTree(records.get(0).getSnapshotJson()).get("description").asText()).isEqualTo("疼痛");
        assertThat(json.readTree(records.get(1).getSnapshotJson()).get("description").asText()).isEqualTo("更正");
        assertThat(records).allMatch(a->a.getActorId().equals(70L));
    }
    @Test void validatesCatalogEnumsAndText(){
        for(String[] location:new String[][]{{"unknown","LEFT","FRONT","SUPERFICIAL"},{"lung-left","RIGHT","INTERNAL","DEEP"},{"brain","LEFT","FRONT","DEEP"},{"brain","LEFT","INTERNAL","SUPERFICIAL"},{"chest",null,"FRONT","DEEP"}}){
            var q=new BodyMarkerRequests.Create("SYMPTOM",location[0],"ignored",location[1],location[2],location[3],"疼痛",null,null,null,"v1");code(()->service.patientCreate(patient,1L,q),400);
        }
        code(()->service.patientCreate(patient,1L,new BodyMarkerRequests.Create("SYMPTOM","chest","ignored","LEFT","FRONT","DEEP","x".repeat(2001),null,null,null,"v1")),400);
        code(()->service.patientCreate(patient,1L,new BodyMarkerRequests.Create("SYMPTOM","chest","ignored","LEFT","FRONT","DEEP","pain","UNKNOWN",null,null,"v1")),400);
        code(()->service.patientCreate(patient,1L,new BodyMarkerRequests.Create("SYMPTOM","chest","ignored","LEFT","FRONT","DEEP","pain",null,"x".repeat(121),null,"v1")),400);
        code(()->service.doctorCreate(doctor,1L,new BodyMarkerRequests.Create("LESION","chest","ignored","LEFT","FRONT","DEEP","pain",null,null,"x".repeat(2001),"v1")),400);
    }
    @Test void limitsCountAndModelVersion(){
        when(markers.countByRegistrationId(1L)).thenReturn(100L);code(()->service.patientCreate(patient,1L,input("SYMPTOM")),400);verify(registrations).findForBodyMarkerUpdate(1L);
    }
    @Test void nullActionIsBadRequestNotServerError(){var m=service.patientCreate(patient,1L,input("SYMPTOM"));code(()->service.review(doctor,m.id(),new BodyMarkerRequests.Review(null,null)),400);}
    @Test void doctorCannotReturnOwnDraft(){var m=service.doctorCreate(doctor,1L,input("LESION"));code(()->service.review(doctor,m.id(),new BodyMarkerRequests.Review("RETURN","reason")),400);}
}
