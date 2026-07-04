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
}
