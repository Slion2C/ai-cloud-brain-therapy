package com.cloudbrain.statistics.service;

import com.cloudbrain.registration.repository.RegistrationRepository;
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

    private RegistrationStatisticsService service;

    @BeforeEach
    void setUp() {
        service = new RegistrationStatisticsService(repository);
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
        when(registration.getCreatedAt()).thenReturn(java.time.LocalDateTime.now());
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
        when(registration.getCreatedAt()).thenReturn(java.time.LocalDateTime.of(2020, 1, 1, 0, 0));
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
}
