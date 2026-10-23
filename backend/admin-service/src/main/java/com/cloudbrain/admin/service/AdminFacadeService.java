package com.cloudbrain.admin.service;

import com.cloudbrain.common.internal.client.AiInternalClient;
import com.cloudbrain.common.internal.client.AuthInternalClient;
import com.cloudbrain.common.internal.client.ChartResponse;
import com.cloudbrain.common.internal.client.InspectionInternalClient;
import com.cloudbrain.common.internal.client.NotificationInternalClient;
import com.cloudbrain.common.internal.client.OutpatientInternalClient;
import com.cloudbrain.common.internal.client.PrescriptionInternalClient;
import com.cloudbrain.common.internal.client.RegistrationInternalClient;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Service
public class AdminFacadeService {

    private final AuthInternalClient authInternalClient;
    private final RegistrationInternalClient registrationInternalClient;
    private final PrescriptionInternalClient prescriptionInternalClient;
    private final InspectionInternalClient inspectionInternalClient;
    private final AiInternalClient aiInternalClient;
    private final NotificationInternalClient notificationInternalClient;
    private final OutpatientInternalClient outpatientInternalClient;

    public AdminFacadeService(AuthInternalClient authInternalClient,
                              RegistrationInternalClient registrationInternalClient,
                              PrescriptionInternalClient prescriptionInternalClient,
                              InspectionInternalClient inspectionInternalClient,
                              AiInternalClient aiInternalClient,
                              NotificationInternalClient notificationInternalClient,
                              OutpatientInternalClient outpatientInternalClient) {
        this.authInternalClient = authInternalClient;
        this.registrationInternalClient = registrationInternalClient;
        this.prescriptionInternalClient = prescriptionInternalClient;
        this.inspectionInternalClient = inspectionInternalClient;
        this.aiInternalClient = aiInternalClient;
        this.notificationInternalClient = notificationInternalClient;
        this.outpatientInternalClient = outpatientInternalClient;
    }

    public List<AuthInternalClient.PatientSummary> patients() {
        return authInternalClient.adminPatients();
    }

    public AuthInternalClient.PatientSummary savePatient(AuthInternalClient.PatientSaveRequest request) {
        return authInternalClient.adminSavePatient(request);
    }

    public AuthInternalClient.PatientSummary updatePatientStatus(AuthInternalClient.PatientStatusRequest request) {
        return authInternalClient.adminUpdatePatientStatus(request);
    }

    public List<AuthInternalClient.DoctorAccountSummary> doctorAccounts() {
        return authInternalClient.adminDoctorAccounts();
    }

    public AuthInternalClient.DoctorAccountSummary saveDoctorAccount(AuthInternalClient.DoctorAccountSaveRequest request) {
        return authInternalClient.adminSaveDoctorAccount(request);
    }

    public AuthInternalClient.DoctorAccountSummary updateDoctorAccountStatus(
            AuthInternalClient.DoctorAccountStatusRequest request) {
        return authInternalClient.adminUpdateDoctorAccountStatus(request);
    }

    public List<AuthInternalClient.AdminAccountSummary> adminAccounts() {
        return authInternalClient.adminAccounts();
    }

    public AuthInternalClient.AdminAccountSummary saveAdminAccount(AuthInternalClient.AdminAccountSaveRequest request) {
        return authInternalClient.adminSaveAccount(request);
    }

    public AuthInternalClient.AdminAccountSummary updateAdminAccountStatus(
            AuthInternalClient.AdminAccountStatusRequest request) {
        return authInternalClient.adminUpdateAccountStatus(request);
    }

    public AuthInternalClient.RoleListResponse rbacRoles(String keyword, Boolean enabled) {
        return authInternalClient.rbacRoles(keyword, enabled);
    }

    public AuthInternalClient.RoleSaveResponse saveRbacRole(AuthInternalClient.RoleSaveRequest request) {
        return authInternalClient.rbacSaveRole(request);
    }

    public AuthInternalClient.RoleStatusResponse updateRbacRoleStatus(AuthInternalClient.RoleStatusRequest request) {
        return authInternalClient.rbacUpdateRoleStatus(request);
    }

    public AuthInternalClient.MenuListResponse rbacMenus(Boolean enabled, String appCode) {
        return authInternalClient.rbacMenus(enabled, appCode);
    }

