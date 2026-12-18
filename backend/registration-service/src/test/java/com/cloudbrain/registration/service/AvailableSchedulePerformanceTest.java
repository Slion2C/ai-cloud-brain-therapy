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
import com.cloudbrain.registration.dto.AvailableScheduleResponse;
import com.cloudbrain.registration.dto.RegistrationCreateRequest;
import com.cloudbrain.registration.dto.RegistrationRescheduleRequest;
import com.cloudbrain.registration.repository.DoctorScheduleRepository;
import com.cloudbrain.registration.repository.DoctorScheduleSlotRepository;
import com.cloudbrain.registration.repository.RegistrationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AvailableSchedulePerformanceTest {

    private static final ZoneId CLINIC = ZoneId.of("Asia/Shanghai");
    /** 10:00 in Asia/Shanghai. The calendar day is fixed by this clock, not by the wall clock. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-06-15T02:00:00Z"), CLINIC);
    private static final LocalDate VISIT = LocalDate.now(CLOCK);

    @Mock
    private RegistrationRepository registrationRepository;
    @Mock
    private DoctorScheduleRepository scheduleRepository;
    @Mock
    private DoctorScheduleSlotRepository slotRepository;
    @Mock
    private DepartmentRepository departmentRepository;
    @Mock
    private DoctorRepository doctorRepository;
    @Mock
    private ScheduleAvailabilityCache scheduleCache;

    private RegistrationService service;
    private Department department;
    private Doctor doctor;

    @BeforeEach
    void setUp() {
        service = new RegistrationService(registrationRepository, scheduleRepository, slotRepository,
                departmentRepository, doctorRepository, null, scheduleCache, CLOCK);
        department = department(2L, "性能演练神经内科", true);
        doctor = doctor(3L, department, "演练医生", true);
    }

    @Test
    void loadsSchedulesAndSlotsInBatchesAndDropsEndedSlots() {
        when(departmentRepository.findById(2L)).thenReturn(Optional.of(department));
        when(scheduleCache.get(2L, VISIT)).thenReturn(Optional.empty());
        Doctor otherDepartmentDoctor = doctor(9L, department(9L, "其他科室", true), "其他医生", true);
        Doctor disabledDoctor = doctor(4L, department, "停用医生", false);
        DoctorSchedule otherDepartment = schedule(1L, otherDepartmentDoctor, "08:00-12:00", 10, 8);
        DoctorSchedule disabled = schedule(2L, doctor, "08:00-12:00", 10, 8);
        disabled.setEnabled(false);
        DoctorSchedule full = schedule(3L, doctor, "08:00-12:00", 10, 0);
        DoctorSchedule disabledDoctorSchedule = schedule(4L, disabledDoctor, "08:00-12:00", 10, 8);
        DoctorSchedule afternoon = schedule(11L, doctor, "14:00-17:00", 10, 6);
        DoctorSchedule morning = schedule(10L, doctor, "08:00-12:00", 10, 8);
        when(scheduleRepository.findAvailableByDepartmentAndDate(2L, VISIT)).thenReturn(List.of(
                otherDepartment, disabled, full, disabledDoctorSchedule, afternoon, morning));
        DoctorScheduleSlot ended = slot(100L, morning, LocalTime.of(9, 0), LocalTime.of(9, 30), 2, 1);
        DoctorScheduleSlot open = slot(101L, morning, LocalTime.of(10, 0), LocalTime.of(10, 30), 2, 1);
        DoctorScheduleSlot closed = slot(102L, morning, LocalTime.of(11, 0), LocalTime.of(11, 30), 2, 1);
        closed.setEnabled(false);
        DoctorScheduleSlot empty = slot(103L, morning, LocalTime.of(11, 30), LocalTime.of(12, 0), 2, 0);
        DoctorScheduleSlot afternoonSlot = slot(104L, afternoon, LocalTime.of(14, 0), LocalTime.of(14, 30), 2, 1);
        when(slotRepository.findBookableByScheduleIdIn(List.of(11L, 10L)))
                .thenReturn(List.of(afternoonSlot, ended, open, closed, empty));

        List<AvailableScheduleResponse> result = service.availableSchedules(2L, VISIT.toString());

        assertThat(result).extracting(AvailableScheduleResponse::scheduleId).containsExactly(11L, 10L);
        assertThat(result.get(1).slots()).extracting(AvailableScheduleResponse.ScheduleSlotResponse::slotId)
                .containsExactly(101L);
        assertThat(result.get(0).slots()).extracting(AvailableScheduleResponse.ScheduleSlotResponse::slotId)
                .containsExactly(104L);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<AvailableScheduleResponse>> cached = ArgumentCaptor.forClass(List.class);
        verify(scheduleCache).put(eq(2L), eq(VISIT), cached.capture());
        assertThat(cached.getValue().get(1).slots()).extracting(AvailableScheduleResponse.ScheduleSlotResponse::slotId)
                .containsExactly(100L, 101L);
        verify(scheduleRepository, never()).findByScheduleDateBetweenOrderByScheduleDateAscTimeSlotAsc(any(), any());
        verify(slotRepository, never()).findByScheduleIdOrderBySlotStartTimeAsc(any());
    }

    @Test
    void splitsSlotReadsIntoBatchesOfFiveHundred() {
        when(departmentRepository.findById(2L)).thenReturn(Optional.of(department));
        when(scheduleCache.get(2L, VISIT)).thenReturn(Optional.empty());
        List<DoctorSchedule> schedules = new ArrayList<>();
        for (int i = 1; i <= 501; i++) {
            schedules.add(schedule(i, doctor, "08:00-12:00", 4, 2));
        }
        when(scheduleRepository.findAvailableByDepartmentAndDate(2L, VISIT)).thenReturn(schedules);
        when(slotRepository.findBookableByScheduleIdIn(anyCollection())).thenReturn(List.of());

        List<AvailableScheduleResponse> result = service.availableSchedules(2L, VISIT.toString());

        assertThat(result).hasSize(501);
        assertThat(result.get(0).slots()).isEmpty();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<java.util.Collection<Long>> batches = ArgumentCaptor.forClass(java.util.Collection.class);
        verify(slotRepository, times(2)).findBookableByScheduleIdIn(batches.capture());
        assertThat(batches.getAllValues()).extracting(java.util.Collection::size).containsExactly(500, 1);
        verify(slotRepository, never()).findByScheduleIdOrderBySlotStartTimeAsc(any());
    }

    @Test
    void cacheHitStillLoadsTheDepartmentAndSkipsScheduleAndSlotQueries() {
        when(departmentRepository.findById(2L)).thenReturn(Optional.of(department));
        AvailableScheduleResponse.ScheduleSlotResponse ended = new AvailableScheduleResponse.ScheduleSlotResponse(
                1L, "09:00-09:30", LocalTime.of(9, 0), LocalTime.of(9, 30), 2, 1, true);
        AvailableScheduleResponse.ScheduleSlotResponse open = new AvailableScheduleResponse.ScheduleSlotResponse(
                2L, "10:00-10:30", LocalTime.of(10, 0), LocalTime.of(10, 30), 2, 1, true);
        AvailableScheduleResponse cached = new AvailableScheduleResponse(
                10L, 3L, "演练医生", 2L, "性能演练神经内科", "主治医师", "性能演练", VISIT,
                "08:00-12:00", "AM", LocalTime.of(8, 0), LocalTime.of(12, 0), 8, 4, 8, 4, "OPEN",
                List.of(ended, open));
        when(scheduleCache.get(2L, VISIT)).thenReturn(Optional.of(List.of(cached)));

        List<AvailableScheduleResponse> result = service.availableSchedules(2L, VISIT.toString());

        assertThat(result).hasSize(1);
        assertThat(result.get(0).slots()).extracting(AvailableScheduleResponse.ScheduleSlotResponse::slotId)
                .containsExactly(2L);
        verify(departmentRepository, times(1)).findById(2L);
        verifyNoInteractions(scheduleRepository, slotRepository);
        verify(scheduleCache, never()).put(any(), any(), any());
    }

    @Test
    void redisFailureFallsBackToDatabase() {
        when(departmentRepository.findById(2L)).thenReturn(Optional.of(department));
        when(scheduleCache.get(2L, VISIT)).thenThrow(new IllegalStateException("redis down"));
        DoctorSchedule morning = schedule(10L, doctor, "08:00-12:00", 8, 4);
        when(scheduleRepository.findAvailableByDepartmentAndDate(2L, VISIT)).thenReturn(List.of(morning));
        when(slotRepository.findBookableByScheduleIdIn(List.of(10L)))
                .thenReturn(List.of(slot(101L, morning, LocalTime.of(10, 0), LocalTime.of(10, 30), 2, 1)));
        doThrow(new IllegalStateException("redis down")).when(scheduleCache).put(eq(2L), eq(VISIT), any());

        List<AvailableScheduleResponse> result = service.availableSchedules(2L, VISIT.toString());

        assertThat(result).extracting(AvailableScheduleResponse::scheduleId).containsExactly(10L);
        assertThat(result.get(0).slots()).hasSize(1);
    }

    @Test
    void pastDateAndDisabledDepartmentDoNotTouchCacheOrSchedules() {
        when(departmentRepository.findById(2L)).thenReturn(Optional.of(department));
        assertThat(service.availableSchedules(2L, VISIT.minusDays(1).toString())).isEmpty();

        department.setEnabled(false);
        assertThat(service.availableSchedules(2L, VISIT.toString())).isEmpty();

        verifyNoInteractions(scheduleRepository, slotRepository, scheduleCache);
    }

    @Test
    void missingDepartmentThrowsBeforeCache() {
        when(departmentRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.availableSchedules(404L, VISIT.toString()))
                .isInstanceOf(BusinessException.class)
                .hasMessage("科室不存在");
        verifyNoInteractions(scheduleCache, scheduleRepository, slotRepository);
    }

    @Test
    void createCancelAndRescheduleEvictTheAffectedDates() {
        Patient patient = new Patient("perf-user", "hash", "演练患者", "13900000000");
        ReflectionTestUtils.setField(patient, "id", 1L);
        when(departmentRepository.findById(2L)).thenReturn(Optional.of(department));
        when(doctorRepository.findById(3L)).thenReturn(Optional.of(doctor));
        DoctorSchedule schedule = schedule(10L, doctor, "08:00-12:00", 10, 8);
        DoctorScheduleSlot booked = slot(100L, schedule, LocalTime.of(10, 0), LocalTime.of(10, 30), 4, 3);
        when(slotRepository.findById(100L)).thenReturn(Optional.of(booked));
        when(registrationRepository.countByDoctorIdAndVisitDateAndTimeSlotAndStatusIn(any(), any(), any(), any()))
                .thenReturn(0L);
        when(registrationRepository.countByDoctorIdAndVisitDateAndTimeSlot(any(), any(), any())).thenReturn(0L);
        when(registrationRepository.findTop20ByDoctorIdAndCalledAtIsNotNullAndCompletedAtIsNotNullOrderByCompletedAtDesc(3L))
                .thenReturn(List.of());
        when(registrationRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.create(patient, new RegistrationCreateRequest(
                2L, 3L, 10L, 100L, VISIT.toString(), "10:00-10:30", "", "自费"));
        verify(scheduleCache).evictAfterCommit(2L, VISIT);

        Registration registration = new Registration("REG1", patient, department, doctor, schedule, booked, VISIT,
                "10:00-10:30", "", "A001", 0, 0, VISIT.atTime(10, 0), "自费", "门诊楼 3 层", "301 诊室");
        ReflectionTestUtils.setField(registration, "id", 7L);
        when(registrationRepository.findById(7L)).thenReturn(Optional.of(registration));
        service.cancel(patient, 7L);
        verify(scheduleCache, times(2)).evictAfterCommit(2L, VISIT);

        LocalDate nextDate = VISIT.plusDays(1);
        DoctorSchedule nextSchedule = schedule(12L, doctor, "08:00-12:00", 10, 8);
        ReflectionTestUtils.setField(nextSchedule, "scheduleDate", nextDate);
        DoctorScheduleSlot nextSlot = slot(200L, nextSchedule, LocalTime.of(10, 0), LocalTime.of(10, 30), 4, 3);
        when(slotRepository.findById(200L)).thenReturn(Optional.of(nextSlot));
        Registration pending = new Registration("REG2", patient, department, doctor, schedule, booked, VISIT,
                "10:00-10:30", "", "A002", 0, 0, VISIT.atTime(10, 0), "自费", "门诊楼 3 层", "301 诊室");
        ReflectionTestUtils.setField(pending, "id", 8L);
        when(registrationRepository.findById(8L)).thenReturn(Optional.of(pending));

        service.reschedule(patient, 8L, new RegistrationRescheduleRequest(12L, 200L, nextDate.toString(), "10:00-10:30"));

        verify(scheduleCache, times(3)).evictAfterCommit(2L, VISIT);
        verify(scheduleCache).evictAfterCommit(2L, nextDate);
    }

    @Test
    void datesBeyondTheCacheWindowAreReadFromMysqlAndNotCached() {
        when(departmentRepository.findById(2L)).thenReturn(Optional.of(department));
        LocalDate far = VISIT.plusDays(RegistrationService.CACHE_WINDOW_DAYS + 1);
        when(scheduleRepository.findAvailableByDepartmentAndDate(2L, far)).thenReturn(List.of());

        assertThat(service.availableSchedules(2L, far.toString())).isEmpty();

        verify(departmentRepository).findById(2L);
        verify(scheduleRepository).findAvailableByDepartmentAndDate(2L, far);
        verifyNoInteractions(scheduleCache, slotRepository);
    }

    private static Department department(long id, String name, boolean enabled) {
        Department department = new Department(name, "synthetic");
        ReflectionTestUtils.setField(department, "id", id);
        department.setEnabled(enabled);
        return department;
    }

    private static Doctor doctor(long id, Department department, String name, boolean enabled) {
        Doctor doctor = new Doctor(department, name, "主治医师", "性能演练");
        ReflectionTestUtils.setField(doctor, "id", id);
        ReflectionTestUtils.setField(doctor, "enabled", enabled);
        return doctor;
    }

    private static DoctorSchedule schedule(long id, Doctor doctor, String timeSlot, int max, int left) {
        DoctorSchedule schedule = new DoctorSchedule(doctor, VISIT, timeSlot, max, left);
        ReflectionTestUtils.setField(schedule, "id", id);
        return schedule;
    }

    private static DoctorScheduleSlot slot(long id, DoctorSchedule schedule, LocalTime start, LocalTime end,
                                           int max, int left) {
        DoctorScheduleSlot slot = new DoctorScheduleSlot(schedule, schedule.getDoctor(), start, end, max, left);
        ReflectionTestUtils.setField(slot, "id", id);
        return slot;
    }
}
