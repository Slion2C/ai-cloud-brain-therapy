package com.cloudbrain.common.internal.client;

import com.cloudbrain.common.Result;
import com.cloudbrain.common.internal.InternalRestClientFactory;
import com.cloudbrain.common.internal.InternalServiceEndpointsProperties;
import org.springframework.core.ParameterizedTypeReference;

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.List;

public class InspectionInternalClient extends AbstractInternalClient {

    public InspectionInternalClient(InternalRestClientFactory restClientFactory,
                                    InternalServiceEndpointsProperties endpoints) {
        super(restClientFactory, endpoints.baseUrl("inspection-service"));
    }

    public List<ClinicalResultSummary> recentClinicalResults(Long patientId, int limit) {
        return get("/internal/clinical-results/patients/" + patientId + "/recent?limit=" + limit,
                new ParameterizedTypeReference<Result<List<ClinicalResultSummary>>>() {});
    }

    public List<OrderSummary> patientExamOrders(Long patientId) {
        return get("/internal/exam-orders/patients/" + patientId,
                new ParameterizedTypeReference<Result<List<OrderSummary>>>() {});
    }

    public List<OrderSummary> patientLabOrders(Long patientId) {
        return get("/internal/lab-orders/patients/" + patientId,
                new ParameterizedTypeReference<Result<List<OrderSummary>>>() {});
    }

    public List<OrderSummary> activeExamOrders(int limit) {
        return get("/internal/exam-orders/active?limit=" + limit,
                new ParameterizedTypeReference<Result<List<OrderSummary>>>() {});
    }

    public List<OrderSummary> activeLabOrders(int limit) {
        return get("/internal/lab-orders/active?limit=" + limit,
                new ParameterizedTypeReference<Result<List<OrderSummary>>>() {});
    }

    public List<OrderSummary> adminInspectionOrders(String status, int limit) {
        return get("/internal/admin/inspection/orders?status=" + encode(status) + "&limit=" + limit,
                new ParameterizedTypeReference<Result<List<OrderSummary>>>() {});
    }

    public List<java.util.Map<String, Object>> adminAttachments(int limit) {
        return get("/internal/admin/inspection/attachments?limit=" + limit,
                new ParameterizedTypeReference<Result<List<java.util.Map<String, Object>>>>() {});
    }

    public List<ExamItemSummary> adminExamItems() {
        return get("/internal/admin/exam-items",
                new ParameterizedTypeReference<Result<List<ExamItemSummary>>>() {});
    }

    public List<LabItemSummary> adminLabItems() {
        return get("/internal/admin/lab-items",
                new ParameterizedTypeReference<Result<List<LabItemSummary>>>() {});
    }

    public List<DeviceCategorySummary> adminDeviceCategories(Boolean enabled) {
        String uri = "/internal/admin/devices/categories";
        if (enabled != null) {
            uri += "?enabled=" + enabled;
        }
        return get(uri, new ParameterizedTypeReference<Result<List<DeviceCategorySummary>>>() {});
    }

    public DeviceCategorySaveResponse adminSaveDeviceCategory(DeviceCategorySaveRequest request) {
        return post("/internal/admin/devices/category/save", request,
                new ParameterizedTypeReference<Result<DeviceCategorySaveResponse>>() {});
    }

    public DeviceCategoryStatusResponse adminUpdateDeviceCategoryStatus(DeviceCategoryStatusRequest request) {
        return post("/internal/admin/devices/category/status", request,
                new ParameterizedTypeReference<Result<DeviceCategoryStatusResponse>>() {});
    }

    public DevicePageResponse adminDevices(String keyword, Long categoryId, Long departmentId, String status,
                                           String groupCode, Integer page, Integer pageSize) {
        String uri = "/internal/admin/devices?keyword=" + encode(keyword)
                + "&categoryId=" + (categoryId == null ? "" : categoryId)
                + "&departmentId=" + (departmentId == null ? "" : departmentId)
                + (status == null ? "" : "&status=" + encode(status))
                + (groupCode == null ? "" : "&groupCode=" + encode(groupCode))
                + "&page=" + (page == null ? "" : page)
                + "&pageSize=" + (pageSize == null ? "" : pageSize);
        return get(uri, new ParameterizedTypeReference<Result<DevicePageResponse>>() {});
    }

