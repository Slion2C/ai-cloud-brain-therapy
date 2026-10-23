package com.cloudbrain.registration.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.department.repository.DepartmentRepository;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.repository.DoctorRepository;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.registration.domain.DoctorSchedule;
import com.cloudbrain.registration.domain.DoctorScheduleSlot;
import com.cloudbrain.registration.domain.Registration;
import com.cloudbrain.registration.dto.RegistrationCreateRequest;
import com.cloudbrain.registration.repository.DoctorScheduleRepository;
import com.cloudbrain.registration.repository.DoctorScheduleSlotRepository;
import com.cloudbrain.registration.repository.RegistrationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class PatientPortalRegistrationTest {
    private final RegistrationRepository registrations = mock(RegistrationRepository.class);
    private final DoctorScheduleRepository schedules = mock(DoctorScheduleRepository.class);
    private final DoctorScheduleSlotRepository slots = mock(DoctorScheduleSlotRepository.class);
    private final DepartmentRepository departments = mock(DepartmentRepository.class);
    private final DoctorRepository doctors = mock(DoctorRepository.class);
    private final Patient patient = mock(Patient.class);
    private final Department department = mock(Department.class);
    private final Doctor doctor = mock(Doctor.class);
    private final LocalDate date = LocalDate.now().plusDays(1);
    private final RegistrationService service = new RegistrationService(registrations, schedules, slots, departments, doctors);

    @BeforeEach
    void setup() {
        when(patient.getId()).thenReturn(1L);
        when(patient.isProfileCompleted()).thenReturn(true);
        when(department.getId()).thenReturn(2L);
        when(department.getEnabled()).thenReturn(true);
        when(doctor.getId()).thenReturn(3L);
        when(doctor.getEnabled()).thenReturn(true);
        when(doctor.getDepartment()).thenReturn(department);
        when(departments.findById(2L)).thenReturn(Optional.of(department));
        when(doctors.findById(3L)).thenReturn(Optional.of(doctor));
        when(registrations.findTop20ByDoctorIdAndCalledAtIsNotNullAndCompletedAtIsNotNullOrderByCompletedAtDesc(3L)).thenReturn(List.of());
    }

    private Registration registration(long id, String timeSlot) {
        Registration item = new Registration("REG" + id, patient, department, doctor, null, null, date,
                timeSlot, "", "A" + id, 99, 999, date.atTime(9,0), "自费", "", "");
        ReflectionTestUtils.setField(item, "id", id);
        ReflectionTestUtils.setField(item, "createdAt", LocalDateTime.of(2026,1,1,0,0).plusMinutes(id));
        return item;
    }

    @Test
    void incompleteProfileCannotCreateOrRescheduleBeforeAccessingAnyQuota() {
        when(patient.isProfileCompleted()).thenReturn(false);
        assertThatThrownBy(() -> service.create(patient, null))
                .isInstanceOf(BusinessException.class).hasMessage("请先完善患者信息后再预约就诊");
        assertThatThrownBy(() -> service.reschedule(patient, 1L, null))
                .isInstanceOf(BusinessException.class).hasMessage("请先完善患者信息后再预约就诊");
        verifyNoInteractions(registrations, slots, schedules, departments, doctors);
    }

    @Test
    void refreshCountsOnlyActivePatientsAheadAndDropsCancelledPatients() {
        Registration first = registration(1,"09:00-09:30");
        Registration cancelled = registration(2,"09:00-09:30"); cancelled.cancel();
        Registration current = registration(3,"09:00-09:30");
        Registration later = registration(4,"09:00-09:30");
        Registration otherSlot = registration(5,"10:00-10:30");
        when(registrations.findById(3L)).thenReturn(Optional.of(current));
        when(registrations.findByDoctorIdAndVisitDateOrderByQueueNoAsc(3L,date)).thenReturn(List.of(first,cancelled,current,later,otherSlot));
        var response = service.detail(patient,3L);
        assertThat(response.queueAheadCount()).isEqualTo(1);
        assertThat(response.estimatedWaitMinutes()).isEqualTo(8);
        first.completeVisit();
        assertThat(service.detail(patient,3L).queueAheadCount()).isZero();
        assertThat(current.getQueueAheadCount()).isEqualTo(99); // Read does not persist a new snapshot.
    }

    @Test
    void completedRegistrationHasNoLiveQueueEstimate() {
        Registration item = registration(1,"09:00-09:30"); item.completeVisit();
        when(registrations.findById(1L)).thenReturn(Optional.of(item));
        assertThat(service.detail(patient,1L).estimatedWaitMinutes()).isNull();
    }

    @Test
    void rejectsAnotherPatientsDetailBeforeCalculatingQueue() {
        Registration item = registration(1,"09:00-09:30");
        when(registrations.findById(1L)).thenReturn(Optional.of(item));
        Patient other = mock(Patient.class); when(other.getId()).thenReturn(9L);
        assertThatThrownBy(() -> service.detail(other,1L)).isInstanceOf(BusinessException.class).hasMessageContaining("无权");
        verify(registrations, never()).findByDoctorIdAndVisitDateOrderByQueueNoAsc(any(),any());
    }

    @Test
    void rejectsPastDateBeforeOccupyingQuota() {
        var request = new RegistrationCreateRequest(2L,3L,10L,100L,LocalDate.now().minusDays(1).toString(),"09:00-09:30","","自费");
        assertThatThrownBy(() -> service.create(patient,request)).isInstanceOf(BusinessException.class).hasMessageContaining("过去");
        verifyNoInteractions(slots,schedules);
    }

    @Test
    void rejectsSlotFromDifferentScheduleBeforeOccupyingQuota() {
        DoctorSchedule schedule = mock(DoctorSchedule.class); when(schedule.getId()).thenReturn(20L);
        DoctorScheduleSlot slot = mock(DoctorScheduleSlot.class); when(slot.getSchedule()).thenReturn(schedule);
        when(slots.findById(100L)).thenReturn(Optional.of(slot));
        var request = new RegistrationCreateRequest(2L,3L,10L,100L,date.toString(),"09:00-09:30","","自费");
        assertThatThrownBy(() -> service.create(patient,request)).isInstanceOf(BusinessException.class).hasMessageContaining("不匹配");
        verify(schedule,never()).occupyQuota(); verify(slot,never()).occupyQuota();
    }
}
