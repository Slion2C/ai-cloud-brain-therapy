package com.cloudbrain.patient.controller;

import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.registration.domain.Registration;
import com.cloudbrain.registration.repository.RegistrationRepository;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.doctor.domain.Doctor;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.LocalDate;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;

class PatientHomeSummaryTest {
    @Test
    void selectsNearestActiveVisitInsteadOfLatestCreatedOrCompletedVisit() {
        EntityManager em = mock(EntityManager.class);
        RegistrationRepository repository = mock(RegistrationRepository.class);
        HttpServletRequest request = mock(HttpServletRequest.class);
        Patient patient = mock(Patient.class); when(patient.getId()).thenReturn(1L);
        when(request.getAttribute("tokenSubject")).thenReturn("1");
        when(em.find(Patient.class,1L)).thenReturn(patient);
        Registration completed = registration(patient,1,LocalDate.now()); completed.completeVisit();
        Registration later = registration(patient,2,LocalDate.now().plusDays(4));
        Registration next = registration(patient,3,LocalDate.now().plusDays(1)); next.startVisit();
        Registration past = registration(patient,4,LocalDate.now().minusDays(1));
        when(repository.findByPatientIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(completed,later,next,past));
        var summary = new PatientProfileController(em,repository).getHomeSummary(request).data();
        assertThat(summary.latestRegistration().registrationId()).isEqualTo(3L);
        assertThat(summary.pendingRegistrationCount()).isEqualTo(1);
    }
    private Registration registration(Patient patient, long id, LocalDate date) {
        Registration item = new Registration("REG"+id, patient, mock(Department.class), mock(Doctor.class), null,null,date,"09:00-09:30","","A001",0,0,date.atTime(9,0),"自费","","");
        ReflectionTestUtils.setField(item,"id",id);
        return item;
    }
}
