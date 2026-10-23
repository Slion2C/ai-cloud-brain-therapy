package com.cloudbrain.admin.controller;

import com.cloudbrain.admin.service.AdminFacadeService;
import com.cloudbrain.admin.service.CurrentAdminService;
import com.cloudbrain.common.Result;
import com.cloudbrain.common.internal.client.AiInternalClient;
import com.cloudbrain.common.internal.client.AuthInternalClient;
import com.cloudbrain.common.internal.client.ChartResponse;
import com.cloudbrain.common.internal.client.InspectionInternalClient;
import com.cloudbrain.common.internal.client.PrescriptionInternalClient;
import com.cloudbrain.common.internal.client.RegistrationInternalClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/admin")
public class AdminManagementController {

    private final CurrentAdminService currentAdminService;
    private final AdminFacadeService adminFacadeService;
    private final com.cloudbrain.admin.service.AdminOperationAuditStore auditStore;

    public AdminManagementController(CurrentAdminService currentAdminService,
                                     AdminFacadeService adminFacadeService,
                                     com.cloudbrain.admin.service.AdminOperationAuditStore auditStore) {
        this.currentAdminService = currentAdminService;
        this.adminFacadeService = adminFacadeService;
        this.auditStore = auditStore;
    }

    @GetMapping("/users/patients")
    public Result<List<PatientResponse>> patients(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.patients().stream().map(PatientResponse::from).toList());
    }

    @PostMapping("/patient/save")
    public Result<PatientResponse> savePatient(@RequestHeader("Authorization") String authorization,
                                               @RequestBody PatientSaveRequest request) {
        requireAdmin(authorization);
        return Result.success(PatientResponse.from(adminFacadeService.savePatient(request.toInternal())));
    }

    @PostMapping("/patient/status")
    public Result<PatientResponse> updatePatientStatus(@RequestHeader("Authorization") String authorization,
                                                       @RequestBody PatientStatusRequest request) {
        requireAdmin(authorization);
        return Result.success(PatientResponse.from(adminFacadeService.updatePatientStatus(request.toInternal())));
    }

    // ═══ 患者管理增强 ═══

    @GetMapping("/patients")
    public Result<List<PatientListResponse>> patientsList(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.patients().stream().map(PatientListResponse::from).toList());
    }

    @GetMapping("/patients/statistics")
    public Result<Map<String, Object>> patientStatistics(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.patientStatistics());
    }

    @GetMapping("/patients/{patientId}")
    public Result<PatientDetailResponse> patientDetail(@RequestHeader("Authorization") String authorization,
                                                       @PathVariable Long patientId) {
        requireAdmin(authorization);
        return Result.success(PatientDetailResponse.from(adminFacadeService.patientDetail(patientId)));
    }

    @GetMapping("/patients/{patientId}/registrations")
    public Result<List<PatientRegistrationResponse>> patientRegistrations(
            @RequestHeader("Authorization") String authorization, @PathVariable Long patientId) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.patientRegistrations(patientId).stream()
                .map(PatientRegistrationResponse::from).toList());
    }

    @GetMapping("/patients/{patientId}/exam-orders")
    public Result<List<PatientExamOrderResponse>> patientExamOrders(
            @RequestHeader("Authorization") String authorization, @PathVariable Long patientId) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.patientExamOrders(patientId).stream()
                .map(PatientExamOrderResponse::from).toList());
    }

    @GetMapping("/patients/{patientId}/prescriptions")
    public Result<List<PatientPrescriptionResponse>> patientPrescriptions(
            @RequestHeader("Authorization") String authorization, @PathVariable Long patientId) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.patientPrescriptions(patientId).stream()
                .map(PatientPrescriptionResponse::from).toList());
    }

    @GetMapping("/prescriptions/{prescriptionId}/detail")
    public Result<PrescriptionDetailResponse> prescriptionDetail(@RequestHeader("Authorization") String authorization,
                                                                   @PathVariable Long prescriptionId) {
        requireAdmin(authorization);
        return Result.success(PrescriptionDetailResponse.from(adminFacadeService.prescriptionDetail(prescriptionId)));
    }

    @PutMapping("/patients/{patientId}")
    public Result<PatientDetailResponse> updatePatient(@RequestHeader("Authorization") String authorization,
                                                       @PathVariable Long patientId,
                                                       @RequestBody PatientUpdateRequest request) {
        requireAdmin(authorization);
        AuthInternalClient.PatientSaveRequest internal = request.toInternal(patientId);
        return Result.success(PatientDetailResponse.from(adminFacadeService.savePatient(internal)));
    }

    @GetMapping("/users/doctors")
    public Result<List<DoctorAccountResponse>> doctorAccounts(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.doctorAccounts().stream().map(DoctorAccountResponse::from).toList());
    }

    @PostMapping("/doctor-account/save")
    public Result<DoctorAccountResponse> saveDoctorAccount(@RequestHeader("Authorization") String authorization,
                                                           @RequestBody DoctorAccountSaveRequest request) {
        requireAdmin(authorization);
        return Result.success(DoctorAccountResponse.from(adminFacadeService.saveDoctorAccount(request.toInternal())));
    }

    @PostMapping("/doctor-account/status")
    public Result<DoctorAccountResponse> updateDoctorAccountStatus(@RequestHeader("Authorization") String authorization,
                                                                   @RequestBody DoctorAccountStatusRequest request) {
        requireAdmin(authorization);
        return Result.success(DoctorAccountResponse.from(
                adminFacadeService.updateDoctorAccountStatus(request.toInternal())));
    }

    @GetMapping("/users/admins")
    public Result<List<AdminAccountResponse>> adminAccounts(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.adminAccounts().stream().map(AdminAccountResponse::from).toList());
    }

    @GetMapping("/admin-accounts")
    public Result<List<AdminAccountResponse>> managedAdminAccounts(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.adminAccounts().stream().map(AdminAccountResponse::from).toList());
    }

    @PostMapping("/admin-accounts/save")
    public Result<AdminAccountResponse> saveAdminAccount(@RequestHeader("Authorization") String authorization,
                                                         @RequestBody AdminAccountSaveRequest request) {
        AuthInternalClient.AdminAccountSummary current = requireAdmin(authorization);
        rejectProtectedSuperAdminEdit(current, request.adminAccountId());
        rejectRoleAssignmentByLowPrivilege(current, request.adminAccountId(), request.roleCode());
        return Result.success(AdminAccountResponse.from(adminFacadeService.saveAdminAccount(request.toInternal())));
    }

    @PostMapping("/admin-accounts/status")
    public Result<AdminAccountResponse> updateAdminAccountStatus(
            @RequestHeader("Authorization") String authorization,
            @RequestBody AdminAccountStatusRequest request) {
        AuthInternalClient.AdminAccountSummary current = requireAdmin(authorization);
        rejectProtectedSuperAdminEdit(current, request.adminAccountId());
        return Result.success(AdminAccountResponse.from(
                adminFacadeService.updateAdminAccountStatus(request.toInternal())));
    }

    private void rejectProtectedSuperAdminEdit(AuthInternalClient.AdminAccountSummary current, Long targetId) {
        if (targetId == null || "SUPER_ADMIN".equalsIgnoreCase(current.roleId())) {
            return;
        }
        boolean targetIsSuperAdmin = adminFacadeService.adminAccounts().stream()
                .anyMatch(account -> targetId.equals(account.adminAccountId())
                        && "SUPER_ADMIN".equalsIgnoreCase(account.roleId()));
        if (targetIsSuperAdmin) {
            throw new com.cloudbrain.common.BusinessException(403, "低权限管理员不能修改超级管理员账号");
        }
    }

    private void rejectRoleAssignmentByLowPrivilege(AuthInternalClient.AdminAccountSummary current,
                                                    Long targetId, String requestedRole) {
        if ("SUPER_ADMIN".equalsIgnoreCase(current.roleId()) || requestedRole == null
                || requestedRole.isBlank()) {
            return;
        }
        String existingRole = targetId == null ? null : adminFacadeService.adminAccounts().stream()
                .filter(account -> targetId.equals(account.adminAccountId()))
                .map(AuthInternalClient.AdminAccountSummary::roleId)
                .findFirst().orElse(null);
        if (existingRole == null || !existingRole.equalsIgnoreCase(requestedRole)) {
            throw new com.cloudbrain.common.BusinessException(403, "只有超级管理员可以分配管理员角色");
        }
    }

    @GetMapping("/departments")
    public Result<List<DepartmentResponse>> departments(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.departments().stream().map(DepartmentResponse::from).toList());
    }

    @PostMapping("/department/save")
    public Result<DepartmentResponse> saveDepartment(@RequestHeader("Authorization") String authorization,
                                                     @RequestBody DepartmentSaveRequest request) {
        requireAdmin(authorization);
        return Result.success(DepartmentResponse.from(adminFacadeService.saveDepartment(request.toInternal())));
    }

    @PostMapping("/department/status")
    public Result<DepartmentResponse> updateDepartmentStatus(@RequestHeader("Authorization") String authorization,
                                                            @RequestBody DepartmentStatusRequest request) {
        requireAdmin(authorization);
        return Result.success(DepartmentResponse.from(adminFacadeService.updateDepartmentStatus(request.toInternal())));
    }

    @GetMapping("/doctors")
    public Result<List<DoctorResponse>> doctors(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.doctors().stream().map(DoctorResponse::from).toList());
    }

    @GetMapping("/schedules")
    public Result<List<ScheduleResponse>> schedules(@RequestHeader("Authorization") String authorization,
                                                    @RequestParam(required = false) Long doctorId,
                                                    @RequestParam(required = false) LocalDate dateFrom,
                                                    @RequestParam(required = false) LocalDate dateTo) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.schedules(doctorId, dateFrom, dateTo).stream()
                .map(ScheduleResponse::from)
                .toList());
    }

    @PostMapping("/schedule/save")
    public Result<ScheduleResponse> saveSchedule(@RequestHeader("Authorization") String authorization,
                                                 @RequestBody ScheduleSaveRequest request) {
        requireAdmin(authorization);
        return Result.success(ScheduleResponse.from(adminFacadeService.saveSchedule(request.toInternal())));
    }

    @PostMapping("/schedule/status")
    public Result<ScheduleResponse> updateScheduleStatus(@RequestHeader("Authorization") String authorization,
                                                         @RequestBody ScheduleStatusRequest request) {
        requireAdmin(authorization);
        return Result.success(ScheduleResponse.from(adminFacadeService.updateScheduleStatus(request.toInternal())));
    }

    @PostMapping("/schedule/delete")
    public Result<Void> deleteSchedule(@RequestHeader("Authorization") String authorization,
                                       @RequestBody ScheduleDeleteRequest request) {
        requireAdmin(authorization);
        adminFacadeService.deleteSchedule(request.toInternal());
        return Result.success(null);
    }

    @PostMapping("/schedule/ai-generate")
    public Result<List<ScheduleResponse>> generateSchedules(@RequestHeader("Authorization") String authorization,
                                                            @RequestBody ScheduleGenerateRequest request) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.generateSchedules(request.toInternal()).stream()
                .map(ScheduleResponse::from)
                .toList());
    }

    @GetMapping("/registrations")
    public Result<RegistrationPageResponse> registrations(@RequestHeader("Authorization") String authorization,
                                                           @RequestParam(required = false) LocalDate dateFrom,
                                                           @RequestParam(required = false) LocalDate dateTo,
                                                           @RequestParam(required = false) Long departmentId,
                                                           @RequestParam(required = false) Long doctorId,
                                                           @RequestParam(required = false) String status,
                                                           @RequestParam(required = false) String keyword,
                                                           @RequestParam(required = false, defaultValue = "1") Integer page,
                                                           @RequestParam(required = false, defaultValue = "20") Integer pageSize) {
        requireAdmin(authorization);
        List<RegistrationInternalClient.InternalRegistrationSummary> all = adminFacadeService.registrations(
                dateFrom, dateTo, departmentId, doctorId, status, keyword);
        int safePage = Math.max(1, page == null ? 1 : page);
        int safeSize = Math.min(100, Math.max(1, pageSize == null ? 20 : pageSize));
        int from = Math.min((safePage - 1) * safeSize, all.size());
        int to = Math.min(from + safeSize, all.size());
        return Result.success(new RegistrationPageResponse(all.size(), all.subList(from, to).stream()
                .map(RegistrationResponse::from).toList()));
    }

    @GetMapping("/registrations/queue-summary")
    public Result<RegistrationQueueSummary> registrationQueueSummary(@RequestHeader("Authorization") String authorization,
                                                                      @RequestParam(required = false) LocalDate dateFrom,
                                                                      @RequestParam(required = false) LocalDate dateTo,
                                                                      @RequestParam(required = false) Long departmentId,
                                                                      @RequestParam(required = false) Long doctorId,
                                                                      @RequestParam(required = false) String keyword) {
        requireAdmin(authorization);
        List<RegistrationInternalClient.InternalRegistrationSummary> all = adminFacadeService.registrations(
                dateFrom, dateTo, departmentId, doctorId, null, keyword);
        return Result.success(RegistrationQueueSummary.from(all));
    }

    @GetMapping("/quality/outpatient")
    public Result<List<OutpatientQualityResponse>> outpatientQuality(@RequestHeader("Authorization") String authorization,
                                                                     @RequestParam(required = false) LocalDate dateFrom,
                                                                     @RequestParam(required = false) LocalDate dateTo,
                                                                     @RequestParam(required = false) Long departmentId,
                                                                     @RequestParam(required = false) Long doctorId,
                                                                     @RequestParam(required = false) String status,
                                                                     @RequestParam(required = false) String keyword) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.outpatientQuality(dateFrom, dateTo, departmentId, doctorId, status, keyword)
                .stream().map(item -> OutpatientQualityResponse.from(item,
                        auditStore.latest("quality", String.valueOf(item.registrationId())).orElse(null))).toList());
    }

    @PostMapping("/quality/outpatient/{registrationId}/action")
    public Result<OutpatientQualityResponse> outpatientQualityAction(
            @RequestHeader("Authorization") String authorization,
            @PathVariable Long registrationId,
            @RequestBody RegistrationActionRequest request) {
        AuthInternalClient.AdminAccountSummary admin = requireAdmin(authorization);
        String action = request == null || request.action() == null ? "" : request.action().trim().toUpperCase();
        if (!List.of("MARK_REVIEW", "RETURN_SUPPLEMENT").contains(action)) {
            throw new com.cloudbrain.common.BusinessException(400, "不支持的质控操作");
        }
        String reason = request == null ? null : request.reason();
        if (reason == null || reason.isBlank()) {
            throw new com.cloudbrain.common.BusinessException(400, "质控操作必须填写原因");
        }
        var current = adminFacadeService.outpatientQuality(null, null, null, null, null, null).stream()
                .filter(item -> registrationId.equals(item.registrationId())).findFirst()
                .orElseThrow(() -> new com.cloudbrain.common.BusinessException(404, "挂号记录不存在"));
        auditStore.record(admin.adminAccountId(), "quality", String.valueOf(registrationId), action,
                null, "OPEN", reason.trim());
        return Result.success(OutpatientQualityResponse.from(current,
                auditStore.latest("quality", String.valueOf(registrationId)).orElse(null)));
    }

    @PostMapping("/registrations/{registrationId}/action")
    public Result<RegistrationResponse> registrationAction(@RequestHeader("Authorization") String authorization,
                                                            @PathVariable Long registrationId,
                                                            @RequestBody RegistrationActionRequest request) {
        AuthInternalClient.AdminAccountSummary admin = requireAdmin(authorization);
        String action = request == null || request.action() == null ? "" : request.action().trim().toUpperCase();
        RegistrationInternalClient.InternalRegistrationSummary before = adminFacadeService.registrations(
                null, null, null, null, null, null).stream()
                .filter(item -> registrationId.equals(item.registrationId())).findFirst().orElse(null);
        RegistrationInternalClient.InternalRegistrationSummary after = adminFacadeService.registrationAction(
                registrationId, action, request == null ? null : request.reason());
        auditStore.record(admin.adminAccountId(), "registrations", String.valueOf(registrationId), action,
                before == null ? null : before.status(), after.status(), request == null ? null : request.reason());
        return Result.success(RegistrationResponse.from(after));
    }

    @GetMapping("/analytics/export")
    public ResponseEntity<byte[]> exportAnalytics(@RequestHeader("Authorization") String authorization,
                                                   @RequestParam String module,
                                                   @RequestParam(defaultValue = "csv") String format,
                                                   @RequestParam(required = false) LocalDate dateFrom,
                                                   @RequestParam(required = false) LocalDate dateTo,
                                                   @RequestParam(required = false) Long departmentId,
                                                   @RequestParam(required = false) Long doctorId,
                                                   @RequestParam(required = false) String status,
                                                   @RequestParam(required = false) String keyword) {
        AuthInternalClient.AdminAccountSummary admin = requireAdmin(authorization);
        if (!"csv".equalsIgnoreCase(format)) {
            throw new com.cloudbrain.common.BusinessException(400, "当前仅支持 CSV 导出");
        }
        StringBuilder csv = new StringBuilder("\ufeff");
        if ("registrations".equalsIgnoreCase(module)) {
            csv.append("队列号,挂号号,患者,科室,医生,预约日期,预约时段,状态\n");
            adminFacadeService.registrations(dateFrom, dateTo, departmentId, doctorId, status, keyword).forEach(row -> csv.append(csv(row.queueNo())).append(',').append(csv(row.registrationNo())).append(',')
                    .append(csv(row.patientName())).append(',').append(csv(row.departmentName())).append(',')
                    .append(csv(row.doctorName())).append(',').append(csv(row.visitDate())).append(',')
                    .append(csv(row.timeSlot())).append(',').append(csv(row.status())).append('\n'));
        } else if ("pharmacy".equalsIgnoreCase(module)) {
            csv.append("时间,类型,药品,批号,数量,变更前,变更后,原因\n");
            adminFacadeService.pharmacyTransactions(null).forEach(row -> csv.append(csv(row.get("createdAt"))).append(',').append(csv(row.get("transactionType"))).append(',')
                    .append(csv(row.get("drugName"))).append(',').append(csv(row.get("batchNo"))).append(',')
                    .append(csv(row.get("quantity"))).append(',').append(csv(row.get("beforeStock"))).append(',')
                    .append(csv(row.get("afterStock"))).append(',').append(csv(row.get("remark"))).append('\n'));
        } else if ("inspection".equalsIgnoreCase(module)) {
            csv.append("工作单号,患者,项目,科室,状态,开单时间,完成时间,异常\n");
            adminFacadeService.inspectionOrders(status == null ? "ALL" : status, 500).forEach(row -> csv.append(csv(row.orderNo())).append(',').append(csv(row.patientName())).append(',')
                    .append(csv(row.itemName())).append(',').append(csv(row.departmentName())).append(',').append(csv(row.status())).append(',')
                    .append(csv(row.createdAt())).append(',').append(csv(row.completedAt())).append(',').append(csv(row.abnormal())).append('\n'));
        } else {
            throw new com.cloudbrain.common.BusinessException(400, "不支持的导出模块");
        }
        auditStore.record(admin.adminAccountId(), "analytics", "registrations", "EXPORT", null, null,
                "CSV export");
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=registrations.csv")
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static String csv(Object value) {
        String text = value == null ? "" : String.valueOf(value);
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }

    @GetMapping("/exam-items")
    public Result<List<ExamItemResponse>> examItems(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.examItems().stream().map(ExamItemResponse::from).toList());
    }

    @GetMapping("/lab-items")
    public Result<List<LabItemResponse>> labItems(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.labItems().stream().map(LabItemResponse::from).toList());
    }

    @GetMapping("/devices/categories")
    public Result<DeviceCategoryListResponse> deviceCategories(@RequestHeader("Authorization") String authorization,
                                                                    @RequestParam(required = false) Boolean enabled) {
        requireAdmin(authorization);
        return Result.success(new DeviceCategoryListResponse(adminFacadeService.deviceCategories(enabled).stream()
                .map(DeviceCategoryResponse::from)
                .toList()));
    }

    @PostMapping("/devices/category/save")
    public Result<DeviceCategorySaveResponse> saveDeviceCategory(@RequestHeader("Authorization") String authorization,
                                                                 @RequestBody DeviceCategorySaveRequest request) {
        requireAdmin(authorization);
        return Result.success(DeviceCategorySaveResponse.from(
                adminFacadeService.saveDeviceCategory(request.toInternal())));
    }

    @PostMapping("/devices/category/status")
    public Result<DeviceCategoryStatusResponse> updateDeviceCategoryStatus(
            @RequestHeader("Authorization") String authorization,
            @RequestBody DeviceCategoryStatusRequest request) {
        requireAdmin(authorization);
        return Result.success(DeviceCategoryStatusResponse.from(
                adminFacadeService.updateDeviceCategoryStatus(request.toInternal())));
    }

    @GetMapping("/devices")
    public Result<DevicePageResponse> devices(@RequestHeader("Authorization") String authorization,
                                              @RequestParam(required = false) String keyword,
                                              @RequestParam(required = false) Long categoryId,
                                              @RequestParam(required = false) Long departmentId,
                                              @RequestParam(required = false) String status,
                                              @RequestParam(required = false) String groupCode,
                                              @RequestParam(required = false) Integer page,
                                              @RequestParam(required = false) Integer pageSize) {
        requireAdmin(authorization);
        return Result.success(DevicePageResponse.from(
                adminFacadeService.devices(keyword, categoryId, departmentId, status, groupCode, page, pageSize)));
    }

    @GetMapping("/devices/groups")
    public Result<List<DeviceGroupResponse>> deviceGroups(@RequestHeader("Authorization") String authorization,
                                                           @RequestParam(required = false) String kind) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.deviceGroups(kind).stream().map(DeviceGroupResponse::from).toList());
    }

    @GetMapping("/devices/{deviceId}")
    public Result<DeviceDetailResponse> device(@RequestHeader("Authorization") String authorization,
                                               @PathVariable Long deviceId) {
        requireAdmin(authorization);
        return Result.success(DeviceDetailResponse.from(adminFacadeService.device(deviceId)));
    }

    @PostMapping("/devices/save")
    public Result<DeviceSaveResponse> saveDevice(@RequestHeader("Authorization") String authorization,
                                                 @RequestBody DeviceSaveRequest request) {
        requireAdmin(authorization);
        return Result.success(DeviceSaveResponse.from(adminFacadeService.saveDevice(request.toInternal())));
    }

    @PostMapping("/devices/status")
    public Result<DeviceStatusResponse> updateDeviceStatus(@RequestHeader("Authorization") String authorization,
                                                           @RequestBody DeviceStatusRequest request) {
        requireAdmin(authorization);
        return Result.success(DeviceStatusResponse.from(adminFacadeService.updateDeviceStatus(request.toInternal())));
    }

    @GetMapping("/devices/maintenance/list")
    public Result<MaintenanceListResponse> maintenanceList(@RequestHeader("Authorization") String authorization,
                                                            @RequestParam(required = false) Long deviceId) {
        requireAdmin(authorization);
        return Result.success(MaintenanceListResponse.from(adminFacadeService.maintenanceList(deviceId)));
    }

    @PostMapping("/devices/maintenance/save")
    public Result<MaintenanceSaveResponse> saveDeviceMaintenance(@RequestHeader("Authorization") String authorization,
                                                                 @RequestBody MaintenanceSaveRequest request) {
        requireAdmin(authorization);
        return Result.success(MaintenanceSaveResponse.from(
                adminFacadeService.saveDeviceMaintenance(request.toInternal())));
    }

    @GetMapping("/devices/usage-records")
    public Result<UsageRecordPageResponse> deviceUsageRecords(@RequestHeader("Authorization") String authorization,
                                                              @RequestParam(required = false) Long deviceId,
                                                              @RequestParam(required = false) LocalDate startDate,
                                                              @RequestParam(required = false) LocalDate endDate,
                                                              @RequestParam(required = false) String patientName,
                                                              @RequestParam(required = false) Integer page,
                                                              @RequestParam(required = false) Integer pageSize) {
        requireAdmin(authorization);
        return Result.success(UsageRecordPageResponse.from(
                adminFacadeService.deviceUsageRecords(deviceId, startDate, endDate, patientName, page, pageSize)));
    }

    @GetMapping("/devices/statistics")
    public Result<DeviceStatisticsResponse> deviceStatistics(@RequestHeader("Authorization") String authorization,
                                                             @RequestParam(required = false) LocalDate startDate,
                                                             @RequestParam(required = false) LocalDate endDate,
                                                             @RequestParam(required = false) Long departmentId,
                                                             @RequestParam(required = false) Long categoryId) {
        requireAdmin(authorization);
        return Result.success(DeviceStatisticsResponse.from(
                adminFacadeService.deviceStatistics(startDate, endDate, departmentId, categoryId)));
    }

    @GetMapping("/statistics/overview")
    public Result<StatisticsOverviewResponse> statisticsOverview(@RequestHeader("Authorization") String authorization,
                                                                 @RequestParam(required = false) LocalDate startDate,
                                                                 @RequestParam(required = false) LocalDate endDate,
                                                                 @RequestParam(required = false) Long departmentId,
                                                                 @RequestParam(required = false) Long doctorId) {
        requireAdmin(authorization);
        return Result.success(StatisticsOverviewResponse.from(
                adminFacadeService.statisticsOverview(startDate, endDate, departmentId, doctorId)));
    }

    @GetMapping("/statistics/visits/trend")
    public Result<VisitTrendResponse> visitTrend(@RequestHeader("Authorization") String authorization,
                                                 @RequestParam(required = false) LocalDate startDate,
                                                 @RequestParam(required = false) LocalDate endDate,
                                                 @RequestParam(required = false) Long departmentId,
                                                 @RequestParam(required = false) Long doctorId,
                                                 @RequestParam(required = false) String granularity) {
        requireAdmin(authorization);
        return Result.success(VisitTrendResponse.from(
                adminFacadeService.visitTrend(startDate, endDate, departmentId, doctorId, granularity)));
    }

    @GetMapping("/statistics/departments")
    public Result<DepartmentStatisticsResponse> departmentStatistics(
            @RequestHeader("Authorization") String authorization,
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) Long doctorId) {
        requireAdmin(authorization);
        return Result.success(DepartmentStatisticsResponse.from(
                adminFacadeService.departmentStatistics(startDate, endDate, departmentId, doctorId)));
    }

    @GetMapping("/statistics/doctors")
    public Result<DoctorStatisticsResponse> doctorStatistics(@RequestHeader("Authorization") String authorization,
                                                             @RequestParam(required = false) LocalDate startDate,
                                                             @RequestParam(required = false) LocalDate endDate,
                                                             @RequestParam(required = false) Long departmentId,
                                                             @RequestParam(required = false) Long doctorId) {
        requireAdmin(authorization);
        return Result.success(DoctorStatisticsResponse.from(
                adminFacadeService.doctorStatistics(startDate, endDate, departmentId, doctorId)));
    }

    @GetMapping("/statistics/prescriptions")
    public Result<PrescriptionStatisticsResponse> prescriptionStatistics(
            @RequestHeader("Authorization") String authorization,
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) Long doctorId) {
        requireAdmin(authorization);
        return Result.success(PrescriptionStatisticsResponse.from(
                adminFacadeService.prescriptionStatistics(startDate, endDate, departmentId, doctorId)));
    }

    @GetMapping("/statistics/inspection")
    public Result<InspectionStatisticsResponse> inspectionStatistics(
            @RequestHeader("Authorization") String authorization,
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) Long doctorId) {
        requireAdmin(authorization);
        return Result.success(InspectionStatisticsResponse.from(
                adminFacadeService.inspectionStatistics(startDate, endDate, departmentId, doctorId)));
    }

    @GetMapping("/statistics/pharmacy")
    public Result<PharmacyStatisticsResponse> pharmacyStatistics(
            @RequestHeader("Authorization") String authorization,
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) Long doctorId) {
        requireAdmin(authorization);
        return Result.success(PharmacyStatisticsResponse.from(
                adminFacadeService.pharmacyStatistics(startDate, endDate, departmentId, doctorId)));
    }

    @GetMapping("/statistics/devices")
    public Result<DeviceSimpleStatisticsResponse> deviceSimpleStatistics(
            @RequestHeader("Authorization") String authorization,
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) Long doctorId) {
        requireAdmin(authorization);
        return Result.success(DeviceSimpleStatisticsResponse.from(
                adminFacadeService.deviceSimpleStatistics(startDate, endDate, departmentId, doctorId)));
    }

    @GetMapping("/analytics/registration-funnel")
    public Result<Map<String, Object>> registrationFunnel(@RequestHeader("Authorization") String authorization,
                                                          @RequestParam(required = false) LocalDate startDate,
                                                          @RequestParam(required = false) LocalDate endDate,
                                                          @RequestParam(required = false) Long departmentId,
                                                          @RequestParam(required = false) Long doctorId,
                                                          @RequestParam(required = false) String granularity) {
        requireAdmin(authorization);
        Map<String, Object> payload = new java.util.LinkedHashMap<>();
        payload.put("overview", adminFacadeService.statisticsOverview(startDate, endDate, departmentId, doctorId));
        payload.put("trend", adminFacadeService.visitTrend(startDate, endDate, departmentId, doctorId, granularity));
        return Result.success(payload);
    }

    @GetMapping("/analytics/pharmacy")
    public Result<PharmacyStatisticsResponse> pharmacyAnalytics(@RequestHeader("Authorization") String authorization,
                                                                 @RequestParam(required = false) LocalDate startDate,
                                                                 @RequestParam(required = false) LocalDate endDate,
                                                                 @RequestParam(required = false) Long departmentId,
                                                                 @RequestParam(required = false) Long doctorId) {
        requireAdmin(authorization);
        return Result.success(PharmacyStatisticsResponse.from(adminFacadeService.pharmacyStatistics(startDate, endDate, departmentId, doctorId)));
    }

    @GetMapping("/analytics/inspection")
    public Result<InspectionStatisticsResponse> inspectionAnalytics(@RequestHeader("Authorization") String authorization,
                                                                     @RequestParam(required = false) LocalDate startDate,
                                                                     @RequestParam(required = false) LocalDate endDate,
                                                                     @RequestParam(required = false) Long departmentId,
                                                                     @RequestParam(required = false) Long doctorId) {
        requireAdmin(authorization);
        return Result.success(InspectionStatisticsResponse.from(adminFacadeService.inspectionStatistics(startDate, endDate, departmentId, doctorId)));
    }

    @GetMapping("/statistics/charts/visit-trend")
    public Result<ChartResponse> visitTrendChart(@RequestHeader("Authorization") String authorization,
                                                 @RequestParam(required = false) LocalDate startDate,
                                                 @RequestParam(required = false) LocalDate endDate,
                                                 @RequestParam(required = false) Long departmentId,
                                                 @RequestParam(required = false) Long doctorId) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.visitTrendChart(startDate, endDate, departmentId, doctorId));
    }

    @GetMapping("/statistics/charts/department-distribution")
    public Result<ChartResponse> departmentDistributionChart(
            @RequestHeader("Authorization") String authorization,
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) Long doctorId) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.departmentDistributionChart(startDate, endDate, departmentId, doctorId));
    }

    @GetMapping("/statistics/charts/doctor-ranking")
    public Result<ChartResponse> doctorRankingChart(@RequestHeader("Authorization") String authorization,
                                                    @RequestParam(required = false) LocalDate startDate,
                                                    @RequestParam(required = false) LocalDate endDate,
                                                    @RequestParam(required = false) Long departmentId,
                                                    @RequestParam(required = false) Long doctorId,
                                                    @RequestParam(required = false) Integer limit) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.doctorRankingChart(startDate, endDate, departmentId, doctorId, limit));
    }

    @GetMapping("/statistics/charts/prescription-risk")
    public Result<ChartResponse> prescriptionRiskChart(@RequestHeader("Authorization") String authorization,
                                                       @RequestParam(required = false) LocalDate startDate,
                                                       @RequestParam(required = false) LocalDate endDate,
                                                       @RequestParam(required = false) Long departmentId,
                                                       @RequestParam(required = false) Long doctorId) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.prescriptionRiskChart(startDate, endDate, departmentId, doctorId));
    }

    @GetMapping("/statistics/charts/device-usage")
    public Result<ChartResponse> deviceUsageChart(@RequestHeader("Authorization") String authorization,
                                                  @RequestParam(required = false) LocalDate startDate,
                                                  @RequestParam(required = false) LocalDate endDate,
                                                  @RequestParam(required = false) Long departmentId,
                                                  @RequestParam(required = false) Long categoryId) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.deviceUsageChart(startDate, endDate, departmentId, categoryId));
    }

    @GetMapping("/drugs")
    public Result<List<DrugResponse>> drugs(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.drugs().stream().map(DrugResponse::from).toList());
    }

    @PostMapping("/drug/save")
    public Result<DrugResponse> saveDrug(@RequestHeader("Authorization") String authorization,
                                         @RequestBody DrugSaveRequest request) {
        requireAdmin(authorization);
        return Result.success(DrugResponse.from(adminFacadeService.saveDrug(request.toInternal())));
    }

    @PostMapping("/drug/status")
    public Result<DrugResponse> updateDrugStatus(@RequestHeader("Authorization") String authorization,
                                                 @RequestBody DrugStatusRequest request) {
        requireAdmin(authorization);
        return Result.success(DrugResponse.from(adminFacadeService.updateDrugStatus(request.toInternal())));
    }

    @GetMapping("/pharmacy/dispense")
    public Result<List<Map<String, Object>>> pharmacyDispense(@RequestHeader("Authorization") String authorization,
                                                              @RequestParam(required = false, defaultValue = "100") Integer limit) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.pharmacyDispense(null).stream()
                .limit(Math.min(200, Math.max(1, limit == null ? 100 : limit))).toList());
    }

    @GetMapping("/pharmacy/inventory")
    public Result<PharmacyInventoryResponse> pharmacyInventory(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(PharmacyInventoryResponse.from(adminFacadeService.pharmacyInventoryStats()));
    }

    @GetMapping("/pharmacy/inventory/batches")
    public Result<Map<String, Object>> pharmacyBatches(@RequestHeader("Authorization") String authorization,
                                                       @RequestParam(required = false) String keyword,
                                                       @RequestParam(required = false) Long drugId,
                                                       @RequestParam(required = false) String expireStatus,
                                                       @RequestParam(required = false) Boolean enabled,
                                                       @RequestParam(required = false) Integer page,
                                                       @RequestParam(required = false) Integer pageSize) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.pharmacyBatches(keyword, drugId, expireStatus, enabled, page, pageSize));
    }

    @GetMapping("/pharmacy/inventory/list")
    public Result<List<Map<String, Object>>> pharmacyInventoryList(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.pharmacyInventory());
    }

    @GetMapping("/pharmacy/transactions")
    public Result<List<Map<String, Object>>> pharmacyTransactions(@RequestHeader("Authorization") String authorization,
                                                                  @RequestParam(required = false) String type) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.pharmacyTransactions(type));
    }

    @GetMapping("/pharmacy/return")
    public Result<List<Map<String, Object>>> pharmacyReturns(@RequestHeader("Authorization") String authorization,
                                                             @RequestParam(required = false) String keyword) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.pharmacyReturns(keyword));
    }

    @PostMapping("/pharmacy/inventory/batch/save")
    public Result<Map<String, Object>> savePharmacyBatch(@RequestHeader("Authorization") String authorization,
                                                         @RequestBody Map<String, Object> request) {
        AuthInternalClient.AdminAccountSummary admin = requireAdmin(authorization);
        Map<String, Object> result = adminFacadeService.savePharmacyBatch(request);
        auditStore.record(admin.adminAccountId(), "pharmacy", String.valueOf(request == null ? "" : request.get("batchId")), "BATCH_SAVE", null, "COMPLETED", "");
        return Result.success(result);
    }

    @PostMapping("/pharmacy/inventory/batch/status")
    public Result<Map<String, Object>> updatePharmacyBatchStatus(@RequestHeader("Authorization") String authorization,
                                                                 @RequestBody Map<String, Object> request) {
        AuthInternalClient.AdminAccountSummary admin = requireAdmin(authorization);
        Map<String, Object> result = adminFacadeService.updatePharmacyBatchStatus(request);
        auditStore.record(admin.adminAccountId(), "pharmacy", String.valueOf(request == null ? "" : request.get("batchId")), "BATCH_STATUS", null, "COMPLETED", "");
        return Result.success(result);
    }

    @PostMapping("/pharmacy/inventory/batch/adjust")
    public Result<Map<String, Object>> adjustPharmacyBatch(@RequestHeader("Authorization") String authorization,
                                                           @RequestBody Map<String, Object> request) {
        AuthInternalClient.AdminAccountSummary admin = requireAdmin(authorization);
        Map<String, Object> result = adminFacadeService.adjustPharmacyBatch(request);
        auditStore.record(admin.adminAccountId(), "pharmacy", String.valueOf(request == null ? "" : request.get("batchId")), "BATCH_ADJUST", null, "COMPLETED", String.valueOf(request == null ? "" : request.get("reason")));
        return Result.success(result);
    }

    @PostMapping("/pharmacy/inventory/update")
    public Result<Map<String, Object>> updatePharmacyInventory(@RequestHeader("Authorization") String authorization,
                                                               @RequestBody Map<String, Object> request) {
        AuthInternalClient.AdminAccountSummary admin = requireAdmin(authorization);
        Map<String, Object> result = adminFacadeService.updatePharmacyInventory(request);
        auditStore.record(admin.adminAccountId(), "pharmacy", String.valueOf(request == null ? "" : request.get("inventoryId")), "INVENTORY_UPDATE", null, "COMPLETED", String.valueOf(request == null ? "" : request.get("remark")));
        return Result.success(result);
    }

    @PostMapping("/pharmacy/dispense/{prescriptionId}/confirm")
    public Result<Map<String, Object>> confirmPharmacyDispense(@RequestHeader("Authorization") String authorization,
                                                               @PathVariable Long prescriptionId,
                                                               @RequestBody Map<String, Object> request) {
        AuthInternalClient.AdminAccountSummary admin = requireAdmin(authorization);
        Map<String, Object> result = adminFacadeService.confirmDispense(prescriptionId, request);
        auditStore.record(admin.adminAccountId(), "pharmacy", String.valueOf(prescriptionId), "DISPENSE", null,
                "COMPLETED", String.valueOf(request == null ? "" : request.getOrDefault("remark", "")));
        return Result.success(result);
    }

    @PostMapping("/pharmacy/return/{prescriptionId}/confirm")
    public Result<Map<String, Object>> confirmPharmacyReturn(@RequestHeader("Authorization") String authorization,
                                                             @PathVariable Long prescriptionId,
                                                             @RequestBody Map<String, Object> request) {
        AuthInternalClient.AdminAccountSummary admin = requireAdmin(authorization);
        Map<String, Object> result = adminFacadeService.confirmReturn(prescriptionId, request);
        auditStore.record(admin.adminAccountId(), "pharmacy", String.valueOf(prescriptionId), "RETURN", null,
                "COMPLETED", String.valueOf(request == null ? "" : request.getOrDefault("reason", "")));
        return Result.success(result);
    }

    @GetMapping("/inspection/work-orders")
    public Result<InspectionWorkQueueResponse> inspectionWorkOrders(@RequestHeader("Authorization") String authorization,
                                                                    @RequestParam(required = false, defaultValue = "100") Integer limit) {
        requireAdmin(authorization);
        int safeLimit = Math.min(200, Math.max(1, limit == null ? 100 : limit));
        return Result.success(new InspectionWorkQueueResponse(
                adminFacadeService.activeExamOrders(safeLimit).stream()
                        .map(item -> InspectionWorkItem.from(item,
                                auditStore.latest("inspection", String.valueOf(item.orderId())).orElse(null))).toList(),
                adminFacadeService.activeLabOrders(safeLimit).stream()
                        .map(item -> InspectionWorkItem.from(item,
                                auditStore.latest("inspection", String.valueOf(item.orderId())).orElse(null))).toList()));
    }

    @GetMapping("/inspection/orders")
    public Result<List<InspectionWorkItem>> inspectionOrders(@RequestHeader("Authorization") String authorization,
                                                             @RequestParam(required = false, defaultValue = "ACTIVE") String status,
                                                             @RequestParam(required = false, defaultValue = "200") Integer limit) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.inspectionOrders(status, Math.min(500, Math.max(1, limit == null ? 200 : limit)))
                .stream().map(item -> InspectionWorkItem.from(item,
                        auditStore.latest("inspection", String.valueOf(item.orderId())).orElse(null))).toList());
    }

    @PostMapping("/inspection/orders/{orderId}/action")
    public Result<InspectionWorkItem> inspectionAction(@RequestHeader("Authorization") String authorization,
                                                       @PathVariable Long orderId,
                                                       @RequestBody RegistrationActionRequest request) {
        AuthInternalClient.AdminAccountSummary admin = requireAdmin(authorization);
        String action = request == null || request.action() == null ? "" : request.action().trim().toUpperCase();
        if (!List.of("MARK_ABNORMAL", "ACK_CRITICAL").contains(action)) {
            throw new com.cloudbrain.common.BusinessException(400, "不支持的检查检验操作");
        }
        var orders = adminFacadeService.inspectionOrders("ALL", 500);
        var current = orders.stream().filter(item -> orderId.equals(item.orderId())).findFirst()
                .orElseThrow(() -> new com.cloudbrain.common.BusinessException(404, "检查检验工作单不存在"));
        if ("ACK_CRITICAL".equals(action) && !current.abnormal()) {
            throw new com.cloudbrain.common.BusinessException(409, "只有异常结果可以确认危急值");
        }
        String reason = request == null ? null : request.reason();
        if (reason == null || reason.isBlank()) {
            throw new com.cloudbrain.common.BusinessException(400, "检查检验操作必须填写原因");
        }
        auditStore.record(admin.adminAccountId(), "inspection", String.valueOf(orderId), action,
                current.abnormal() ? "ABNORMAL" : "NORMAL", "CLOSED", reason.trim());
        return Result.success(InspectionWorkItem.from(current,
                auditStore.latest("inspection", String.valueOf(orderId)).orElse(null)));
    }

    @GetMapping("/inspection/attachments")
    public Result<List<Map<String, Object>>> inspectionAttachments(@RequestHeader("Authorization") String authorization,
                                                                    @RequestParam(required = false, defaultValue = "200") Integer limit) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.inspectionAttachments(Math.min(500, Math.max(1, limit == null ? 200 : limit))));
    }

    @GetMapping("/ai-logs")
    public Result<List<AiCallLogResponse>> aiLogs(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.aiLogs().stream().map(AiCallLogResponse::from).toList());
    }

    @GetMapping("/ai-prompts")
    public Result<List<AiPromptTemplateResponse>> aiPrompts(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.aiPrompts().stream().map(AiPromptTemplateResponse::from).toList());
    }

    @PostMapping("/ai-prompts/save")
    public Result<AiPromptTemplateResponse> saveAiPrompt(@RequestHeader("Authorization") String authorization,
                                                         @RequestBody AiPromptSaveRequest request) {
        requireAdmin(authorization);
        return Result.success(AiPromptTemplateResponse.from(adminFacadeService.saveAiPrompt(request.toInternal())));
    }

    @PostMapping("/ai-prompts/status")
    public Result<AiPromptTemplateResponse> updateAiPromptStatus(@RequestHeader("Authorization") String authorization,
                                                                 @RequestBody AiPromptStatusRequest request) {
        requireAdmin(authorization);
        return Result.success(AiPromptTemplateResponse.from(
                adminFacadeService.updateAiPromptStatus(request.toInternal())));
    }

    @GetMapping("/disease-rules")
    public Result<List<DiseaseRuleResponse>> diseaseRules(@RequestHeader("Authorization") String authorization,
                                                          @RequestParam(required = false) String keyword) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.diseaseRules(keyword).stream().map(DiseaseRuleResponse::from).toList());
    }

    @PostMapping("/disease-rule/save")
    public Result<DiseaseRuleResponse> saveDiseaseRule(@RequestHeader("Authorization") String authorization,
                                                       @RequestBody DiseaseRuleSaveRequest request) {
        requireAdmin(authorization);
        return Result.success(DiseaseRuleResponse.from(adminFacadeService.saveDiseaseRule(request.toInternal())));
    }

    @PostMapping("/disease-rule/status")
    public Result<DiseaseRuleResponse> updateDiseaseRuleStatus(@RequestHeader("Authorization") String authorization,
                                                               @RequestBody RuleStatusRequest request) {
        requireAdmin(authorization);
        return Result.success(DiseaseRuleResponse.from(adminFacadeService.updateDiseaseRuleStatus(request.toInternal())));
    }

    @GetMapping("/indicator-rules")
    public Result<List<ClinicalIndicatorRuleResponse>> indicatorRules(@RequestHeader("Authorization") String authorization,
                                                                      @RequestParam(required = false) String resultType,
                                                                      @RequestParam(required = false) String keyword) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.indicatorRules(resultType, keyword).stream()
                .map(ClinicalIndicatorRuleResponse::from)
                .toList());
    }

    @PostMapping("/indicator-rule/save")
    public Result<ClinicalIndicatorRuleResponse> saveIndicatorRule(@RequestHeader("Authorization") String authorization,
                                                                   @RequestBody ClinicalIndicatorRuleSaveRequest request) {
        requireAdmin(authorization);
        return Result.success(ClinicalIndicatorRuleResponse.from(
                adminFacadeService.saveIndicatorRule(request.toInternal())));
    }

    @PostMapping("/indicator-rule/status")
    public Result<ClinicalIndicatorRuleResponse> updateIndicatorRuleStatus(@RequestHeader("Authorization") String authorization,
                                                                          @RequestBody RuleStatusRequest request) {
        requireAdmin(authorization);
        return Result.success(ClinicalIndicatorRuleResponse.from(
                adminFacadeService.updateIndicatorRuleStatus(request.toInternal())));
    }

    @GetMapping("/ai-config")
    public Result<AiConfigResponse> aiConfig(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(AiConfigResponse.from(adminFacadeService.aiConfig()));
    }

    @PostMapping("/ai-config/save")
    public Result<AiConfigResponse> saveAiConfig(@RequestHeader("Authorization") String authorization,
                                                 @RequestBody AiConfigSaveRequest request) {
        requireAdmin(authorization);
        return Result.success(AiConfigResponse.from(adminFacadeService.saveAiConfig(request.toInternal())));
    }

    private AuthInternalClient.AdminAccountSummary requireAdmin(String authorization) {
        return currentAdminService.requireAdmin(authorization);
    }

    public record RegistrationActionRequest(String action, String reason) {
    }

    public record RegistrationPageResponse(int total, List<RegistrationResponse> items) {
    }

    public record RegistrationResponse(Long registrationId, String registrationNo, Long patientId,
                                      String patientName, Long doctorId, String doctorName, Long departmentId,
                                      String departmentName, LocalDate visitDate, String timeSlot, String status,
                                      String symptomDescription, String queueNo, BigDecimal feeAmount,
                                      String paymentMethod, LocalDateTime createdAt, LocalDateTime calledAt,
                                      LocalDateTime completedAt) {
        static RegistrationResponse from(RegistrationInternalClient.InternalRegistrationSummary item) {
            return new RegistrationResponse(item.registrationId(), item.registrationNo(), item.patientId(),
                    item.patientName(), item.doctorId(), item.doctorName(), item.departmentId(), item.departmentName(),
                    item.visitDate(), item.timeSlot(), item.status(), item.symptomDescription(), item.queueNo(),
                    item.feeAmount(), item.paymentMethod(), item.createdAt(), item.calledAt(), item.completedAt());
        }
    }

    public record RegistrationQueueSummary(long total, long pending, long checkedIn, long inProgress,
                                           long completed, long cancelled, long noShow, long skipped) {
        static RegistrationQueueSummary from(List<RegistrationInternalClient.InternalRegistrationSummary> items) {
            return new RegistrationQueueSummary(items.size(), count(items, "PENDING"), count(items, "CHECKED_IN"),
                    count(items, "IN_PROGRESS"), count(items, "COMPLETED"), count(items, "CANCELLED"),
                    count(items, "NO_SHOW"), count(items, "SKIPPED"));
        }

        private static long count(List<RegistrationInternalClient.InternalRegistrationSummary> items, String status) {
            return items.stream().filter(item -> status.equalsIgnoreCase(item.status())).count();
        }
    }

    public record OutpatientQualityResponse(Long registrationId, String registrationNo, Long patientId,
                                            String patientName, String departmentName, String doctorName,
                                            LocalDate visitDate, String visitStatus, boolean incompleteVisit,
                                            boolean missingMedicalRecord, boolean prescriptionPending,
                                            boolean hasMedicalRecord, boolean hasPrescription,
                                            String qualityAction, String qualityReason, LocalDateTime qualityAt) {
        static OutpatientQualityResponse from(AdminFacadeService.OutpatientQualityItem item,
                                              com.cloudbrain.admin.service.AdminOperationAuditStore.AuditEntry audit) {
            return new OutpatientQualityResponse(item.registrationId(), item.registrationNo(), item.patientId(),
                    item.patientName(), item.departmentName(), item.doctorName(), item.visitDate(), item.visitStatus(),
                    item.incompleteVisit(), item.missingMedicalRecord(), item.prescriptionPending(),
                    item.hasMedicalRecord(), item.hasPrescription(), audit == null ? null : audit.action(),
                    audit == null ? null : audit.reason(), audit == null ? null : audit.createdAt());
        }
    }

    public record PharmacyQueueItem(Long prescriptionId, Long patientId, String patientName,
                                    String prescriptionNo, String diagnosis, String status,
                                    String firstDrugName, String firstDrugSpecification, LocalDateTime createdAt) {
        static PharmacyQueueItem from(PrescriptionInternalClient.PrescriptionTaskSummary item) {
            return new PharmacyQueueItem(item.prescriptionId(), item.patientId(), item.patientName(),
                    item.prescriptionNo(), item.diagnosis(), item.status(), item.firstDrugName(),
                    item.firstDrugSpecification(), item.createdAt());
        }
    }

    public record PharmacyInventoryResponse(long lowStockCount) {
        static PharmacyInventoryResponse from(PrescriptionInternalClient.PharmacyInventoryStats item) {
            return new PharmacyInventoryResponse(item.lowStockCount());
        }
    }

    public record InspectionWorkQueueResponse(List<InspectionWorkItem> exams, List<InspectionWorkItem> labs) {
    }

    public record InspectionWorkItem(Long orderId, String orderNo, Long patientId, String patientName,
                                    String itemName, String departmentName, String status,
                                    LocalDateTime createdAt, LocalDateTime completedAt, boolean abnormal,
                                    String adminAction, String adminReason, LocalDateTime adminActionAt) {
        static InspectionWorkItem from(InspectionInternalClient.OrderSummary item,
                                       com.cloudbrain.admin.service.AdminOperationAuditStore.AuditEntry audit) {
            return new InspectionWorkItem(item.orderId(), item.orderNo(), item.patientId(), item.patientName(),
                    item.itemName(), item.departmentName(), item.status(), item.createdAt(), item.completedAt(), item.abnormal(),
                    audit == null ? null : audit.action(), audit == null ? null : audit.reason(),
                    audit == null ? null : audit.createdAt());
        }
    }

    public record PatientSaveRequest(Long patientId, String username, String password, String name, String phone,
                                     Integer age, String gender, String allergyHistory, String pastHistory,
                                     String currentMedication) {
        AuthInternalClient.PatientSaveRequest toInternal() {
            return new AuthInternalClient.PatientSaveRequest(patientId, username, password, name, phone, age, gender,
                    allergyHistory, pastHistory, currentMedication);
        }
    }

    public record PatientStatusRequest(Long patientId, Boolean enabled) {
        AuthInternalClient.PatientStatusRequest toInternal() {
            return new AuthInternalClient.PatientStatusRequest(patientId, enabled);
        }
    }

    public record DoctorAccountSaveRequest(Long doctorAccountId, String username, String password, String name,
                                           String roleId, String roleName, String departmentName, String title,
                                           Long linkedDoctorId) {
        AuthInternalClient.DoctorAccountSaveRequest toInternal() {
            return new AuthInternalClient.DoctorAccountSaveRequest(doctorAccountId, username, password, name, roleId,
                    roleName, departmentName, title, linkedDoctorId);
        }
    }

    public record DoctorAccountStatusRequest(Long doctorAccountId, Boolean enabled) {
        AuthInternalClient.DoctorAccountStatusRequest toInternal() {
            return new AuthInternalClient.DoctorAccountStatusRequest(doctorAccountId, enabled);
        }
    }

    public record DepartmentSaveRequest(Long departmentId, String name, String description) {
        RegistrationInternalClient.DepartmentSaveRequest toInternal() {
            return new RegistrationInternalClient.DepartmentSaveRequest(departmentId, name, description);
        }
    }

    public record DepartmentStatusRequest(Long departmentId, Boolean enabled) {
        RegistrationInternalClient.DepartmentStatusRequest toInternal() {
            return new RegistrationInternalClient.DepartmentStatusRequest(departmentId, enabled);
        }
    }

    public record DrugSaveRequest(Long drugId, String drugName, String specification,
                                  Integer stockQuantity, Integer warningThreshold) {
        PrescriptionInternalClient.DrugSaveRequest toInternal() {
            return new PrescriptionInternalClient.DrugSaveRequest(drugId, drugName, specification, stockQuantity,
                    warningThreshold);
        }
    }

    public record DrugStatusRequest(Long drugId, Boolean enabled) {
        PrescriptionInternalClient.DrugStatusRequest toInternal() {
            return new PrescriptionInternalClient.DrugStatusRequest(drugId, enabled);
        }
    }

    public record ScheduleSaveRequest(Long scheduleId, Long doctorId, LocalDate scheduleDate, String timeSlot,
                                      String shiftType, LocalTime startTime, LocalTime endTime,
                                      Integer totalQuota, Integer leftQuota, Integer maxVisitCount,
                                      Integer leftVisitCount, Boolean enabled, List<ScheduleSlotSaveRequest> slots) {
        RegistrationInternalClient.ScheduleSaveRequest toInternal() {
            return new RegistrationInternalClient.ScheduleSaveRequest(scheduleId, doctorId, scheduleDate, timeSlot,
                    shiftType, startTime, endTime, totalQuota, leftQuota, maxVisitCount, leftVisitCount, enabled,
                    slots == null ? null : slots.stream().map(ScheduleSlotSaveRequest::toInternal).toList());
        }
    }

    public record ScheduleSlotSaveRequest(Long slotId, LocalTime slotStartTime, LocalTime slotEndTime,
                                          Integer maxVisitCount, Integer leftVisitCount, Boolean enabled) {
        RegistrationInternalClient.ScheduleSlotSaveRequest toInternal() {
            return new RegistrationInternalClient.ScheduleSlotSaveRequest(slotId, slotStartTime, slotEndTime,
                    maxVisitCount, leftVisitCount, enabled);
        }
    }

    public record ScheduleStatusRequest(Long scheduleId, Boolean enabled) {
        RegistrationInternalClient.ScheduleStatusRequest toInternal() {
            return new RegistrationInternalClient.ScheduleStatusRequest(scheduleId, enabled);
        }
    }

    public record ScheduleDeleteRequest(Long scheduleId) {
        RegistrationInternalClient.ScheduleDeleteRequest toInternal() {
            return new RegistrationInternalClient.ScheduleDeleteRequest(scheduleId);
        }
    }

    public record ScheduleGenerateRequest(Long doctorId, LocalDate startDate, Integer days, Integer totalQuota,
                                          List<String> timeSlots) {
        RegistrationInternalClient.ScheduleGenerateRequest toInternal() {
            return new RegistrationInternalClient.ScheduleGenerateRequest(doctorId, startDate, days, timeSlots,
                    totalQuota);
        }
    }

    public record AiPromptSaveRequest(Long id, String scene, String name, String templateContent,
                                      String version, Boolean enabled) {
        AiInternalClient.AiPromptSaveRequest toInternal() {
            return new AiInternalClient.AiPromptSaveRequest(id, scene, name, templateContent, version, enabled);
        }
    }

    public record AiPromptStatusRequest(Long id, Boolean enabled) {
        AiInternalClient.AiPromptStatusRequest toInternal() {
            return new AiInternalClient.AiPromptStatusRequest(id, enabled);
        }
    }

    public record DiseaseRuleSaveRequest(Long id, String diseaseName, String aliases, String departmentName,
                                         String symptomKeywords, String riskLevel, String dietAdvice,
                                         String lifestyleAdvice, String exerciseAdvice, String medicationNotes,
                                         String followUpReminder, Boolean enabled) {
        AiInternalClient.DiseaseRuleSaveRequest toInternal() {
            return new AiInternalClient.DiseaseRuleSaveRequest(id, diseaseName, aliases, departmentName,
                    symptomKeywords, riskLevel, dietAdvice, lifestyleAdvice, exerciseAdvice, medicationNotes,
                    followUpReminder, enabled);
        }
    }

    public record ClinicalIndicatorRuleSaveRequest(Long id, String resultType, String itemName, String indicatorName,
                                                   String normalRange, String abnormalKeywords, String riskLevel,
                                                   String explanation, String suggestion, Boolean enabled) {
        AiInternalClient.ClinicalIndicatorRuleSaveRequest toInternal() {
            return new AiInternalClient.ClinicalIndicatorRuleSaveRequest(id, resultType, itemName, indicatorName,
                    normalRange, abnormalKeywords, riskLevel, explanation, suggestion, enabled);
        }
    }

    public record RuleStatusRequest(Long id, Boolean enabled) {
        AiInternalClient.RuleStatusRequest toInternal() {
            return new AiInternalClient.RuleStatusRequest(id, enabled);
        }
    }

    public record DeviceCategorySaveRequest(Long categoryId, String categoryName, String categoryCode,
                                            Boolean enabled, String remark) {
        InspectionInternalClient.DeviceCategorySaveRequest toInternal() {
            return new InspectionInternalClient.DeviceCategorySaveRequest(categoryId, categoryName, categoryCode,
                    enabled, remark);
        }
    }

    public record DeviceCategoryStatusRequest(Long categoryId, Boolean enabled, String remark) {
        InspectionInternalClient.DeviceCategoryStatusRequest toInternal() {
            return new InspectionInternalClient.DeviceCategoryStatusRequest(categoryId, enabled, remark);
        }
    }

    public record DeviceSaveRequest(Long deviceId, String deviceCode, String deviceName, String groupCode, Long categoryId,
                                    Long departmentId, String manufacturer, String model, String location,
                                    String status, LocalDate purchaseDate, String remark) {
        InspectionInternalClient.DeviceSaveRequest toInternal() {
            return new InspectionInternalClient.DeviceSaveRequest(deviceId, deviceCode, deviceName, groupCode, categoryId,
                    departmentId, manufacturer, model, location, status, purchaseDate, remark);
        }
    }

    public record DeviceStatusRequest(Long deviceId, String status, String remark) {
        InspectionInternalClient.DeviceStatusRequest toInternal() {
            return new InspectionInternalClient.DeviceStatusRequest(deviceId, status, remark);
        }
    }

    public record MaintenanceSaveRequest(Long maintenanceId, Long deviceId, String maintenanceType,
                                         String description, String result, String operatorName,
                                         LocalDateTime maintenanceTime, LocalDate nextMaintenanceDate,
                                         String remark) {
        InspectionInternalClient.MaintenanceSaveRequest toInternal() {
            return new InspectionInternalClient.MaintenanceSaveRequest(maintenanceId, deviceId, maintenanceType,
                    description, result, operatorName, maintenanceTime, nextMaintenanceDate, remark);
        }
    }

    // ─── 患者管理增强 DTO ───

    public record PatientListResponse(Long patientId, String username, String name, String phone, Integer age,
                                      String gender, Boolean enabled) {
        static PatientListResponse from(AuthInternalClient.PatientSummary patient) {
            return new PatientListResponse(patient.patientId(), patient.username(), patient.name(), patient.phone(),
                    patient.age(), patient.gender(), patient.enabled());
        }
    }

    public record PatientDetailResponse(Long patientId, String username, String name, String phone, Integer age,
                                        String gender, String allergyHistory, String pastHistory,
                                        String currentMedication, Boolean enabled) {
        static PatientDetailResponse from(AuthInternalClient.PatientSummary patient) {
            return new PatientDetailResponse(patient.patientId(), patient.username(), patient.name(), patient.phone(),
                    patient.age(), patient.gender(), patient.allergyHistory(), patient.pastHistory(),
                    patient.currentMedication(), patient.enabled());
        }
    }

    public record PatientRegistrationResponse(Long registrationId, String registrationNo, String departmentName,
                                               String doctorName, LocalDate visitDate, String timeSlot, String status,
                                               String queueNo, BigDecimal feeAmount, String paymentMethod,
                                               LocalDateTime createdAt) {
        static PatientRegistrationResponse from(RegistrationInternalClient.RegistrationSummary reg) {
            return new PatientRegistrationResponse(reg.registrationId(), reg.registrationNo(), reg.departmentName(),
                    reg.doctorName(), reg.visitDate(), reg.timeSlot(), reg.status(), reg.queueNo(),
                    reg.feeAmount(), reg.paymentMethod(), reg.createdAt());
        }
    }

    public record PatientExamOrderResponse(Long orderId, String orderNo, String itemName, String category,
                                            String doctorName, String status, String result, LocalDateTime createdAt) {
        static PatientExamOrderResponse from(InspectionInternalClient.OrderSummary o) {
            return new PatientExamOrderResponse(o.orderId(), o.orderNo(), o.itemName(), "检查",
                    "", o.status(), o.abnormal() ? "异常" : "正常", o.createdAt());
        }
    }

    public record PatientPrescriptionResponse(Long prescriptionId, String prescriptionNo, String diagnosis,
                                                String doctorName, String drugSummary,
                                                String status, LocalDateTime createdAt) {
        static PatientPrescriptionResponse from(PrescriptionInternalClient.PrescriptionSummary p) {
            return new PatientPrescriptionResponse(p.prescriptionId(), p.prescriptionNo(), p.diagnosis(),
                    p.doctorName() == null ? "" : p.doctorName(),
                    p.drugSummary() == null ? "" : p.drugSummary(),
                    p.status(), p.createdAt());
        }
    }

    public record PrescriptionDetailItemResponse(Long itemId, String drugName, String specification,
                                                   String dosage, String frequency, String usageMethod,
                                                   String quantity, String notes) {
        static PrescriptionDetailItemResponse from(PrescriptionInternalClient.PrescriptionDetailItem item) {
            return new PrescriptionDetailItemResponse(item.itemId(), item.drugName(), item.specification(),
                    item.dosage(), item.frequency(), item.usageMethod(), item.quantity(), item.notes());
        }
    }

    public record PrescriptionDetailResponse(Long prescriptionId, String prescriptionNo, String diagnosis,
                                               String reviewRiskLevel, String reviewResult, String reviewSuggestion,
                                               String status, String statusLabel,
                                               String doctorName, String doctorTitle, String departmentName,
                                               LocalDateTime createdAt,
                                               List<PrescriptionDetailItemResponse> items) {
        static PrescriptionDetailResponse from(PrescriptionInternalClient.PrescriptionDetail detail) {
            return new PrescriptionDetailResponse(
                    detail.prescriptionId(), detail.prescriptionNo(), detail.diagnosis(),
                    detail.reviewRiskLevel(), detail.reviewResult(), detail.reviewSuggestion(),
                    detail.status(), detail.statusLabel(),
                    detail.doctorName(), detail.doctorTitle(), detail.departmentName(),
                    detail.createdAt(),
                    detail.items().stream().map(PrescriptionDetailItemResponse::from).toList());
        }
    }

    public record PatientUpdateRequest(String name, String phone, Integer age, String gender,
                                        String allergyHistory, String pastHistory, String currentMedication) {
        AuthInternalClient.PatientSaveRequest toInternal(Long patientId) {
            return new AuthInternalClient.PatientSaveRequest(patientId, null, null, name, phone, age, gender,
                    allergyHistory, pastHistory, currentMedication);
        }
    }

    public record PatientResponse(Long patientId, String username, String name, String phone, Integer age,
                                  String gender, Boolean enabled) {
        static PatientResponse from(AuthInternalClient.PatientSummary patient) {
            return new PatientResponse(patient.patientId(), patient.username(), patient.name(), patient.phone(),
                    patient.age(), patient.gender(), patient.enabled());
        }
    }

    public record DoctorAccountResponse(Long doctorAccountId, String username, String name, String roleId,
                                        String roleName, String departmentName, String title, Long linkedDoctorId,
                                        Boolean enabled) {
        static DoctorAccountResponse from(AuthInternalClient.DoctorAccountSummary account) {
            return new DoctorAccountResponse(account.doctorAccountId(), account.username(), account.name(),
                    account.roleId(), account.roleName(), account.departmentName(), account.title(),
                    account.linkedDoctorId(), account.enabled());
        }
    }

    public record AdminAccountResponse(Long adminAccountId, String username, String name, String roleId,
                                       String roleName, String phone, Boolean enabled) {
        static AdminAccountResponse from(AuthInternalClient.AdminAccountSummary account) {
            return new AdminAccountResponse(account.adminAccountId(), account.username(), account.name(),
                    account.roleId(), account.roleName(), account.phone(), account.enabled());
        }
    }

    public record AdminAccountSaveRequest(Long adminAccountId, String username, String password, String name,
                                          String roleCode, String phone) {
        AuthInternalClient.AdminAccountSaveRequest toInternal() {
            return new AuthInternalClient.AdminAccountSaveRequest(adminAccountId, username, password, name,
                    roleCode, phone);
        }
    }

    public record AdminAccountStatusRequest(Long adminAccountId, Boolean enabled) {
        AuthInternalClient.AdminAccountStatusRequest toInternal() {
            return new AuthInternalClient.AdminAccountStatusRequest(adminAccountId, enabled);
        }
    }

    public record DepartmentResponse(Long departmentId, String name, String description, Boolean enabled) {
        static DepartmentResponse from(RegistrationInternalClient.DepartmentSummary department) {
            return new DepartmentResponse(department.departmentId(), department.name(), department.description(),
                    department.enabled());
        }
    }

    public record DoctorResponse(Long doctorId, Long departmentId, String departmentName, String name,
                                 String title, String specialty, Boolean enabled) {
        static DoctorResponse from(RegistrationInternalClient.DoctorSummary doctor) {
            return new DoctorResponse(doctor.doctorId(), doctor.departmentId(), doctor.departmentName(),
                    doctor.name(), doctor.title(), doctor.specialty(), doctor.enabled());
        }
    }

    public record ScheduleResponse(Long scheduleId, Long doctorId, String doctorName, Long departmentId,
                                   String departmentName, LocalDate scheduleDate, String timeSlot,
                                   String shiftType, LocalTime startTime, LocalTime endTime,
                                   Integer totalQuota, Integer leftQuota, Integer maxVisitCount,
                                   Integer leftVisitCount, String status, Boolean enabled,
                                   List<ScheduleSlotResponse> slots, LocalDateTime updatedAt) {
        static ScheduleResponse from(RegistrationInternalClient.ScheduleSummary schedule) {
            return new ScheduleResponse(schedule.scheduleId(), schedule.doctorId(), schedule.doctorName(), null,
                    schedule.departmentName(), schedule.scheduleDate(), schedule.timeSlot(), schedule.shiftType(),
                    schedule.startTime(), schedule.endTime(), schedule.totalQuota(), schedule.leftQuota(),
                    schedule.maxVisitCount(), schedule.leftVisitCount(), schedule.status(), schedule.enabled(),
                    schedule.slots() == null ? List.of() : schedule.slots().stream()
                            .map(ScheduleSlotResponse::from)
                            .toList(),
                    null);
        }
    }

    public record ScheduleSlotResponse(Long slotId, String timeSlot, LocalTime slotStartTime, LocalTime slotEndTime,
                                       Integer maxVisitCount, Integer leftVisitCount, Boolean enabled) {
        static ScheduleSlotResponse from(RegistrationInternalClient.ScheduleSlotSummary slot) {
            return new ScheduleSlotResponse(slot.slotId(), slot.timeSlot(), slot.slotStartTime(), slot.slotEndTime(),
                    slot.maxVisitCount(), slot.leftVisitCount(), slot.enabled());
        }
    }

    public record ExamItemResponse(Long itemId, String name, String category, String description,
                                   String bodyPart, BigDecimal price, Boolean enabled) {
        static ExamItemResponse from(InspectionInternalClient.ExamItemSummary item) {
            return new ExamItemResponse(item.examItemId(), item.name(), item.category(), item.description(),
                    item.bodyPart(), toDecimal(item.price()), item.enabled());
        }
    }

    public record LabItemResponse(Long itemId, String name, String category, String description,
                                  String sampleType, BigDecimal price, Boolean enabled) {
        static LabItemResponse from(InspectionInternalClient.LabItemSummary item) {
            return new LabItemResponse(item.labItemId(), item.name(), item.category(), item.description(),
                    item.sampleType(), toDecimal(item.price()), item.enabled());
        }
    }

    public record DeviceCategoryListResponse(List<DeviceCategoryResponse> items) {
    }

    public record DeviceCategoryResponse(Long categoryId, String categoryName, String categoryCode, Boolean enabled,
                                         long deviceCount, String remark) {
        static DeviceCategoryResponse from(InspectionInternalClient.DeviceCategorySummary category) {
            return new DeviceCategoryResponse(category.categoryId(), category.categoryName(),
                    category.categoryCode(), category.enabled(), category.deviceCount(), category.remark());
        }
    }

    public record DeviceCategorySaveResponse(Long categoryId, String categoryName, String categoryCode,
                                             Boolean enabled, LocalDateTime updatedAt) {
        static DeviceCategorySaveResponse from(InspectionInternalClient.DeviceCategorySaveResponse category) {
            return new DeviceCategorySaveResponse(category.categoryId(), category.categoryName(),
                    category.categoryCode(), category.enabled(), category.updatedAt());
        }
    }

    public record DeviceCategoryStatusResponse(Long categoryId, Boolean enabled, LocalDateTime updatedAt) {
        static DeviceCategoryStatusResponse from(InspectionInternalClient.DeviceCategoryStatusResponse category) {
            return new DeviceCategoryStatusResponse(category.categoryId(), category.enabled(), category.updatedAt());
        }
    }

    public record DevicePageResponse(int total, List<DeviceResponse> items) {
        static DevicePageResponse from(InspectionInternalClient.DevicePageResponse page) {
            return new DevicePageResponse(page.total(), page.items().stream().map(DeviceResponse::from).toList());
        }
    }

    public record DeviceResponse(Long deviceId, String deviceCode, String deviceName, String groupCode, String groupName, Long categoryId,
                                 String categoryName, Long departmentId, String departmentName, String manufacturer,
                                 String model, String location, String status, LocalDate purchaseDate,
                                 LocalDateTime lastMaintenanceAt, long usageCount, long maintenanceCount,
                                 long abnormalCount) {
        static DeviceResponse from(InspectionInternalClient.DeviceSummary device) {
            return new DeviceResponse(device.deviceId(), device.deviceCode(), device.deviceName(),
                    device.groupCode(), device.groupName(), device.categoryId(), device.categoryName(), device.departmentId(), device.departmentName(),
                    device.manufacturer(), device.model(), device.location(), device.status(),
                    device.purchaseDate(), device.lastMaintenanceAt(), device.usageCount(),
                    device.maintenanceCount(), device.abnormalCount());
        }
    }

    public record DeviceGroupResponse(String groupCode, String groupName, String resourceKind, int requiredDeviceCount,
                                      long totalCount, long availableCount, long busyCount, long unavailableCount) {
        static DeviceGroupResponse from(InspectionInternalClient.DeviceGroupSummary group) {
            return new DeviceGroupResponse(group.groupCode(), group.groupName(), group.resourceKind(),
                    group.requiredDeviceCount(), group.totalCount(), group.availableCount(), group.busyCount(), group.unavailableCount());
        }
    }

    public record DeviceDetailResponse(Long deviceId, String deviceCode, String deviceName, String groupCode, String groupName, Long categoryId,
                                       String categoryName, Long departmentId, String departmentName,
                                       String manufacturer, String model, String location, String status,
                                       LocalDate purchaseDate, LocalDateTime lastMaintenanceAt, long usageCount,
                                       long maintenanceCount, long abnormalCount, String remark,
                                       LocalDateTime createdAt, LocalDateTime updatedAt) {
        static DeviceDetailResponse from(InspectionInternalClient.DeviceDetailResponse device) {
            return new DeviceDetailResponse(device.deviceId(), device.deviceCode(), device.deviceName(),
                    device.groupCode(), device.groupName(), device.categoryId(), device.categoryName(), device.departmentId(), device.departmentName(),
                    device.manufacturer(), device.model(), device.location(), device.status(),
                    device.purchaseDate(), device.lastMaintenanceAt(), device.usageCount(),
                    device.maintenanceCount(), device.abnormalCount(), device.remark(), device.createdAt(),
                    device.updatedAt());
        }
    }

    public record DeviceSaveResponse(Long deviceId, String deviceCode, String deviceName, String categoryName,
                                     String departmentName, String status, LocalDateTime updatedAt) {
        static DeviceSaveResponse from(InspectionInternalClient.DeviceSaveResponse device) {
            return new DeviceSaveResponse(device.deviceId(), device.deviceCode(), device.deviceName(),
                    device.categoryName(), device.departmentName(), device.status(), device.updatedAt());
        }
    }

    public record DeviceStatusResponse(Long deviceId, String status, LocalDateTime updatedAt) {
        static DeviceStatusResponse from(InspectionInternalClient.DeviceStatusResponse device) {
            return new DeviceStatusResponse(device.deviceId(), device.status(), device.updatedAt());
        }
    }

    public record MaintenanceListResponse(List<MaintenanceItemResponse> items) {
        static MaintenanceListResponse from(InspectionInternalClient.MaintenanceListResponse response) {
            return new MaintenanceListResponse(response.items().stream()
                    .map(MaintenanceItemResponse::from)
                    .toList());
        }
    }

    public record MaintenanceItemResponse(Long maintenanceId, Long deviceId, String deviceName,
                                          String maintenanceType, String description, String result,
                                          String operatorName, LocalDateTime maintenanceTime,
                                          LocalDate nextMaintenanceDate, String remark, String deviceStatus) {
        static MaintenanceItemResponse from(InspectionInternalClient.MaintenanceItemResponse item) {
            return new MaintenanceItemResponse(item.maintenanceId(), item.deviceId(), item.deviceName(),
                    item.maintenanceType(), item.description(), item.result(), item.operatorName(),
                    item.maintenanceTime(), item.nextMaintenanceDate(), item.remark(), item.deviceStatus());
        }
    }

    public record MaintenanceSaveResponse(Long maintenanceId, Long deviceId, String deviceName,
                                          String maintenanceType, String result, LocalDateTime maintenanceTime,
                                          String deviceStatus) {
        static MaintenanceSaveResponse from(InspectionInternalClient.MaintenanceSaveResponse maintenance) {
            return new MaintenanceSaveResponse(maintenance.maintenanceId(), maintenance.deviceId(),
                    maintenance.deviceName(), maintenance.maintenanceType(), maintenance.result(),
                    maintenance.maintenanceTime(), maintenance.deviceStatus());
        }
    }

    public record UsageRecordPageResponse(int total, List<UsageRecordResponse> items) {
        static UsageRecordPageResponse from(InspectionInternalClient.UsageRecordPageResponse page) {
            return new UsageRecordPageResponse(page.total(),
                    page.items().stream().map(UsageRecordResponse::from).toList());
        }
    }

    public record UsageRecordResponse(Long usageId, Long deviceId, String deviceName, Long examOrderId,
                                      String examOrderNo, String patientName, String doctorName,
                                      LocalDateTime usedAt, String resultStatus, String source, Long doctorId, Long operatorAccountId,
                                      String operatorName, Long completedByAccountId, String completedByName,
                                      LocalDateTime completedAt, Long duration) {
        static UsageRecordResponse from(InspectionInternalClient.UsageRecordSummary record) {
            return new UsageRecordResponse(record.usageId(), record.deviceId(), record.deviceName(),
                    record.examOrderId(), record.examOrderNo(), record.patientName(), record.doctorName(),
                    record.usedAt(), record.resultStatus(), record.source(), record.doctorId(), record.operatorAccountId(),
                    record.operatorName(), record.completedByAccountId(), record.completedByName(),
                    record.completedAt(), record.duration());
        }
    }

    public record DeviceStatisticsResponse(long totalDevices, long usageCount, long enabledDevices, long maintenanceDevices,
                                           long abnormalDevices, double usageRate, long maintenanceCount,
                                           long abnormalCount, List<TopDeviceResponse> topDevices) {
        static DeviceStatisticsResponse from(InspectionInternalClient.DeviceStatisticsResponse statistics) {
            return new DeviceStatisticsResponse(statistics.totalDevices(), statistics.usageCount(),
                    statistics.enabledDevices(), statistics.maintenanceDevices(), statistics.abnormalDevices(),
                    statistics.usageRate(), statistics.maintenanceCount(), statistics.abnormalCount(),
                    statistics.topDevices().stream().map(TopDeviceResponse::from).toList());
        }
    }

    public record TopDeviceResponse(Long deviceId, String deviceName, long usageCount) {
        static TopDeviceResponse from(InspectionInternalClient.TopDeviceSummary device) {
            return new TopDeviceResponse(device.deviceId(), device.deviceName(), device.usageCount());
        }
    }

    public record StatisticsOverviewResponse(long visitCount, long completedVisitCount, long prescriptionCount,
                                             long examOrderCount, long labOrderCount, long pharmacyDispenseCount,
                                             long deviceUsageCount, long highRiskCount) {
        static StatisticsOverviewResponse from(AdminFacadeService.StatisticsOverview statistics) {
            return new StatisticsOverviewResponse(statistics.visitCount(), statistics.completedVisitCount(),
                    statistics.prescriptionCount(), statistics.examOrderCount(), statistics.labOrderCount(),
                    statistics.pharmacyDispenseCount(), statistics.deviceUsageCount(), statistics.highRiskCount());
        }
    }

    public record VisitTrendResponse(String unit, List<String> labels, List<TrendSeriesResponse> series) {
        static VisitTrendResponse from(RegistrationInternalClient.VisitTrendStatistics statistics) {
            return new VisitTrendResponse(statistics.unit(), statistics.labels(),
                    statistics.series().stream().map(TrendSeriesResponse::from).toList());
        }
    }

    public record TrendSeriesResponse(String name, List<Long> data) {
        static TrendSeriesResponse from(RegistrationInternalClient.TrendSeries series) {
            return new TrendSeriesResponse(series.name(), series.data());
        }
    }

    public record DepartmentStatisticsResponse(List<DepartmentStatisticsItemResponse> items) {
        static DepartmentStatisticsResponse from(AdminFacadeService.StatisticsDepartmentPage page) {
            return new DepartmentStatisticsResponse(page.items().stream()
                    .map(DepartmentStatisticsItemResponse::from)
                    .toList());
        }
    }

    public record DepartmentStatisticsItemResponse(Long departmentId, String departmentName, long visitCount,
                                                   long completedVisitCount, long prescriptionCount,
                                                   long examOrderCount, long labOrderCount) {
        static DepartmentStatisticsItemResponse from(AdminFacadeService.StatisticsDepartmentItem item) {
            return new DepartmentStatisticsItemResponse(item.departmentId(), item.departmentName(), item.visitCount(),
                    item.completedVisitCount(), item.prescriptionCount(), item.examOrderCount(), item.labOrderCount());
        }
    }

    public record DoctorStatisticsResponse(List<DoctorStatisticsItemResponse> items) {
        static DoctorStatisticsResponse from(AdminFacadeService.StatisticsDoctorPage page) {
            return new DoctorStatisticsResponse(page.items().stream()
                    .map(DoctorStatisticsItemResponse::from)
                    .toList());
        }
    }

    public record DoctorStatisticsItemResponse(Long doctorId, String doctorName, String departmentName,
                                               long visitCount, long completedVisitCount, double completionRate,
                                               long prescriptionCount, long highRiskPrescriptionCount) {
        static DoctorStatisticsItemResponse from(AdminFacadeService.StatisticsDoctorItem item) {
            return new DoctorStatisticsItemResponse(item.doctorId(), item.doctorName(), item.departmentName(),
                    item.visitCount(), item.completedVisitCount(), item.completionRate(), item.prescriptionCount(),
                    item.highRiskPrescriptionCount());
        }
    }

    public record PrescriptionStatisticsResponse(long prescriptionCount, long approvedCount, long rejectedCount,
                                                 long highRiskCount, List<TopDrugResponse> topDrugs) {
        static PrescriptionStatisticsResponse from(PrescriptionInternalClient.PrescriptionStatistics statistics) {
            return new PrescriptionStatisticsResponse(statistics.prescriptionCount(), statistics.approvedCount(),
                    statistics.rejectedCount(), statistics.highRiskCount(),
                    statistics.topDrugs().stream().map(TopDrugResponse::from).toList());
        }
    }

    public record TopDrugResponse(Long drugId, String drugName, long quantity, String unit) {
        static TopDrugResponse from(PrescriptionInternalClient.TopDrugStatistics drug) {
            return new TopDrugResponse(drug.drugId(), drug.drugName(), drug.quantity(), drug.unit());
        }
    }

    public record InspectionStatisticsResponse(long examOrderCount, long examCompletedCount, long labOrderCount,
                                               long labCompletedCount, long abnormalResultCount,
                                               double completionRate) {
        static InspectionStatisticsResponse from(InspectionInternalClient.InspectionStatistics statistics) {
            return new InspectionStatisticsResponse(statistics.examOrderCount(), statistics.examCompletedCount(),
                    statistics.labOrderCount(), statistics.labCompletedCount(), statistics.abnormalResultCount(),
                    statistics.completionRate());
        }
    }

    public record PharmacyStatisticsResponse(long dispenseCount, long returnCount, long inventoryWarningCount,
                                             long nearExpireBatchCount, long expiredBatchCount) {
        static PharmacyStatisticsResponse from(PrescriptionInternalClient.PharmacyStatistics statistics) {
            return new PharmacyStatisticsResponse(statistics.dispenseCount(), statistics.returnCount(),
                    statistics.inventoryWarningCount(), statistics.nearExpireBatchCount(),
                    statistics.expiredBatchCount());
        }
    }

    public record DeviceSimpleStatisticsResponse(long totalDevices, long usageCount, long maintenanceCount,
                                                 long abnormalCount, double usageRate) {
        static DeviceSimpleStatisticsResponse from(InspectionInternalClient.DeviceSimpleStatistics statistics) {
            return new DeviceSimpleStatisticsResponse(statistics.totalDevices(), statistics.usageCount(),
                    statistics.maintenanceCount(), statistics.abnormalCount(), statistics.usageRate());
        }
    }

    public record DrugResponse(Long drugId, String drugName, String specification, Integer stockQuantity,
                               Integer warningThreshold, Boolean enabled, LocalDateTime updatedAt) {
        static DrugResponse from(PrescriptionInternalClient.DrugSummary drug) {
            return new DrugResponse(drug.drugId(), drug.drugName(), drug.specification(), drug.stockQuantity(),
                    drug.warningThreshold(), drug.enabled(), null);
        }
    }

    public record AiCallLogResponse(Long id, String scene, String model, Boolean modelUsed, Boolean mockUsed,
                                    Boolean ragUsed, String requestSummary, String responseSummary,
                                    String errorMessage, Long durationMillis, LocalDateTime createdAt) {
        static AiCallLogResponse from(AiInternalClient.AiCallLogSummary log) {
            return new AiCallLogResponse(log.id(), log.scene(), log.modelName(), log.modelUsed(), log.mockUsed(),
                    log.ragUsed(), log.requestSummary(), log.responseSummary(), log.errorMessage(), log.elapsedMs(),
                    log.createdAt());
        }
    }

    public record AiPromptTemplateResponse(Long id, String scene, String name, String templateContent,
                                           String version, Boolean enabled, LocalDateTime updatedAt) {
        static AiPromptTemplateResponse from(AiInternalClient.AiPromptTemplateSummary template) {
            return new AiPromptTemplateResponse(template.id(), template.scene(), template.name(),
                    template.templateContent(), template.version(), template.enabled(), template.updatedAt());
        }
    }

    public record DiseaseRuleResponse(Long id, String diseaseName, String aliases, String departmentName,
                                      String symptomKeywords, String riskLevel, String dietAdvice,
                                      String lifestyleAdvice, String exerciseAdvice, String medicationNotes,
                                      String followUpReminder, Boolean enabled, LocalDateTime updatedAt) {
        static DiseaseRuleResponse from(AiInternalClient.DiseaseRuleSummary rule) {
            return new DiseaseRuleResponse(rule.id(), rule.diseaseName(), rule.aliases(), rule.departmentName(),
                    rule.symptomKeywords(), rule.riskLevel(), rule.dietAdvice(), rule.lifestyleAdvice(),
                    rule.exerciseAdvice(), rule.medicationNotes(), rule.followUpReminder(), rule.enabled(), null);
        }
    }

    public record ClinicalIndicatorRuleResponse(Long id, String resultType, String itemName, String indicatorName,
                                                String normalRange, String abnormalKeywords, String riskLevel,
                                                String explanation, String suggestion, Boolean enabled,
                                                LocalDateTime updatedAt) {
        static ClinicalIndicatorRuleResponse from(AiInternalClient.ClinicalIndicatorRuleSummary rule) {
            return new ClinicalIndicatorRuleResponse(rule.id(), rule.resultType(), rule.itemName(),
                    rule.indicatorName(), rule.normalRange(), rule.abnormalKeywords(), rule.riskLevel(),
                    rule.explanation(), rule.suggestion(), rule.enabled(), null);
        }
    }

    @GetMapping("/asr-config")
    public Result<AsrDoctorConfigResponse> asrConfig() {
        AiInternalClient.AsrConfigDetail config = adminFacadeService.asrConfig();
        return Result.success(new AsrDoctorConfigResponse(
                config.baseUrl(), config.model(), Boolean.TRUE.equals(config.apiKeyConfigured()), config.sessionToken()));
    }

    public record AsrDoctorConfigResponse(String baseUrl, String model, Boolean apiKeyConfigured, String sessionToken) {
    }

    public record AiConfigSaveRequest(AiRagConfigRequest rag, AiLlmConfigRequest llm,
                                      AiEmbeddingConfigRequest embedding, AiChromaConfigRequest chroma,
                                      AiAsrConfigRequest asr) {
        AiInternalClient.AiConfigSaveRequest toInternal() {
            return new AiInternalClient.AiConfigSaveRequest(
                    llm == null ? null : new AiInternalClient.AiConfigSaveRequest.LlmConfig(
                            llm.enabled(), llm.baseUrl(), llm.apiKey(), llm.model()),
                    embedding == null ? null : new AiInternalClient.AiConfigSaveRequest.EmbeddingConfig(
                            embedding.baseUrl(), embedding.apiKey(), embedding.model()),
                    rag == null ? null : new AiInternalClient.AiConfigSaveRequest.RagConfig(
                            rag.enabled(), rag.topK(), null),
                    chroma == null ? null : new AiInternalClient.AiConfigSaveRequest.ChromaConfig(
                            chroma.baseUrl(), chroma.collectionName()),
                    asr == null ? null : new AiInternalClient.AiConfigSaveRequest.AsrConfig(
                            asr.baseUrl(), asr.apiKey(), asr.model())
            );
        }
    }

    public record AiAsrConfigRequest(String baseUrl, String apiKey, String model) {
    }

    public record AiRagConfigRequest(Boolean enabled, Boolean syncOnStartup, Integer topK) {
    }

    public record AiLlmConfigRequest(Boolean enabled, String baseUrl, String apiKey, String model,
                                     Integer timeoutSeconds) {
    }

    public record AiEmbeddingConfigRequest(String baseUrl, String apiKey, String model, Integer timeoutSeconds) {
    }

    public record AiChromaConfigRequest(String baseUrl, String collectionName) {
    }

    public record AiConfigResponse(RagConfig rag, LlmConfig llm, EmbeddingConfig embedding, ChromaConfig chroma,
                                   AsrConfigResponse asr,
                                   boolean ragPersisted, boolean llmPersisted, boolean embeddingPersisted,
                                   boolean chromaPersisted, boolean asrPersisted) {
        static AiConfigResponse from(AiInternalClient.AiConfigSummary config) {
            return new AiConfigResponse(
                    new RagConfig(Boolean.TRUE.equals(config.ragEnabled()), false, safeInt(config.topK())),
                    new LlmConfig(Boolean.TRUE.equals(config.llmEnabled()), config.llmBaseUrl(),
                            maskConfigured(config.llmApiKeyConfigured()), config.llmModel(), 0),
                    new EmbeddingConfig(config.embeddingBaseUrl(), maskConfigured(config.embeddingApiKeyConfigured()),
                            config.embeddingModel(), 0),
                    new ChromaConfig(config.chromaBaseUrl(), config.chromaCollection()),
                    new AsrConfigResponse(config.asrBaseUrl(), maskConfigured(config.asrApiKeyConfigured()),
                            config.asrModel()),
                    false,
                    false,
                    false,
                    false,
                    Boolean.TRUE.equals(config.asrApiKeyConfigured())
            );
        }
    }

    public record AsrConfigResponse(String baseUrl, String apiKeyMasked, String model) {
    }

    public record RagConfig(boolean enabled, boolean syncOnStartup, int topK) {
    }

    public record LlmConfig(boolean enabled, String baseUrl, String apiKeyMasked, String model, int timeoutSeconds) {
    }

    public record EmbeddingConfig(String baseUrl, String apiKeyMasked, String model, int timeoutSeconds) {
    }

    public record ChromaConfig(String baseUrl, String collectionName) {
    }

    private static BigDecimal toDecimal(String value) {
        if (value == null || value.isBlank()) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException ex) {
            return BigDecimal.ZERO;
        }
    }

    private static int safeInt(Integer value) {
        return value == null ? 0 : value;
    }

    private static String maskConfigured(Boolean configured) {
        return Boolean.TRUE.equals(configured) ? "********" : "";
    }
}