    public AuthInternalClient.MenuSaveResponse saveRbacMenu(AuthInternalClient.MenuSaveRequest request) {
        return authInternalClient.rbacSaveMenu(request);
    }

    public AuthInternalClient.MenuStatusResponse updateRbacMenuStatus(AuthInternalClient.MenuStatusRequest request) {
        return authInternalClient.rbacUpdateMenuStatus(request);
    }

    public AuthInternalClient.PermissionListResponse rbacPermissions(String keyword, Boolean enabled) {
        return authInternalClient.rbacPermissions(keyword, enabled);
    }

    public AuthInternalClient.PermissionSaveResponse saveRbacPermission(AuthInternalClient.PermissionSaveRequest request) {
        return authInternalClient.rbacSavePermission(request);
    }

    public AuthInternalClient.PermissionStatusResponse updateRbacPermissionStatus(
            AuthInternalClient.PermissionStatusRequest request) {
        return authInternalClient.rbacUpdatePermissionStatus(request);
    }

    public AuthInternalClient.RoleAssignMenusResponse assignRbacMenus(
            AuthInternalClient.RoleAssignMenusRequest request) {
        return authInternalClient.rbacAssignMenus(request);
    }

    public AuthInternalClient.RoleAssignPermissionsResponse assignRbacPermissions(
            AuthInternalClient.RoleAssignPermissionsRequest request) {
        return authInternalClient.rbacAssignPermissions(request);
    }

    public AuthInternalClient.AccountAssignRolesResponse assignRbacAccountRoles(
            AuthInternalClient.AccountAssignRolesRequest request) {
        return authInternalClient.rbacAssignAccountRoles(request);
    }

    public List<RegistrationInternalClient.DepartmentSummary> departments() {
        return registrationInternalClient.adminDepartments();
    }

    public RegistrationInternalClient.DepartmentSummary saveDepartment(
            RegistrationInternalClient.DepartmentSaveRequest request) {
        return registrationInternalClient.adminSaveDepartment(request);
    }

    public RegistrationInternalClient.DepartmentSummary updateDepartmentStatus(
            RegistrationInternalClient.DepartmentStatusRequest request) {
        return registrationInternalClient.adminUpdateDepartmentStatus(request);
    }

    public List<RegistrationInternalClient.DoctorSummary> doctors() {
        return registrationInternalClient.adminDoctors();
    }

    public List<RegistrationInternalClient.ScheduleSummary> schedules(Long doctorId, LocalDate dateFrom,
                                                                      LocalDate dateTo) {
        return registrationInternalClient.adminSchedules(doctorId, dateFrom, dateTo);
    }

    public RegistrationInternalClient.ScheduleSummary saveSchedule(
            RegistrationInternalClient.ScheduleSaveRequest request) {
        return registrationInternalClient.adminSaveSchedule(request);
    }

    public RegistrationInternalClient.ScheduleSummary updateScheduleStatus(
            RegistrationInternalClient.ScheduleStatusRequest request) {
        return registrationInternalClient.adminUpdateScheduleStatus(request);
    }

    public void deleteSchedule(RegistrationInternalClient.ScheduleDeleteRequest request) {
        registrationInternalClient.adminDeleteSchedule(request);
    }

    public List<RegistrationInternalClient.ScheduleSummary> generateSchedules(
            RegistrationInternalClient.ScheduleGenerateRequest request) {
        return registrationInternalClient.adminGenerateSchedules(request);
    }

    public List<RegistrationInternalClient.InternalRegistrationSummary> registrations(
            LocalDate dateFrom, LocalDate dateTo, Long departmentId, Long doctorId, String status, String keyword) {
        return registrationInternalClient.adminRegistrations(dateFrom, dateTo, departmentId, doctorId, status, keyword);
    }

    public RegistrationInternalClient.InternalRegistrationSummary registrationAction(
            Long registrationId, String action, String reason) {
        return registrationInternalClient.adminRegistrationAction(registrationId, action, reason);
    }