    public List<DeviceGroupSummary> adminDeviceGroups(String kind) {
        String uri = "/internal/admin/devices/groups" + (kind == null ? "" : "?kind=" + encode(kind));
        return get(uri, new ParameterizedTypeReference<Result<List<DeviceGroupSummary>>>() {});
    }

    public DeviceDetailResponse adminDevice(Long deviceId) {
        return get("/internal/admin/devices/" + deviceId,
                new ParameterizedTypeReference<Result<DeviceDetailResponse>>() {});
    }

    public DeviceSaveResponse adminSaveDevice(DeviceSaveRequest request) {
        return post("/internal/admin/devices/save", request,
                new ParameterizedTypeReference<Result<DeviceSaveResponse>>() {});
    }

    public DeviceStatusResponse adminUpdateDeviceStatus(DeviceStatusRequest request) {
        return post("/internal/admin/devices/status", request,
                new ParameterizedTypeReference<Result<DeviceStatusResponse>>() {});
    }

    public MaintenanceListResponse adminMaintenanceList(Long deviceId) {
        String uri = "/internal/admin/devices/maintenance/list?deviceId=" + (deviceId == null ? "" : deviceId);
        return get(uri,
                new ParameterizedTypeReference<Result<MaintenanceListResponse>>() {});
    }

    public MaintenanceSaveResponse adminSaveDeviceMaintenance(MaintenanceSaveRequest request) {
        return post("/internal/admin/devices/maintenance/save", request,
                new ParameterizedTypeReference<Result<MaintenanceSaveResponse>>() {});
    }

    public UsageRecordPageResponse adminDeviceUsageRecords(Long deviceId, LocalDate startDate, LocalDate endDate,
                                                           String patientName, Integer page, Integer pageSize) {
        String uri = "/internal/admin/devices/usage-records?deviceId=" + (deviceId == null ? "" : deviceId)
                + "&startDate=" + (startDate == null ? "" : startDate)
                + "&endDate=" + (endDate == null ? "" : endDate)
                + "&patientName=" + encode(patientName)
                + "&page=" + (page == null ? "" : page)
                + "&pageSize=" + (pageSize == null ? "" : pageSize);
        return get(uri, new ParameterizedTypeReference<Result<UsageRecordPageResponse>>() {});
    }

    public DeviceStatisticsResponse adminDeviceStatistics(LocalDate startDate, LocalDate endDate,
                                                          Long departmentId, Long categoryId) {
        String uri = "/internal/admin/devices/statistics?startDate=" + (startDate == null ? "" : startDate)
                + "&endDate=" + (endDate == null ? "" : endDate)
                + "&departmentId=" + (departmentId == null ? "" : departmentId)
                + "&categoryId=" + (categoryId == null ? "" : categoryId);
        return get(uri, new ParameterizedTypeReference<Result<DeviceStatisticsResponse>>() {});
    }

    public InspectionOverviewStatistics adminStatisticsOverview(LocalDate startDate, LocalDate endDate,
                                                                Long departmentId, Long doctorId) {
        return get(statisticsUri("/internal/admin/statistics/overview", startDate, endDate, departmentId, doctorId),
                new ParameterizedTypeReference<Result<InspectionOverviewStatistics>>() {});
    }

    public InspectionStatistics adminInspectionStatistics(LocalDate startDate, LocalDate endDate,
                                                          Long departmentId, Long doctorId) {
        return get(statisticsUri("/internal/admin/statistics/inspection", startDate, endDate, departmentId, doctorId),
                new ParameterizedTypeReference<Result<InspectionStatistics>>() {});
    }

    public DeviceSimpleStatistics adminDeviceSimpleStatistics(LocalDate startDate, LocalDate endDate,
                                                              Long departmentId, Long doctorId) {
        return get(statisticsUri("/internal/admin/statistics/devices", startDate, endDate, departmentId, doctorId),
                new ParameterizedTypeReference<Result<DeviceSimpleStatistics>>() {});
    }

    public ChartResponse adminDeviceUsageChart(LocalDate startDate, LocalDate endDate,
                                               Long departmentId, Long categoryId) {
        String uri = "/internal/admin/statistics/charts/device-usage?startDate=" + (startDate == null ? "" : startDate)
                + "&endDate=" + (endDate == null ? "" : endDate)
                + "&departmentId=" + (departmentId == null ? "" : departmentId)
                + "&categoryId=" + (categoryId == null ? "" : categoryId);
        return get(uri, new ParameterizedTypeReference<Result<ChartResponse>>() {});
    }

