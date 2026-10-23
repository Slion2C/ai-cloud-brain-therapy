package com.cloudbrain.statistics.service;

import com.cloudbrain.pharmacy.repository.PharmacyInventoryBatchRepository;
import com.cloudbrain.pharmacy.repository.PharmacyInventoryRepository;
import com.cloudbrain.pharmacy.repository.PharmacyTransactionRepository;
import com.cloudbrain.prescription.repository.PrescriptionRepository;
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
 * PrescriptionStatisticsService 单元测试（JUnit 5 + Mockito）
 *
 * PrescriptionStatisticsService 从数据库拉取全部数据后在内存中做统计聚合。
 */
@ExtendWith(MockitoExtension.class)
class PrescriptionStatisticsServiceTest {

    @Mock private PrescriptionRepository prescriptionRepository;
    @Mock private PharmacyTransactionRepository transactionRepository;
    @Mock private PharmacyInventoryRepository inventoryRepository;
    @Mock private PharmacyInventoryBatchRepository batchRepository;

    private PrescriptionStatisticsService service;

    @BeforeEach
    void setUp() {
        service = new PrescriptionStatisticsService(prescriptionRepository, transactionRepository,
                inventoryRepository, batchRepository);
    }

    @Test
    void overviewWithEmptyDataReturnsZero() {
        when(prescriptionRepository.findAll()).thenReturn(List.of());
        var overview = service.overview(LocalDate.now(), LocalDate.now(), null, null);
        assertThat(overview.prescriptionCount()).isZero();
    }

    @Test
    void missingRiskIsNotClassifiedAsLowAndPendingReviewIsNotApproved() {
        var prescriptions = java.util.Arrays.asList(
            prescription(null,"PENDING_REVIEW"), prescription("LOW","PENDING_DISPENSE"),
            prescription("MEDIUM","DISPENSED"), prescription("HIGH","BLOCKED"));
        when(prescriptionRepository.findAll()).thenReturn(prescriptions);
        var chart=service.prescriptionRiskChart(LocalDate.now(),LocalDate.now(),null,null);
        assertThat(chart.labels()).containsExactly("低风险","中风险","高风险","未评估 / 未分类");
        assertThat(chart.series().get(0).data()).containsExactly(1L,1L,1L,1L);
        var statistics=service.prescriptions(LocalDate.now(),LocalDate.now(),null,null);
        assertThat(statistics.approvedCount()).isEqualTo(2);
        assertThat(statistics.rejectedCount()).isEqualTo(1);
    }
    private com.cloudbrain.prescription.domain.Prescription prescription(String risk,String status) {
        return new com.cloudbrain.prescription.domain.Prescription(null,null,null,null,"test","",risk,"","",status,java.time.LocalDateTime.now());
    }
}