    public List<OutpatientQualityItem> outpatientQuality(LocalDate dateFrom, LocalDate dateTo,
                                                         Long departmentId, Long doctorId, String status,
                                                         String keyword) {
        return registrationInternalClient.adminRegistrations(dateFrom, dateTo, departmentId, doctorId, status, keyword)
                .stream().map(registration -> {
                    OutpatientInternalClient.MedicalRecordStatus medical = outpatientInternalClient
                            .registrationMedicalRecordStatus(registration.registrationId());
                    PrescriptionInternalClient.PrescriptionStatus prescription = prescriptionInternalClient
                            .registrationPrescriptionStatus(registration.registrationId());
                    boolean incompleteVisit = !"COMPLETED".equalsIgnoreCase(registration.status());
                    boolean missingRecord = "COMPLETED".equalsIgnoreCase(registration.status()) && !medical.hasMedicalRecord();
                    boolean prescriptionPending = prescription.hasPrescription()
                            && !List.of("DISPENSED", "RETURNED", "RETURNED_PARTIAL").contains(prescription.status());
                    return new OutpatientQualityItem(registration.registrationId(), registration.registrationNo(),
                            registration.patientId(), registration.patientName(), registration.departmentName(),
                            registration.doctorName(), registration.visitDate(), registration.status(),
                            incompleteVisit, missingRecord, prescriptionPending, medical.hasMedicalRecord(),
                            prescription.hasPrescription());
                }).toList();
    }

    public record OutpatientQualityItem(Long registrationId, String registrationNo, Long patientId,
                                        String patientName, String departmentName, String doctorName,
                                        LocalDate visitDate, String visitStatus, boolean incompleteVisit,
                                        boolean missingMedicalRecord, boolean prescriptionPending,
                                        boolean hasMedicalRecord, boolean hasPrescription) {
    }

    public List<InspectionInternalClient.ExamItemSummary> examItems() {
        return inspectionInternalClient.adminExamItems();
    }

    public List<InspectionInternalClient.LabItemSummary> labItems() {
        return inspectionInternalClient.adminLabItems();
    }

    public List<InspectionInternalClient.DeviceCategorySummary> deviceCategories(Boolean enabled) {
        return inspectionInternalClient.adminDeviceCategories(enabled);
    }

    public InspectionInternalClient.DeviceCategorySaveResponse saveDeviceCategory(
            InspectionInternalClient.DeviceCategorySaveRequest request) {
        return inspectionInternalClient.adminSaveDeviceCategory(request);
    }

    public InspectionInternalClient.DeviceCategoryStatusResponse updateDeviceCategoryStatus(
            InspectionInternalClient.DeviceCategoryStatusRequest request) {
        return inspectionInternalClient.adminUpdateDeviceCategoryStatus(request);
    }

    public InspectionInternalClient.DevicePageResponse devices(String keyword, Long categoryId, Long departmentId,
                                                               String status, Integer page, Integer pageSize) {
        return inspectionInternalClient.adminDevices(keyword, categoryId, departmentId, status, null, page, pageSize);
    }

    public InspectionInternalClient.DevicePageResponse devices(String keyword, Long categoryId, Long departmentId,
                                                               String status, String groupCode, Integer page, Integer pageSize) {
        return inspectionInternalClient.adminDevices(keyword, categoryId, departmentId, status, groupCode, page, pageSize);
    }

    public List<InspectionInternalClient.DeviceGroupSummary> deviceGroups(String kind) {
        return inspectionInternalClient.adminDeviceGroups(kind);
    }

    public InspectionInternalClient.DeviceDetailResponse device(Long deviceId) {
        return inspectionInternalClient.adminDevice(deviceId);
    }

    public InspectionInternalClient.DeviceSaveResponse saveDevice(InspectionInternalClient.DeviceSaveRequest request) {
        return inspectionInternalClient.adminSaveDevice(request);
    }

    public InspectionInternalClient.DeviceStatusResponse updateDeviceStatus(
            InspectionInternalClient.DeviceStatusRequest request) {
        return inspectionInternalClient.adminUpdateDeviceStatus(request);
    }

    public InspectionInternalClient.MaintenanceListResponse maintenanceList(Long deviceId) {
        return inspectionInternalClient.adminMaintenanceList(deviceId);
    }

    public InspectionInternalClient.MaintenanceSaveResponse saveDeviceMaintenance(
            InspectionInternalClient.MaintenanceSaveRequest request) {
        return inspectionInternalClient.adminSaveDeviceMaintenance(request);
    }