    public TrainingOverview adminTrainingOverview() {
        return get("/internal/admin/training/overview", new ParameterizedTypeReference<Result<TrainingOverview>>() {});
    }

    public List<TrainingCaseSummary> adminTrainingCases() {
        return get("/internal/admin/training/cases", new ParameterizedTypeReference<Result<List<TrainingCaseSummary>>>() {});
    }

    public TrainingCaseSummary adminRetireTrainingCase(Long caseId) {
        return post("/internal/admin/training/cases/" + caseId + "/retire", null,
                new ParameterizedTypeReference<Result<TrainingCaseSummary>>() {});
    }

    public List<TrainingInviteSummary> adminTrainingInvites() {
        return get("/internal/admin/training/invites", new ParameterizedTypeReference<Result<List<TrainingInviteSummary>>>() {});
    }

    public TrainingInviteSummary adminCreateTrainingInvite(Long adminId, TrainingInviteCreateRequest request) {
        return post("/internal/admin/training/invites?adminId=" + adminId, request,
                new ParameterizedTypeReference<Result<TrainingInviteSummary>>() {});
    }

    public TrainingInviteSummary adminUpdateTrainingInvite(Long inviteId, TrainingInviteUpdateRequest request) {
        return put("/internal/admin/training/invites/" + inviteId, request,
                new ParameterizedTypeReference<Result<TrainingInviteSummary>>() {});
    }

    public String adminTrainingExportCsv() {
        return get("/internal/admin/training/export.csv", new ParameterizedTypeReference<Result<String>>() {});
    }

    private String statisticsUri(String path, LocalDate startDate, LocalDate endDate, Long departmentId, Long doctorId) {
        return path + "?startDate=" + (startDate == null ? "" : startDate)
                + "&endDate=" + (endDate == null ? "" : endDate)
                + "&departmentId=" + (departmentId == null ? "" : departmentId)
                + "&doctorId=" + (doctorId == null ? "" : doctorId);
    }

    public record TrainingOverview(java.util.Map<String, Long> casesByStatus, java.util.Map<String, Long> casesByType,
                                   long draftsAwaitingPrivacy, long students, long enabledStudents, long attemptsStarted,
                                   long attemptsSubmitted, long submittedLast7Days, long activeInvites, long aiCallsLast7Days) {
    }

    public record TrainingCaseSummary(Long id, String caseCode, String title, String caseType, String category,
                                      String provenanceType, String status, Long createdBy, String createdByName,
                                      LocalDateTime publishedAt, Long privacyConfirmedBy, String privacyConfirmedByName,
                                      LocalDateTime privacyConfirmedAt, long startedCount, long submittedCount,
                                      LocalDateTime updatedAt) {
    }

    public record TrainingInviteSummary(Long id, String label, int maxUses, int usedCount, LocalDateTime expiresAt,
                                        boolean enabled, LocalDateTime createdAt, String code, String creatorType) {
    }

    public record TrainingInviteCreateRequest(String label, Integer maxUses, String expiresAt) {
    }

    public record TrainingInviteUpdateRequest(String label, Integer maxUses, String expiresAt, Boolean enabled) {
    }

    public record ClinicalResultSummary(String resultType, Long resultId, Long patientId, Long registrationId,
                                        String itemName, String summary, String abnormalFlags,
                                        String doctorInterpretation, String aiInterpretation,
                                        LocalDateTime resultTime) {
        public boolean abnormal() {
            return abnormalFlags != null && !abnormalFlags.isBlank();
        }
    }

    public record OrderSummary(Long orderId, String orderNo, Long patientId, String patientName,
                               String itemName, String departmentName, String status,
                               LocalDateTime createdAt, LocalDateTime completedAt,
                               boolean abnormal) {
    }

    public record ExamItemSummary(Long examItemId, String name, String category, String description,
                                  String bodyPart, String price, Boolean enabled) {
    }

    public record LabItemSummary(Long labItemId, String name, String category, String description,
                                 String sampleType, String price, Boolean enabled) {
    }

    public record DeviceCategorySummary(Long categoryId, String categoryName, String categoryCode, Boolean enabled,
                                        long deviceCount, String remark) {
    }

    public record DeviceCategorySaveRequest(Long categoryId, String categoryName, String categoryCode,
                                            Boolean enabled, String remark) {
    }

