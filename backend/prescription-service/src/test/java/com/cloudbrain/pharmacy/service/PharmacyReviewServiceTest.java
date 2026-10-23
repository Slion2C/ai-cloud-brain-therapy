package com.cloudbrain.pharmacy.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.pharmacy.domain.PharmacyInventory;
import com.cloudbrain.pharmacy.domain.PharmacyInventoryBatch;
import com.cloudbrain.pharmacy.dto.PharmacyReviewResponse;
import com.cloudbrain.pharmacy.repository.PharmacyInventoryBatchRepository;
import com.cloudbrain.pharmacy.repository.PharmacyInventoryRepository;
import com.cloudbrain.prescription.domain.Prescription;
import com.cloudbrain.prescription.domain.PrescriptionItem;
import com.cloudbrain.prescription.domain.PrescriptionReviewSnapshot;
import com.cloudbrain.prescription.repository.PrescriptionRepository;
import com.cloudbrain.prescription.repository.PrescriptionReviewSnapshotRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PharmacyReviewServiceTest {

    @Mock private PrescriptionRepository prescriptionRepository;
    @Mock private PrescriptionReviewSnapshotRepository snapshotRepository;
    @Mock private PharmacyInventoryRepository inventoryRepository;
    @Mock private PharmacyInventoryBatchRepository batchRepository;

    private PharmacyReviewService service;
    private DoctorAccount pharmacist;

    @BeforeEach
    void setUp() {
        service = new PharmacyReviewService(prescriptionRepository, snapshotRepository,
                inventoryRepository, batchRepository, new ObjectMapper());
        pharmacist = DoctorAccount.currentContext(7L, "pharmacy", "药师", "pharmacy",
                "药房管理员", "药房", "药师", null, true);
    }

    @Test
    void firstReadCreatesStructuredPharmacyReviewSnapshot() {
        Prescription prescription = prescription(true);
        PharmacyInventory inventory = inventory(20);
        PharmacyInventoryBatch batch = batch(inventory, 20, true, LocalDate.now().plusMonths(6));

        when(snapshotRepository.findByPrescriptionIdAndStage(10L, PharmacyReviewService.STAGE_PHARMACY))
                .thenReturn(Optional.empty());
        when(prescriptionRepository.findWithItemsById(10L)).thenReturn(Optional.of(prescription));
        when(inventoryRepository.findByDrugNameAndSpecification("阿莫西林", "0.25g"))
                .thenReturn(Optional.of(inventory));
        when(batchRepository.findByInventoryIdOrderByExpireDateAscIdAsc(20L)).thenReturn(List.of(batch));
        when(snapshotRepository.save(any(PrescriptionReviewSnapshot.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PharmacyReviewResponse response = service.getOrCreateReview(pharmacist, 10L);

        assertThat(response.status()).isEqualTo("READY");
        assertThat(response.hardBlocked()).isFalse();
        assertThat(response.structuredDetailAvailable()).isTrue();
        assertThat(response.sourceLabels()).contains("门诊结构化审核", "药房库存实时校验");
        verify(snapshotRepository).save(any(PrescriptionReviewSnapshot.class));
    }

    @Test
    void repeatedReadReturnsExistingSnapshotWithoutRecreating() {
        PrescriptionReviewSnapshot snapshot = snapshot(prescription(true), "READY", false);
        when(snapshotRepository.findByPrescriptionIdAndStage(10L, PharmacyReviewService.STAGE_PHARMACY))
                .thenReturn(Optional.of(snapshot));

        PharmacyReviewResponse response = service.getOrCreateReview(pharmacist, 10L);

        assertThat(response.status()).isEqualTo("READY");
        verify(prescriptionRepository, never()).findWithItemsById(10L);
        verify(snapshotRepository, never()).save(any(PrescriptionReviewSnapshot.class));
    }

    @Test
    void hardInventoryBlockRejectsDispense() {
        Prescription prescription = prescription(true);
        PrescriptionReviewSnapshot snapshot = snapshot(prescription, "READY", false);
        when(snapshotRepository.findWithPrescriptionById(99L)).thenReturn(Optional.of(snapshot));
        when(prescriptionRepository.findWithItemsById(10L)).thenReturn(Optional.of(prescription));
        when(inventoryRepository.findByDrugNameAndSpecification("阿莫西林", "0.25g"))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.acknowledgeForDispense(pharmacist, 99L, 10L, true, "已核对"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("未配置库存");
    }

    @Test
    void warningRequiresAcknowledgementAndReviewNote() {
        Prescription prescription = prescription(false);
        PharmacyInventory inventory = inventory(20);
        PharmacyInventoryBatch batch = batch(inventory, 20, true, LocalDate.now().plusMonths(6));
        PrescriptionReviewSnapshot snapshot = snapshot(prescription, "WARNING", false);
        when(snapshotRepository.findWithPrescriptionById(99L)).thenReturn(Optional.of(snapshot));
        when(prescriptionRepository.findWithItemsById(10L)).thenReturn(Optional.of(prescription));
        when(inventoryRepository.findByDrugNameAndSpecification("阿莫西林", "0.25g"))
                .thenReturn(Optional.of(inventory));
        when(batchRepository.findByInventoryIdOrderByExpireDateAscIdAsc(20L)).thenReturn(List.of(batch));

        assertThatThrownBy(() -> service.acknowledgeForDispense(pharmacist, 99L, 10L, false, ""))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("请先确认已阅读");

        assertThatThrownBy(() -> service.acknowledgeForDispense(pharmacist, 99L, 10L, true, ""))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("请填写药师处理说明");
    }

    @Test
    void acknowledgedWarningCanBeDispensed() {
        Prescription prescription = prescription(false);
        PharmacyInventory inventory = inventory(20);
        PharmacyInventoryBatch batch = batch(inventory, 20, true, LocalDate.now().plusMonths(6));
        PrescriptionReviewSnapshot snapshot = snapshot(prescription, "WARNING", false);
        when(snapshotRepository.findWithPrescriptionById(99L)).thenReturn(Optional.of(snapshot));
        when(prescriptionRepository.findWithItemsById(10L)).thenReturn(Optional.of(prescription));
        when(inventoryRepository.findByDrugNameAndSpecification("阿莫西林", "0.25g"))
                .thenReturn(Optional.of(inventory));
        when(batchRepository.findByInventoryIdOrderByExpireDateAscIdAsc(20L)).thenReturn(List.of(batch));
        when(snapshotRepository.save(snapshot)).thenReturn(snapshot);

        PrescriptionReviewSnapshot result = service.acknowledgeForDispense(pharmacist, 99L, 10L, true, "已核对，按医嘱发药");

        assertThat(result.getAcknowledged()).isTrue();
        assertThat(result.getAcknowledgedBy()).isEqualTo(7L);
        assertThat(result.getReviewNote()).isEqualTo("已核对，按医嘱发药");
    }

    private Prescription prescription(boolean structured) {
        Patient patient = new Patient("review-patient", "hash", "复核患者", "13900000000");
        ReflectionTestUtils.setField(patient, "id", 1L);
        Prescription prescription = new Prescription(patient, null, null, null,
                "RX202609260001", "上呼吸道感染", structured ? "低风险" : "中风险",
                structured ? "审核通过" : "历史审核摘要", structured ? "可发药" : "请药师复核历史摘要",
                "PENDING_DISPENSE", LocalDateTime.now());
        ReflectionTestUtils.setField(prescription, "id", 10L);
        if (structured) {
            prescription.setReviewDetails("[]", "[]", true, false);
        }
        prescription.addItem(new PrescriptionItem("阿莫西林", "0.25g", "0.5g", "每日三次", "口服", "2", ""));
        return prescription;
    }

    private PharmacyInventory inventory(int stock) {
        PharmacyInventory inventory = new PharmacyInventory("阿莫西林", "0.25g", stock, 5);
        ReflectionTestUtils.setField(inventory, "id", 20L);
        return inventory;
    }

    private PharmacyInventoryBatch batch(PharmacyInventory inventory, int minUnitQuantity, boolean enabled, LocalDate expireDate) {
        PharmacyInventoryBatch batch = new PharmacyInventoryBatch(inventory, "BATCH-001", "测试厂家",
                LocalDate.now().minusMonths(1), expireDate, "盒", "粒", 1, minUnitQuantity, "A01", enabled);
        ReflectionTestUtils.setField(batch, "id", 30L);
        return batch;
    }

    private PrescriptionReviewSnapshot snapshot(Prescription prescription, String status, boolean hardBlocked) {
        PrescriptionReviewSnapshot snapshot = new PrescriptionReviewSnapshot(prescription,
                PharmacyReviewService.STAGE_PHARMACY,
                prescription.getReviewModelUsed() == null && prescription.getReviewMockUsed() == null
                        ? "LEGACY_SUMMARY" : "STRUCTURED_OUTPATIENT_REVIEW",
                prescription.getReviewRiskLevel(),
                prescription.getReviewResult(),
                prescription.getReviewSuggestion(),
                prescription.getReviewInteractionsJson(),
                prescription.getReviewAllergyRisksJson(),
                "[]",
                "{}",
                status,
                hardBlocked);
        ReflectionTestUtils.setField(snapshot, "id", 99L);
        return snapshot;
    }
}
