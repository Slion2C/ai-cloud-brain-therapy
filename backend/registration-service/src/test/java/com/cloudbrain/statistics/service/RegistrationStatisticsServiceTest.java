package com.cloudbrain.statistics.service;

import com.cloudbrain.registration.repository.RegistrationRepository;
import com.cloudbrain.doctor.repository.DoctorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/**
 * RegistrationStatisticsService 单元测试（JUnit 5 + Mockito）
 * 正常/异常/边界三种场景
 *
 * RegistrationStatisticsService 从数据库拉取数据后在内存中做统计聚合，
 * 不依赖 Spring Data 的 countBy 方法。
 */
@ExtendWith(MockitoExtension.class)
class RegistrationStatisticsServiceTest {

    @Mock
    private RegistrationRepository repository;

    @Mock
    private DoctorRepository doctorRepository;

    private RegistrationStatisticsService service;

    @BeforeEach
    void setUp() {
        service = new RegistrationStatisticsService(repository, doctorRepository);
    }

    // ──────────────────────────────────────────────
    // 正常场景
    // ──────────────────────────────────────────────

    @Test
    void overviewWithEmptyDataReturnsZero() {
        when(repository.findAll()).thenReturn(List.of());

        var overview = service.overview(LocalDate.now(), LocalDate.now(), null, null);
        assertThat(overview.visitCount()).isZero();
        assertThat(overview.completedVisitCount()).isZero();
    }

    @Test
    void overviewWithData() {
        var registration = mock(com.cloudbrain.registration.domain.Registration.class);
        when(registration.getVisitDate()).thenReturn(LocalDate.now());
        when(registration.getStatus()).thenReturn("COMPLETED");
        when(repository.findAll()).thenReturn(List.of(registration));

        var overview = service.overview(LocalDate.now(), LocalDate.now(), null, null);
        assertThat(overview.visitCount()).isEqualTo(1);
        assertThat(overview.completedVisitCount()).isEqualTo(1);
    }

    // ──────────────────────────────────────────────
    // 异常场景
    // ──────────────────────────────────────────────

    @Test
    void filteredReturnsEmptyWhenAllOutOfRange() {
        var registration = mock(com.cloudbrain.registration.domain.Registration.class);
        when(registration.getVisitDate()).thenReturn(LocalDate.of(2020, 1, 1));
        when(repository.findAll()).thenReturn(List.of(registration));

        // 查询 2026 年的数据，2020 年的记录不会被包含
        var overview = service.overview(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), null, null);
        assertThat(overview.visitCount()).isZero();
    }

    // ──────────────────────────────────────────────
    // 边界场景
    // ──────────────────────────────────────────────

    @Test
    void overviewWithNullDatesDefaultsToRecent30Days() {
        when(repository.findAll()).thenReturn(List.of());
        // null startDate/endDate 应使用默认值（近30天），不应抛出异常
        var overview = service.overview(null, null, null, null);
        assertThat(overview).isNotNull();
    }

    @Test
    void advanceBookingsAreCountedOnVisitDateInsteadOfCreationDate() {
        var visitDate = LocalDate.of(2026, 9, 22);
        var registration = mock(com.cloudbrain.registration.domain.Registration.class);
        when(registration.getVisitDate()).thenReturn(visitDate);
        when(registration.getStatus()).thenReturn("COMPLETED");
        when(repository.findAll()).thenReturn(List.of(registration));
        var trend = service.visitTrend(visitDate, visitDate, null, null, "DAY");
        assertThat(trend.labels()).containsExactly("2026-09-22");
        assertThat(trend.series().get(0).data()).containsExactly(1L);
        verify(registration, never()).getCreatedAt();
        assertThat(service.overview(visitDate.minusDays(1), visitDate.minusDays(1), null, null).visitCount()).isZero();
    }

    @Test
    void doctorStatisticsDoesNotFailWhenRegistrationReferencesDeletedDoctor() {
        var registration = mock(com.cloudbrain.registration.domain.Registration.class);
        var deletedDoctor = mock(com.cloudbrain.doctor.domain.Doctor.class);
        when(registration.getVisitDate()).thenReturn(LocalDate.now());
        when(registration.getStatus()).thenReturn("COMPLETED");
        when(registration.getDoctor()).thenReturn(deletedDoctor);
        when(deletedDoctor.getId()).thenReturn(3L);
        when(repository.findAll()).thenReturn(List.of(registration));
        when(doctorRepository.findAll()).thenReturn(List.of());

        var statistics = service.doctors(LocalDate.now(), LocalDate.now(), null, null);

        assertThat(statistics.items()).singleElement().satisfies(item -> {
            assertThat(item.doctorId()).isEqualTo(3L);
            assertThat(item.doctorName()).isEqualTo("未关联医生");
            assertThat(item.departmentName()).isEqualTo("未关联科室");
            assertThat(item.visitCount()).isEqualTo(1);
            assertThat(item.completedVisitCount()).isEqualTo(1);
        });
        verify(deletedDoctor, never()).getName();
        verify(deletedDoctor, never()).getDepartment();
    }

    @Test
    void doctorStatisticsUsesExistingDoctorAndCountsCompletedVisits() {
        var doctor = mock(com.cloudbrain.doctor.domain.Doctor.class);
        var reference = mock(com.cloudbrain.doctor.domain.Doctor.class);
        var department = mock(com.cloudbrain.department.domain.Department.class);
        var completed = mock(com.cloudbrain.registration.domain.Registration.class);
        var pending = mock(com.cloudbrain.registration.domain.Registration.class);
        when(doctor.getId()).thenReturn(7L);
        when(doctor.getName()).thenReturn("Test Doctor");
        when(doctor.getDepartment()).thenReturn(department);
        when(department.getName()).thenReturn("Test Department");
        when(reference.getId()).thenReturn(7L);
        for (var registration : List.of(completed, pending)) {
            when(registration.getVisitDate()).thenReturn(LocalDate.now());
            when(registration.getDoctor()).thenReturn(reference);
        }
        when(completed.getStatus()).thenReturn("COMPLETED");
        when(pending.getStatus()).thenReturn("CHECKED_IN");
        when(repository.findAll()).thenReturn(List.of(completed, pending));
        when(doctorRepository.findAll()).thenReturn(List.of(doctor));

        assertThat(service.doctors(null, null, null, null).items()).singleElement().satisfies(item -> {
            assertThat(item.doctorId()).isEqualTo(7L);
            assertThat(item.doctorName()).isEqualTo("Test Doctor");
            assertThat(item.departmentName()).isEqualTo("Test Department");
            assertThat(item.visitCount()).isEqualTo(2);
            assertThat(item.completedVisitCount()).isEqualTo(1);
            assertThat(item.completionRate()).isEqualTo(0.5);
        });
        verify(reference, never()).getName();
        verify(reference, never()).getDepartment();
    }
}