    public InspectionInternalClient.UsageRecordPageResponse deviceUsageRecords(Long deviceId, LocalDate startDate,
                                                                               LocalDate endDate,
                                                                               String patientName, Integer page,
                                                                               Integer pageSize) {
        return inspectionInternalClient.adminDeviceUsageRecords(deviceId, startDate, endDate, patientName, page,
                pageSize);
    }

    public InspectionInternalClient.DeviceStatisticsResponse deviceStatistics(LocalDate startDate, LocalDate endDate,
                                                                              Long departmentId, Long categoryId) {
        return inspectionInternalClient.adminDeviceStatistics(startDate, endDate, departmentId, categoryId);
    }

    public StatisticsOverview statisticsOverview(LocalDate startDate, LocalDate endDate, Long departmentId,
                                                 Long doctorId) {
        var registration = registrationInternalClient.adminStatisticsOverview(startDate, endDate, departmentId, doctorId);
        var prescription = prescriptionInternalClient.adminStatisticsOverview(startDate, endDate, departmentId, doctorId);
        var inspection = inspectionInternalClient.adminStatisticsOverview(startDate, endDate, departmentId, doctorId);
        var devices = inspectionInternalClient.adminDeviceSimpleStatistics(startDate, endDate, departmentId, doctorId);
        return new StatisticsOverview(registration.visitCount(), registration.completedVisitCount(),
                prescription.prescriptionCount(), inspection.examOrderCount(), inspection.labOrderCount(),
                prescription.pharmacyDispenseCount(), devices.usageCount(), prescription.highRiskCount());
    }

    public RegistrationInternalClient.VisitTrendStatistics visitTrend(LocalDate startDate, LocalDate endDate,
                                                                      Long departmentId, Long doctorId,
                                                                      String granularity) {
        return registrationInternalClient.adminVisitTrend(startDate, endDate, departmentId, doctorId, granularity);
    }

    public StatisticsDepartmentPage departmentStatistics(LocalDate startDate, LocalDate endDate, Long departmentId,
                                                        Long doctorId) {
        var departments = registrationInternalClient.adminDepartmentStatistics(startDate, endDate, departmentId, doctorId);
        return new StatisticsDepartmentPage(departments.items().stream()
                .map(item -> {
                    var prescription = prescriptionInternalClient.adminPrescriptionStatistics(startDate, endDate,
                            item.departmentId(), doctorId);
                    var inspection = inspectionInternalClient.adminInspectionStatistics(startDate, endDate,
                            item.departmentId(), doctorId);
                    return new StatisticsDepartmentItem(item.departmentId(), item.departmentName(), item.visitCount(),
                            item.completedVisitCount(), prescription.prescriptionCount(), inspection.examOrderCount(),
                            inspection.labOrderCount());
                })
                .toList());
    }

    public StatisticsDoctorPage doctorStatistics(LocalDate startDate, LocalDate endDate, Long departmentId,
                                                 Long doctorId) {
        var doctors = registrationInternalClient.adminDoctorStatistics(startDate, endDate, departmentId, doctorId);
        var prescription = prescriptionInternalClient.adminDoctorPrescriptionStatistics(startDate, endDate, departmentId,
                doctorId);
        return new StatisticsDoctorPage(doctors.items().stream()
                .map(item -> {
                    var prescriptionItem = prescription.items().stream()
                            .filter(p -> p.doctorId().equals(item.doctorId()))
                            .findFirst()
                            .orElse(new PrescriptionInternalClient.DoctorPrescriptionStatisticsItem(item.doctorId(),
                                    0, 0));
                    return new StatisticsDoctorItem(item.doctorId(), item.doctorName(), item.departmentName(),
                            item.visitCount(), item.completedVisitCount(), item.completionRate(),
                            prescriptionItem.prescriptionCount(), prescriptionItem.highRiskPrescriptionCount());
                })
                .toList());
    }

    public PrescriptionInternalClient.PrescriptionStatistics prescriptionStatistics(LocalDate startDate,
                                                                                    LocalDate endDate,
                                                                                    Long departmentId,
                                                                                    Long doctorId) {
        return prescriptionInternalClient.adminPrescriptionStatistics(startDate, endDate, departmentId, doctorId);
    }