    public record DeviceCategorySaveResponse(Long categoryId, String categoryName, String categoryCode,
                                             Boolean enabled, LocalDateTime updatedAt) {
    }

    public record DeviceCategoryStatusRequest(Long categoryId, Boolean enabled, String remark) {
    }

    public record DeviceCategoryStatusResponse(Long categoryId, Boolean enabled, LocalDateTime updatedAt) {
    }

    public record DevicePageResponse(int total, List<DeviceSummary> items) {
    }

    public record DeviceGroupSummary(String groupCode, String groupName, String resourceKind, int requiredDeviceCount,
                                     long totalCount, long availableCount, long busyCount, long unavailableCount) {
    }

    public record DeviceSummary(Long deviceId, String deviceCode, String deviceName, String groupCode, String groupName, Long categoryId,
                                String categoryName, Long departmentId, String departmentName, String manufacturer,
                                String model, String location, String status, LocalDate purchaseDate,
                                LocalDateTime lastMaintenanceAt, long usageCount, long maintenanceCount,
                                long abnormalCount) {
    }

    public record DeviceDetailResponse(Long deviceId, String deviceCode, String deviceName, String groupCode, String groupName, Long categoryId,
                                       String categoryName, Long departmentId, String departmentName,
                                       String manufacturer, String model, String location, String status,
                                       LocalDate purchaseDate, LocalDateTime lastMaintenanceAt, long usageCount,
                                       long maintenanceCount, long abnormalCount, String remark,
                                       LocalDateTime createdAt, LocalDateTime updatedAt) {
    }

    public record DeviceSaveRequest(Long deviceId, String deviceCode, String deviceName, String groupCode, Long categoryId,
                                    Long departmentId, String manufacturer, String model, String location,
                                    String status, LocalDate purchaseDate, String remark) {
    }

    public record DeviceSaveResponse(Long deviceId, String deviceCode, String deviceName, String categoryName,
                                     String departmentName, String status, LocalDateTime updatedAt) {
    }

    public record DeviceStatusRequest(Long deviceId, String status, String remark) {
    }

    public record DeviceStatusResponse(Long deviceId, String status, LocalDateTime updatedAt) {
    }

    public record MaintenanceSaveRequest(Long maintenanceId, Long deviceId, String maintenanceType,
                                         String description, String result, String operatorName,
                                         LocalDateTime maintenanceTime, LocalDate nextMaintenanceDate,
                                         String remark) {
    }

    public record MaintenanceSaveResponse(Long maintenanceId, Long deviceId, String deviceName,
                                          String maintenanceType, String result, LocalDateTime maintenanceTime,
                                          String deviceStatus) {
    }

    public record MaintenanceListResponse(List<MaintenanceItemResponse> items) {
    }

    public record MaintenanceItemResponse(Long maintenanceId, Long deviceId, String deviceName,
                                          String maintenanceType, String description, String result,
                                          String operatorName, LocalDateTime maintenanceTime,
                                          LocalDate nextMaintenanceDate, String remark, String deviceStatus) {
    }

    public record UsageRecordPageResponse(int total, List<UsageRecordSummary> items) {
    }

    public record UsageRecordSummary(Long usageId, Long deviceId, String deviceName, Long examOrderId,
                                     String examOrderNo, String patientName, String doctorName,
                                     LocalDateTime usedAt, String resultStatus, String source, Long doctorId, Long operatorAccountId,
                                      String operatorName, Long completedByAccountId, String completedByName,
                                      LocalDateTime completedAt, Long duration) {
    }

    public record DeviceStatisticsResponse(long totalDevices, long usageCount, long enabledDevices, long maintenanceDevices,
                                           long abnormalDevices, double usageRate, long maintenanceCount,
                                           long abnormalCount, List<TopDeviceSummary> topDevices) {
    }

    public record TopDeviceSummary(Long deviceId, String deviceName, long usageCount) {
    }

    public record InspectionOverviewStatistics(long examOrderCount, long labOrderCount) {
    }

    public record InspectionStatistics(long examOrderCount, long examCompletedCount, long labOrderCount,
                                       long labCompletedCount, long abnormalResultCount, double completionRate) {
    }

    public record DeviceSimpleStatistics(long totalDevices, long usageCount, long maintenanceCount,
                                         long abnormalCount, double usageRate) {
    }
}
