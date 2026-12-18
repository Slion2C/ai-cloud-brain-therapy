package com.cloudbrain.registration.controller;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.Result;
import com.cloudbrain.common.internal.client.RegistrationInternalClient.ScheduleDeleteRequest;
import com.cloudbrain.common.internal.client.RegistrationInternalClient.ScheduleGenerateRequest;
import com.cloudbrain.common.internal.client.RegistrationInternalClient.ScheduleSaveRequest;
import com.cloudbrain.common.internal.client.RegistrationInternalClient.ScheduleSlotSaveRequest;
import com.cloudbrain.common.internal.client.RegistrationInternalClient.ScheduleStatusRequest;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.department.repository.DepartmentRepository;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.repository.DoctorRepository;
import com.cloudbrain.registration.domain.DoctorSchedule;
import com.cloudbrain.registration.repository.DoctorScheduleRepository;
import com.cloudbrain.registration.repository.DoctorScheduleSlotRepository;
import com.cloudbrain.registration.repository.RegistrationRepository;
import com.cloudbrain.registration.service.ScheduleAvailabilityCache;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InternalAdminScheduleCacheTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 20);

    @Mock
    private DepartmentRepository departmentRepository;
    @Mock
    private DoctorRepository doctorRepository;
    @Mock
    private DoctorScheduleRepository scheduleRepository;
    @Mock
    private DoctorScheduleSlotRepository slotRepository;
    @Mock
    private RegistrationRepository registrationRepository;
    @Mock
    private ScheduleAvailabilityCache scheduleCache;

    private InternalAdminRegistrationController controller;
    private Department department;
    private Doctor doctor;

    @BeforeEach
    void setUp() {
        controller = new InternalAdminRegistrationController(departmentRepository, doctorRepository,
                scheduleRepository, slotRepository, registrationRepository, scheduleCache);
        department = new Department("性能演练神经内科", "synthetic");
        ReflectionTestUtils.setField(department, "id", 2L);
        doctor = new Doctor(department, "演练医生", "主治医师", "性能演练");
        ReflectionTestUtils.setField(doctor, "id", 3L);
    }

    @Test
    void saveStatusDeleteAndGenerateEvictTheScheduleKey() {
        when(doctorRepository.findById(3L)).thenReturn(Optional.of(doctor));
        when(scheduleRepository.findByDoctorIdAndScheduleDateAndShiftType(3L, DATE, "AM"))
                .thenReturn(Optional.empty());
        when(scheduleRepository.saveAndFlush(any())).thenAnswer(invocation -> {
            DoctorSchedule saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 50L);
            return saved;
        });
        when(scheduleRepository.findById(50L)).thenReturn(Optional.empty());
        when(slotRepository.findByScheduleIdOrderBySlotStartTimeAsc(50L)).thenReturn(List.of());

        controller.saveSchedule(new ScheduleSaveRequest(
                null, 3L, DATE, "08:00-12:00", "AM",
                LocalTime.of(8, 0), LocalTime.of(12, 0),
                8, 8, 8, 8, true, List.of()));
        verify(scheduleCache).evictAfterCommit(2L, DATE);

        DoctorSchedule existing = new DoctorSchedule(doctor, DATE, "08:00-12:00", 8, 8);
        ReflectionTestUtils.setField(existing, "id", 50L);
        when(scheduleRepository.findById(50L)).thenReturn(Optional.of(existing));
        controller.updateScheduleStatus(new ScheduleStatusRequest(50L, false));
        verify(scheduleCache, org.mockito.Mockito.times(2)).evictAfterCommit(2L, DATE);

        controller.deleteSchedule(new ScheduleDeleteRequest(50L));
        verify(scheduleCache, org.mockito.Mockito.times(3)).evictAfterCommit(2L, DATE);

        when(scheduleRepository.findByDoctorIdAndScheduleDateAndShiftType(3L, DATE.plusDays(1), "AM"))
                .thenReturn(Optional.of(existing));
        when(slotRepository.findByScheduleIdOrderBySlotStartTimeAsc(50L)).thenReturn(List.of(slot()));
        when(scheduleRepository.findByDoctorIdOrderByScheduleDateAscTimeSlotAsc(3L)).thenReturn(List.of());
        controller.generateSchedules(new ScheduleGenerateRequest(3L, DATE.plusDays(1), 1, List.of("08:00-12:00"), 8));
        verify(scheduleCache).evictAfterCommit(2L, DATE.plusDays(1));
    }

    @Test
    void saveEvictsThePreviousDepartmentAndDateWhenBothChange() {
        Department otherDepartment = new Department("其他演练科室", "synthetic");
        ReflectionTestUtils.setField(otherDepartment, "id", 9L);
        Doctor otherDoctor = new Doctor(otherDepartment, "其他医生", "主治医师", "性能演练");
        ReflectionTestUtils.setField(otherDoctor, "id", 8L);
        when(doctorRepository.findById(8L)).thenReturn(Optional.of(otherDoctor));
        DoctorSchedule existing = new DoctorSchedule(doctor, DATE, "08:00-12:00", 8, 8);
        ReflectionTestUtils.setField(existing, "id", 50L);
        when(scheduleRepository.findById(50L)).thenReturn(Optional.of(existing));
        when(scheduleRepository.findByDoctorIdAndScheduleDateAndShiftType(8L, DATE.plusDays(3), "AM"))
                .thenReturn(Optional.empty());
        when(scheduleRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(slotRepository.findByScheduleIdOrderBySlotStartTimeAsc(50L)).thenReturn(List.of());

        controller.saveSchedule(new ScheduleSaveRequest(
                50L, 8L, DATE.plusDays(3), "08:00-12:00", "AM",
                LocalTime.of(8, 0), LocalTime.of(12, 0),
                8, 8, 8, 8, true, List.of()));

        verify(scheduleCache).evictAfterCommit(2L, DATE);
        verify(scheduleCache).evictAfterCommit(9L, DATE.plusDays(3));
    }

    @Test
    void failedSaveDoesNotEvict() {
        when(doctorRepository.findById(3L)).thenReturn(Optional.of(doctor));
        when(scheduleRepository.findByDoctorIdAndScheduleDateAndShiftType(3L, DATE, "AM"))
                .thenReturn(Optional.empty());
        when(scheduleRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("dup"));

        assertThatThrownBy(() -> controller.saveSchedule(new ScheduleSaveRequest(
                null, 3L, DATE, "08:00-12:00", "AM",
                LocalTime.of(8, 0), LocalTime.of(12, 0),
                8, 8, 8, 8, true, List.of())))
                .isInstanceOf(BusinessException.class);
        verify(scheduleCache, never()).evictAfterCommit(any(), any());
    }

    @Test
    void slotValidationFailureDoesNotEvict() {
        when(doctorRepository.findById(3L)).thenReturn(Optional.of(doctor));
        when(scheduleRepository.findByDoctorIdAndScheduleDateAndShiftType(3L, DATE, "AM"))
                .thenReturn(Optional.empty());
        when(scheduleRepository.saveAndFlush(any())).thenAnswer(invocation -> {
            DoctorSchedule saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 50L);
            return saved;
        });

        assertThatThrownBy(() -> controller.saveSchedule(new ScheduleSaveRequest(
                null, 3L, DATE, "08:00-12:00", "AM",
                LocalTime.of(8, 0), LocalTime.of(12, 0),
                8, 8, 8, 8, true,
                List.of(new ScheduleSlotSaveRequest(null, LocalTime.of(8, 0), LocalTime.of(8, 30), 9, 9, true)))))
                .isInstanceOf(BusinessException.class);
        verify(scheduleCache, never()).evictAfterCommit(any(), any());
    }

    @Test
    void cacheEvictFailureDoesNotFailTheSave() {
        when(doctorRepository.findById(3L)).thenReturn(Optional.of(doctor));
        when(scheduleRepository.findByDoctorIdAndScheduleDateAndShiftType(3L, DATE, "AM"))
                .thenReturn(Optional.empty());
        when(scheduleRepository.saveAndFlush(any())).thenAnswer(invocation -> {
            DoctorSchedule saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 50L);
            return saved;
        });
        when(scheduleRepository.findById(50L)).thenReturn(Optional.empty());
        when(slotRepository.findByScheduleIdOrderBySlotStartTimeAsc(50L)).thenReturn(List.of());
        doThrow(new IllegalStateException("redis")).when(scheduleCache).evictAfterCommit(any(), any());

        Result<?> result = controller.saveSchedule(new ScheduleSaveRequest(
                null, 3L, DATE, "08:00-12:00", "AM",
                LocalTime.of(8, 0), LocalTime.of(12, 0),
                8, 8, 8, 8, true, List.of()));

        assertThat(result.code()).isEqualTo(200);
    }

    private static com.cloudbrain.registration.domain.DoctorScheduleSlot slot() {
        return org.mockito.Mockito.mock(com.cloudbrain.registration.domain.DoctorScheduleSlot.class);
    }
}