    public InspectionInternalClient.InspectionStatistics inspectionStatistics(LocalDate startDate, LocalDate endDate,
                                                                             Long departmentId, Long doctorId) {
        return inspectionInternalClient.adminInspectionStatistics(startDate, endDate, departmentId, doctorId);
    }

    public PrescriptionInternalClient.PharmacyStatistics pharmacyStatistics(LocalDate startDate, LocalDate endDate,
                                                                            Long departmentId, Long doctorId) {
        return prescriptionInternalClient.adminPharmacyStatistics(startDate, endDate, departmentId, doctorId);
    }

    public InspectionInternalClient.DeviceSimpleStatistics deviceSimpleStatistics(LocalDate startDate,
                                                                                  LocalDate endDate,
                                                                                  Long departmentId,
                                                                                  Long doctorId) {
        return inspectionInternalClient.adminDeviceSimpleStatistics(startDate, endDate, departmentId, doctorId);
    }

    public ChartResponse visitTrendChart(LocalDate startDate, LocalDate endDate, Long departmentId, Long doctorId) {
        return registrationInternalClient.adminVisitTrendChart(startDate, endDate, departmentId, doctorId);
    }

    public ChartResponse departmentDistributionChart(LocalDate startDate, LocalDate endDate,
                                                     Long departmentId, Long doctorId) {
        return registrationInternalClient.adminDepartmentDistributionChart(startDate, endDate, departmentId, doctorId);
    }

    public ChartResponse doctorRankingChart(LocalDate startDate, LocalDate endDate,
                                            Long departmentId, Long doctorId, Integer limit) {
        return registrationInternalClient.adminDoctorRankingChart(startDate, endDate, departmentId, doctorId, limit);
    }

    public ChartResponse prescriptionRiskChart(LocalDate startDate, LocalDate endDate,
                                               Long departmentId, Long doctorId) {
        return prescriptionInternalClient.adminPrescriptionRiskChart(startDate, endDate, departmentId, doctorId);
    }

    public ChartResponse deviceUsageChart(LocalDate startDate, LocalDate endDate,
                                          Long departmentId, Long categoryId) {
        return inspectionInternalClient.adminDeviceUsageChart(startDate, endDate, departmentId, categoryId);
    }

    public List<PrescriptionInternalClient.DrugSummary> drugs() {
        return prescriptionInternalClient.adminDrugs();
    }

    public PrescriptionInternalClient.DrugSummary saveDrug(PrescriptionInternalClient.DrugSaveRequest request) {
        return prescriptionInternalClient.adminSaveDrug(request);
    }

    public PrescriptionInternalClient.DrugSummary updateDrugStatus(PrescriptionInternalClient.DrugStatusRequest request) {
        return prescriptionInternalClient.adminUpdateDrugStatus(request);
    }

    public List<PrescriptionInternalClient.PrescriptionTaskSummary> pendingDispensePrescriptions(int limit) {
        return prescriptionInternalClient.pendingDispensePrescriptions(limit);
    }

    public PrescriptionInternalClient.PharmacyInventoryStats pharmacyInventoryStats() {
        return prescriptionInternalClient.pharmacyInventoryStats();
    }

    public Map<String, Object> pharmacyBatches(String keyword, Long drugId, String expireStatus,
                                                Boolean enabled, Integer page, Integer pageSize) {
        return prescriptionInternalClient.adminInventoryBatches(keyword, drugId, expireStatus, enabled, page, pageSize);
    }

    public List<Map<String, Object>> pharmacyInventory() {
        return prescriptionInternalClient.adminInventoryList();
    }

    public List<Map<String, Object>> pharmacyTransactions(String type) {
        return prescriptionInternalClient.adminTransactions(type);
    }

    public List<Map<String, Object>> pharmacyReturns(String keyword) {
        return prescriptionInternalClient.adminReturnQueue(keyword);
    }

    public Map<String, Object> savePharmacyBatch(Map<String, Object> request) {
        return prescriptionInternalClient.adminSaveBatch(request);
    }

    public Map<String, Object> updatePharmacyBatchStatus(Map<String, Object> request) {
        return prescriptionInternalClient.adminBatchStatus(request);
    }

    public Map<String, Object> adjustPharmacyBatch(Map<String, Object> request) {
        return prescriptionInternalClient.adminAdjustBatch(request);
    }

