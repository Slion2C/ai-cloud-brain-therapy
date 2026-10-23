package com.cloudbrain.common.internal.client;

import com.cloudbrain.common.Result;
import com.cloudbrain.common.internal.InternalRestClientFactory;
import com.cloudbrain.common.internal.InternalServiceEndpointsProperties;
import org.springframework.core.ParameterizedTypeReference;

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public class PrescriptionInternalClient extends AbstractInternalClient {

    public PrescriptionInternalClient(InternalRestClientFactory restClientFactory,
                                      InternalServiceEndpointsProperties endpoints) {
        super(restClientFactory, endpoints.baseUrl("prescription-service"));
    }

    public List<PrescriptionSummary> recentPrescriptions(Long patientId, int limit) {
        return get("/internal/prescriptions/patients/" + patientId + "/recent?limit=" + limit,
                new ParameterizedTypeReference<Result<List<PrescriptionSummary>>>() {});
    }

    public PrescriptionDetail prescriptionDetail(Long prescriptionId) {
        return get("/internal/prescriptions/" + prescriptionId + "/detail",
                new ParameterizedTypeReference<Result<PrescriptionDetail>>() {});
    }

    public PrescriptionStatus registrationPrescriptionStatus(Long registrationId) {
        return get("/internal/prescriptions/registrations/" + registrationId + "/status",
                new ParameterizedTypeReference<Result<PrescriptionStatus>>() {});
    }

    public List<PrescriptionTaskSummary> pendingDispensePrescriptions(int limit) {
        return get("/internal/prescriptions/pending-dispense?limit=" + limit,
                new ParameterizedTypeReference<Result<List<PrescriptionTaskSummary>>>() {});
    }

    public PharmacyInventoryStats pharmacyInventoryStats() {
        return get("/internal/prescriptions/pharmacy/inventory-stats",
                new ParameterizedTypeReference<Result<PharmacyInventoryStats>>() {});
    }

    public Map<String, Object> adminInventoryBatches(String keyword, Long drugId, String expireStatus,
                                                     Boolean enabled, Integer page, Integer pageSize) {
        String uri = "/internal/admin/pharmacy/inventory/batches?keyword=" + encode(keyword)
                + "&drugId=" + (drugId == null ? "" : drugId)
                + "&expireStatus=" + encode(expireStatus)
                + "&enabled=" + (enabled == null ? "" : enabled)
                + "&page=" + (page == null ? 1 : page) + "&pageSize=" + (pageSize == null ? 50 : pageSize);
        return get(uri, new ParameterizedTypeReference<Result<Map<String, Object>>>() {});
    }

    public List<Map<String, Object>> adminInventoryList() {
        return get("/internal/admin/pharmacy/inventory/list",
                new ParameterizedTypeReference<Result<List<Map<String, Object>>>>() {});
    }

    public List<Map<String, Object>> adminTransactions(String type) {
        return get("/internal/admin/pharmacy/transactions?type=" + encode(type),
                new ParameterizedTypeReference<Result<List<Map<String, Object>>>>() {});
    }

    public List<Map<String, Object>> adminReturnQueue(String keyword) {
        return get("/internal/admin/pharmacy/return?keyword=" + encode(keyword),
                new ParameterizedTypeReference<Result<List<Map<String, Object>>>>() {});
    }

    public Map<String, Object> adminSaveBatch(Map<String, Object> request) {
        return post("/internal/admin/pharmacy/inventory/batch/save", request,
                new ParameterizedTypeReference<Result<Map<String, Object>>>() {});
    }

    public Map<String, Object> adminBatchStatus(Map<String, Object> request) {
        return post("/internal/admin/pharmacy/inventory/batch/status", request,
                new ParameterizedTypeReference<Result<Map<String, Object>>>() {});
    }

    public Map<String, Object> adminAdjustBatch(Map<String, Object> request) {
        return post("/internal/admin/pharmacy/inventory/batch/adjust", request,
                new ParameterizedTypeReference<Result<Map<String, Object>>>() {});
    }

    public Map<String, Object> adminUpdateInventory(Map<String, Object> request) {
        return post("/internal/admin/pharmacy/inventory/update", request,
                new ParameterizedTypeReference<Result<Map<String, Object>>>() {});
    }

    public Map<String, Object> adminConfirmDispense(Long prescriptionId, Map<String, Object> request) {
        return post("/internal/admin/pharmacy/dispense/" + prescriptionId + "/confirm", request,
                new ParameterizedTypeReference<Result<Map<String, Object>>>() {});
    }

    public Map<String, Object> adminConfirmReturn(Long prescriptionId, Map<String, Object> request) {
        return post("/internal/admin/pharmacy/return/" + prescriptionId + "/confirm", request,
                new ParameterizedTypeReference<Result<Map<String, Object>>>() {});
    }

    public List<Map<String, Object>> adminDispenseList(String keyword) {
        String suffix = keyword == null || keyword.isBlank() ? "" : "?keyword=" + encode(keyword);
        return get("/internal/admin/pharmacy/dispense" + suffix,
                new ParameterizedTypeReference<Result<List<Map<String, Object>>>>() {});
    }


    public List<DrugSummary> adminDrugs() {
        return get("/internal/admin/drugs", new ParameterizedTypeReference<Result<List<DrugSummary>>>() {});
    }

    public DrugSummary adminSaveDrug(DrugSaveRequest request) {
        return post("/internal/admin/drugs/save", request,
                new ParameterizedTypeReference<Result<DrugSummary>>() {});
    }

    public DrugSummary adminUpdateDrugStatus(DrugStatusRequest request) {
        return post("/internal/admin/drugs/status", request,
                new ParameterizedTypeReference<Result<DrugSummary>>() {});
    }

    public PrescriptionOverviewStatistics adminStatisticsOverview(LocalDate startDate, LocalDate endDate,
                                                                  Long departmentId, Long doctorId) {
        return get(statisticsUri("/internal/admin/statistics/overview", startDate, endDate, departmentId, doctorId),
                new ParameterizedTypeReference<Result<PrescriptionOverviewStatistics>>() {});
    }

    public PrescriptionStatistics adminPrescriptionStatistics(LocalDate startDate, LocalDate endDate,
                                                              Long departmentId, Long doctorId) {
        return get(statisticsUri("/internal/admin/statistics/prescriptions", startDate, endDate, departmentId, doctorId),
                new ParameterizedTypeReference<Result<PrescriptionStatistics>>() {});
    }

    public PharmacyStatistics adminPharmacyStatistics(LocalDate startDate, LocalDate endDate,
                                                      Long departmentId, Long doctorId) {
        return get(statisticsUri("/internal/admin/statistics/pharmacy", startDate, endDate, departmentId, doctorId),
                new ParameterizedTypeReference<Result<PharmacyStatistics>>() {});
    }

    public DoctorPrescriptionStatistics adminDoctorPrescriptionStatistics(LocalDate startDate, LocalDate endDate,
                                                                          Long departmentId, Long doctorId) {
        return get(statisticsUri("/internal/admin/statistics/doctors", startDate, endDate, departmentId, doctorId),
                new ParameterizedTypeReference<Result<DoctorPrescriptionStatistics>>() {});
    }

    public ChartResponse adminPrescriptionRiskChart(LocalDate startDate, LocalDate endDate,
                                                    Long departmentId, Long doctorId) {
        return get(statisticsUri("/internal/admin/statistics/charts/prescription-risk", startDate, endDate,
                        departmentId, doctorId),
                new ParameterizedTypeReference<Result<ChartResponse>>() {});
    }

    private String statisticsUri(String path, LocalDate startDate, LocalDate endDate, Long departmentId, Long doctorId) {
        return path + "?startDate=" + (startDate == null ? "" : startDate)
                + "&endDate=" + (endDate == null ? "" : endDate)
                + "&departmentId=" + (departmentId == null ? "" : departmentId)
                + "&doctorId=" + (doctorId == null ? "" : doctorId);
    }

    public record PrescriptionSummary(Long prescriptionId, Long patientId, Long registrationId,
                                      String prescriptionNo, String diagnosis, String doctorName,
                                      String drugSummary, String status,
                                      String reviewRiskLevel, LocalDateTime createdAt) {
    }

    public record PrescriptionDetailItem(Long itemId, String drugName, String specification,
                                          String dosage, String frequency, String usageMethod,
                                          String quantity, String notes) {
    }

    public record PrescriptionDetail(Long prescriptionId, String prescriptionNo, String diagnosis,
                                      String reviewRiskLevel, String reviewResult, String reviewSuggestion,
                                      String status, String statusLabel,
                                      Long departmentId, String departmentName,
                                      Long doctorId, String doctorName, String doctorTitle,
                                      LocalDateTime createdAt,
                                      List<PrescriptionDetailItem> items) {
    }

    public record PrescriptionStatus(Long registrationId, boolean hasPrescription, Long currentPrescriptionId,
                                     String status) {
    }

    public record PrescriptionTaskSummary(Long prescriptionId, Long patientId, String patientName,
                                          String prescriptionNo, String diagnosis, String status,
                                          String firstDrugName, String firstDrugSpecification,
                                          LocalDateTime createdAt) {
    }

    public record PharmacyInventoryStats(long lowStockCount) {
    }

    public record DrugSummary(Long drugId, String drugName, String specification, Integer stockQuantity,
                              Integer warningThreshold, Boolean enabled) {
    }

    public record DrugSaveRequest(Long drugId, String drugName, String specification,
                                  Integer stockQuantity, Integer warningThreshold) {
    }

    public record DrugStatusRequest(Long drugId, Boolean enabled) {
    }

    public record PrescriptionOverviewStatistics(long prescriptionCount, long pharmacyDispenseCount,
                                                 long highRiskCount) {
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
