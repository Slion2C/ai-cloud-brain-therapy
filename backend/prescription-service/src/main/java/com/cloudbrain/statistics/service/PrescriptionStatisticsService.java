package com.cloudbrain.statistics.service;

import com.cloudbrain.pharmacy.domain.PharmacyInventoryBatch;
import com.cloudbrain.pharmacy.repository.PharmacyInventoryBatchRepository;
import com.cloudbrain.pharmacy.repository.PharmacyInventoryRepository;
import com.cloudbrain.pharmacy.repository.PharmacyTransactionRepository;
import com.cloudbrain.common.internal.client.ChartResponse;
import com.cloudbrain.common.internal.client.ChartResponse.ChartSeries;
import com.cloudbrain.prescription.domain.Prescription;
import com.cloudbrain.prescription.domain.PrescriptionItem;
import com.cloudbrain.prescription.repository.PrescriptionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class PrescriptionStatisticsService {

    private final PrescriptionRepository prescriptionRepository;
    private final PharmacyTransactionRepository transactionRepository;
    private final PharmacyInventoryRepository inventoryRepository;
    private final PharmacyInventoryBatchRepository batchRepository;

    public PrescriptionStatisticsService(PrescriptionRepository prescriptionRepository,
                                         PharmacyTransactionRepository transactionRepository,
                                         PharmacyInventoryRepository inventoryRepository,
                                         PharmacyInventoryBatchRepository batchRepository) {
        this.prescriptionRepository = prescriptionRepository;
        this.transactionRepository = transactionRepository;
        this.inventoryRepository = inventoryRepository;
        this.batchRepository = batchRepository;
    }

    public OverviewStatistics overview(LocalDate startDate, LocalDate endDate, Long departmentId, Long doctorId) {
        List<Prescription> prescriptions = filteredPrescriptions(startDate, endDate, departmentId, doctorId);
        long prescriptionCount = prescriptions.size();
        long highRiskCount = prescriptions.stream().filter(this::highRisk).count();
        long dispenseCount = filteredTransactionCount(startDate, endDate, "DISPENSE");
        return new OverviewStatistics(prescriptionCount, dispenseCount, highRiskCount);
    }

    public PrescriptionStatistics prescriptions(LocalDate startDate, LocalDate endDate, Long departmentId,
                                                Long doctorId) {
        List<Prescription> prescriptions = filteredPrescriptions(startDate, endDate, departmentId, doctorId);
        long approved = prescriptions.stream().filter(item -> java.util.Set.of("APPROVED", "PENDING_DISPENSE", "DISPENSED", "RETURNED", "RETURNED_PARTIAL").contains(item.getStatus() == null ? "" : item.getStatus())).count();
        long rejected = prescriptions.stream().filter(this::rejected).count();
        long highRisk = prescriptions.stream().filter(this::highRisk).count();
        List<TopDrugStatistics> topDrugs = prescriptions.stream()
                .flatMap(prescription -> prescription.getItems().stream())
                .collect(Collectors.groupingBy(PrescriptionItem::getDrugName, LinkedHashMap::new, Collectors.toList()))
                .entrySet()
                .stream()
                .map(entry -> new TopDrugStatistics(null, entry.getKey(), entry.getValue().size(),
                        entry.getValue().stream().findFirst().map(PrescriptionItem::getQuantity).orElse("次")))
                .sorted(Comparator.comparingLong(TopDrugStatistics::quantity).reversed())
                .limit(10)
                .toList();
        return new PrescriptionStatistics(prescriptions.size(), approved, rejected, highRisk, topDrugs);
    }

    public PharmacyStatistics pharmacy(LocalDate startDate, LocalDate endDate) {
        long dispense = filteredTransactionCount(startDate, endDate, "DISPENSE");
        long returns = filteredTransactionCount(startDate, endDate, "RETURN");
        long warnings = inventoryRepository.findAll().stream()
                .filter(inventory -> inventory.getStockQuantity() <= inventory.getWarningThreshold())
                .count();
        LocalDate today = LocalDate.now();
        long nearExpire = batchRepository.findAll().stream()
                .filter(batch -> "NEAR_EXPIRE".equals(batch.expireStatus(today)))
                .count();
        long expired = batchRepository.findAll().stream()
                .filter(batch -> "EXPIRED".equals(batch.expireStatus(today)))
                .count();
        return new PharmacyStatistics(dispense, returns, warnings, nearExpire, expired);
    }

    public DoctorPrescriptionStatistics doctors(LocalDate startDate, LocalDate endDate, Long departmentId,
                                                Long doctorId) {
        List<DoctorPrescriptionStatisticsItem> items = filteredPrescriptions(startDate, endDate, departmentId, doctorId)
                .stream()
                .filter(prescription -> prescription.getDoctor() != null)
                .collect(Collectors.groupingBy(prescription -> prescription.getDoctor().getId(), LinkedHashMap::new,
                        Collectors.toList()))
                .values()
                .stream()
                .map(group -> {
                    Prescription first = group.get(0);
                    return new DoctorPrescriptionStatisticsItem(first.getDoctor().getId(), group.size(),
                            group.stream().filter(this::highRisk).count());
                })
                .toList();
        return new DoctorPrescriptionStatistics(items);
    }

    public ChartResponse prescriptionRiskChart(LocalDate startDate, LocalDate endDate, Long departmentId,
                                               Long doctorId) {
        List<Prescription> prescriptions = filteredPrescriptions(startDate, endDate, departmentId, doctorId);
        long high = prescriptions.stream().filter(this::highRisk).count();
        long medium = prescriptions.stream()
                .filter(prescription -> !highRisk(prescription) && riskContains(prescription, "MEDIUM", "中"))
                .count();
        long low = prescriptions.stream().filter(p -> !highRisk(p) && !riskContains(p, "MEDIUM", "中") && riskContains(p, "LOW", "低")).count();
        long unknown = prescriptions.size() - high - medium - low;
        List<String> labels = prescriptions.isEmpty()
                ? List.of()
                : List.of("低风险", "中风险", "高风险", "未评估 / 未分类");
        List<ChartSeries> series = prescriptions.isEmpty()
                ? List.of()
                : List.of(new ChartSeries("处方数量", List.of(low, medium, high, unknown)));
        return new ChartResponse("处方风险分布", "PIE", "张", labels, series);
    }

    private List<Prescription> filteredPrescriptions(LocalDate startDate, LocalDate endDate, Long departmentId,
                                                     Long doctorId) {
        LocalDateTime start = (startDate == null ? LocalDate.now().minusDays(30) : startDate).atStartOfDay();
        LocalDateTime end = (endDate == null ? LocalDate.now() : endDate).atTime(LocalTime.MAX);
        return prescriptionRepository.findAll().stream()
                .filter(prescription -> prescription.getCreatedAt() != null)
                .filter(prescription -> !prescription.getCreatedAt().isBefore(start))
                .filter(prescription -> !prescription.getCreatedAt().isAfter(end))
                .filter(prescription -> departmentId == null
                        || prescription.getDepartment() != null
                        && prescription.getDepartment().getId().equals(departmentId))
                .filter(prescription -> doctorId == null
                        || prescription.getDoctor() != null
                        && prescription.getDoctor().getId().equals(doctorId))
                .toList();
    }

    private long filteredTransactionCount(LocalDate startDate, LocalDate endDate, String type) {
        LocalDateTime start = (startDate == null ? LocalDate.now().minusDays(30) : startDate).atStartOfDay();
        LocalDateTime end = (endDate == null ? LocalDate.now() : endDate).atTime(LocalTime.MAX);
        return transactionRepository.findAll().stream()
                .filter(transaction -> type.equals(transaction.getTransactionType()))
                .filter(transaction -> !transaction.getCreatedAt().isBefore(start))
                .filter(transaction -> !transaction.getCreatedAt().isAfter(end))
                .count();
    }

    private boolean highRisk(Prescription prescription) {
        return riskContains(prescription, "HIGH", "高");
    }

    private boolean riskContains(Prescription prescription, String code, String text) {
        String risk = prescription.getReviewRiskLevel();
        return risk != null && (risk.contains(code) || risk.contains(text));
    }

    private boolean rejected(Prescription prescription) {
        String status = prescription.getStatus();
        return "REJECTED".equals(status) || "BLOCKED".equals(status);
    }

    public record OverviewStatistics(long prescriptionCount, long pharmacyDispenseCount, long highRiskCount) {
    }

    public record PrescriptionStatistics(long prescriptionCount, long approvedCount, long rejectedCount,
                                         long highRiskCount, List<TopDrugStatistics> topDrugs) {
    }

    public record TopDrugStatistics(Long drugId, String drugName, long quantity, String unit) {
    }

    public record PharmacyStatistics(long dispenseCount, long returnCount, long inventoryWarningCount,
                                     long nearExpireBatchCount, long expiredBatchCount) {
    }

    public record DoctorPrescriptionStatistics(List<DoctorPrescriptionStatisticsItem> items) {
    }

    public record DoctorPrescriptionStatisticsItem(Long doctorId, long prescriptionCount,
                                                   long highRiskPrescriptionCount) {
    }
}