    public Map<String, Object> updatePharmacyInventory(Map<String, Object> request) {
        return prescriptionInternalClient.adminUpdateInventory(request);
    }

    public Map<String, Object> confirmDispense(Long prescriptionId, Map<String, Object> request) {
        return prescriptionInternalClient.adminConfirmDispense(prescriptionId, request);
    }

    public Map<String, Object> confirmReturn(Long prescriptionId, Map<String, Object> request) {
        return prescriptionInternalClient.adminConfirmReturn(prescriptionId, request);
    }

    public List<Map<String, Object>> pharmacyDispense(String keyword) {
        return prescriptionInternalClient.adminDispenseList(keyword);
    }

    public List<InspectionInternalClient.OrderSummary> activeExamOrders(int limit) {
        return inspectionInternalClient.activeExamOrders(limit);
    }

    public List<InspectionInternalClient.OrderSummary> activeLabOrders(int limit) {
        return inspectionInternalClient.activeLabOrders(limit);
    }

    public List<InspectionInternalClient.OrderSummary> inspectionOrders(String status, int limit) {
        return inspectionInternalClient.adminInspectionOrders(status, limit);
    }

    public List<Map<String, Object>> inspectionAttachments(int limit) {
        return inspectionInternalClient.adminAttachments(limit);
    }

    public List<AiInternalClient.AiCallLogSummary> aiLogs() {
        return aiInternalClient.adminAiLogs();
    }

    public List<AiInternalClient.AiPromptTemplateSummary> aiPrompts() {
        return aiInternalClient.adminAiPrompts();
    }

    public AiInternalClient.AiPromptTemplateSummary saveAiPrompt(AiInternalClient.AiPromptSaveRequest request) {
        return aiInternalClient.adminSaveAiPrompt(request);
    }

    public AiInternalClient.AiPromptTemplateSummary updateAiPromptStatus(
            AiInternalClient.AiPromptStatusRequest request) {
        return aiInternalClient.adminUpdateAiPromptStatus(request);
    }

    public List<AiInternalClient.DiseaseRuleSummary> diseaseRules(String keyword) {
        return aiInternalClient.adminDiseaseRules(keyword);
    }

    public AiInternalClient.DiseaseRuleSummary saveDiseaseRule(AiInternalClient.DiseaseRuleSaveRequest request) {
        return aiInternalClient.adminSaveDiseaseRule(request);
    }

    public AiInternalClient.DiseaseRuleSummary updateDiseaseRuleStatus(AiInternalClient.RuleStatusRequest request) {
        return aiInternalClient.adminUpdateDiseaseRuleStatus(request);
    }

    public List<AiInternalClient.ClinicalIndicatorRuleSummary> indicatorRules(String resultType, String keyword) {
        return aiInternalClient.adminIndicatorRules(resultType, keyword);
    }

    public AiInternalClient.ClinicalIndicatorRuleSummary saveIndicatorRule(
            AiInternalClient.ClinicalIndicatorRuleSaveRequest request) {
        return aiInternalClient.adminSaveIndicatorRule(request);
    }

    public AiInternalClient.ClinicalIndicatorRuleSummary updateIndicatorRuleStatus(
            AiInternalClient.RuleStatusRequest request) {
        return aiInternalClient.adminUpdateIndicatorRuleStatus(request);
    }

    public AiInternalClient.AiConfigSummary aiConfig() {
        return aiInternalClient.adminAiConfig();
    }

    public AiInternalClient.AiConfigSummary saveAiConfig(AiInternalClient.AiConfigSaveRequest request) {
        return aiInternalClient.adminSaveAiConfig(request);
    }

    public AiInternalClient.AsrConfigDetail asrConfig() {
        return aiInternalClient.adminAsrConfig();
    }

    public List<AiInternalClient.RagDocumentSummary> ragDocuments() {
        return aiInternalClient.adminRagDocuments();
    }

    public AiInternalClient.RagDocumentSummary ragDocument(Long documentId) {
        return aiInternalClient.adminRagDocument(documentId);
    }

    public List<AiInternalClient.RagChunkSummary> ragChunks(Long documentId) {
        return aiInternalClient.adminRagChunks(documentId);
    }

    public AiInternalClient.RagDocumentSummary uploadRagDocument(MultipartFile file, String title, String docType,
                                                                 String scene, String version, String source,
                                                                 String keywords) {
        return aiInternalClient.adminUploadRagDocument(file, title, docType, scene, version, source, keywords);
    }

    public AiInternalClient.RagDocumentSummary updateRagDocumentStatus(Long documentId,
                                                                      AiInternalClient.RagDocumentStatusRequest request) {
        return aiInternalClient.adminUpdateRagDocumentStatus(documentId, request);
    }

    public AiInternalClient.RagDocumentSummary resyncRagDocument(Long documentId) {
        return aiInternalClient.adminResyncRagDocument(documentId);
    }

    public List<NotificationInternalClient.NotificationTemplateSummary> notificationTemplates(String keyword) {
        return notificationInternalClient.adminNotificationTemplates(keyword);
    }

    public NotificationInternalClient.NotificationTemplateSummary notificationTemplate(Long id) {
        return notificationInternalClient.adminNotificationTemplate(id);
    }

    public NotificationInternalClient.NotificationTemplateSummary saveNotificationTemplate(
            NotificationInternalClient.NotificationTemplateSaveRequest request) {
        return notificationInternalClient.adminSaveNotificationTemplate(request);
    }

    public NotificationInternalClient.NotificationTemplateSummary updateNotificationTemplateStatus(
            NotificationInternalClient.NotificationTemplateStatusRequest request) {
        return notificationInternalClient.adminUpdateNotificationTemplateStatus(request);
    }

    public List<NotificationInternalClient.NotificationAuditSummary> notificationAudit(
            String receiverType, String messageType, String status, String deliveryStatus, String keyword) {
        return notificationInternalClient.adminNotificationAudit(receiverType, messageType, status, deliveryStatus,
                keyword);
    }

    // ─── 患者管理增强 ───

    public AuthInternalClient.PatientSummary patientDetail(Long patientId) {
        return authInternalClient.patient(patientId);
    }

    public List<RegistrationInternalClient.RegistrationSummary> patientRegistrations(Long patientId) {
        return registrationInternalClient.patientRegistrations(patientId);
    }

    public List<InspectionInternalClient.OrderSummary> patientExamOrders(Long patientId) {
        return inspectionInternalClient.patientExamOrders(patientId);
    }

    public List<PrescriptionInternalClient.PrescriptionSummary> patientPrescriptions(Long patientId) {
        return prescriptionInternalClient.recentPrescriptions(patientId, 50);
    }

    public PrescriptionInternalClient.PrescriptionDetail prescriptionDetail(Long prescriptionId) {
        return prescriptionInternalClient.prescriptionDetail(prescriptionId);
    }

    public Map<String, Object> patientStatistics() {
        List<AuthInternalClient.PatientSummary> all = authInternalClient.adminPatients();
        long total = all.size();
        long maleCount = all.stream().filter(p -> "男".equals(p.gender())).count();
        long femaleCount = all.stream().filter(p -> "女".equals(p.gender())).count();
        long unknownGender = total - maleCount - femaleCount;
        Map<String, Object> stats = new java.util.HashMap<>();
        stats.put("totalPatients", total);
        stats.put("maleCount", maleCount);
        stats.put("femaleCount", femaleCount);
        stats.put("unknownGenderCount", unknownGender);
        stats.put("newThisMonth", 0L);
        stats.put("visitThisMonth", 0L);
        return stats;
    }

    public record StatisticsOverview(long visitCount, long completedVisitCount, long prescriptionCount,
                                     long examOrderCount, long labOrderCount, long pharmacyDispenseCount,
                                     long deviceUsageCount, long highRiskCount) {
    }

    public record StatisticsDepartmentPage(List<StatisticsDepartmentItem> items) {
    }

    public record StatisticsDepartmentItem(Long departmentId, String departmentName, long visitCount,
                                           long completedVisitCount, long prescriptionCount, long examOrderCount,
                                           long labOrderCount) {
    }

    public record StatisticsDoctorPage(List<StatisticsDoctorItem> items) {
    }

    public record StatisticsDoctorItem(Long doctorId, String doctorName, String departmentName, long visitCount,
                                       long completedVisitCount, double completionRate, long prescriptionCount,
                                       long highRiskPrescriptionCount) {
    }
}
