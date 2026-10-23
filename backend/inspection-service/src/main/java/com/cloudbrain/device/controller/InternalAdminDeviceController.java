package com.cloudbrain.device.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.device.service.MedicalDeviceManagementService;
import com.cloudbrain.device.service.MedicalDeviceManagementService.DeviceCategoryResponse;
import com.cloudbrain.device.service.MedicalDeviceManagementService.DeviceCategorySaveRequest;
import com.cloudbrain.device.service.MedicalDeviceManagementService.DeviceCategorySaveResponse;
import com.cloudbrain.device.service.MedicalDeviceManagementService.DeviceCategoryStatusRequest;
import com.cloudbrain.device.service.MedicalDeviceManagementService.DeviceCategoryStatusResponse;
import com.cloudbrain.device.service.MedicalDeviceManagementService.DeviceDetailResponse;
import com.cloudbrain.device.service.MedicalDeviceManagementService.DevicePageResponse;
import com.cloudbrain.device.service.MedicalDeviceManagementService.DeviceSaveRequest;
import com.cloudbrain.device.service.MedicalDeviceManagementService.DeviceSaveResponse;
import com.cloudbrain.device.service.MedicalDeviceManagementService.DeviceStatisticsResponse;
import com.cloudbrain.device.service.MedicalDeviceManagementService.DeviceStatusRequest;
import com.cloudbrain.device.service.MedicalDeviceManagementService.DeviceStatusResponse;
import com.cloudbrain.device.service.MedicalDeviceManagementService.MaintenanceListResponse;
import com.cloudbrain.device.service.MedicalDeviceManagementService.MaintenanceSaveRequest;
import com.cloudbrain.device.service.MedicalDeviceManagementService.MaintenanceSaveResponse;
import com.cloudbrain.device.service.MedicalDeviceManagementService.UsageRecordPageResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/internal/admin/devices")
public class InternalAdminDeviceController {

    private final MedicalDeviceManagementService service;

    public InternalAdminDeviceController(MedicalDeviceManagementService service) {
        this.service = service;
    }

    @GetMapping("/categories")
    public Result<List<DeviceCategoryResponse>> categories(@RequestParam(required = false) Boolean enabled) {
        return Result.success(service.categories(enabled));
    }

    @PostMapping("/category/save")
    public Result<DeviceCategorySaveResponse> saveCategory(@RequestBody DeviceCategorySaveRequest request) {
        return Result.success(service.saveCategory(request));
    }

    @PostMapping("/category/status")
    public Result<DeviceCategoryStatusResponse> updateCategoryStatus(@RequestBody DeviceCategoryStatusRequest request) {
        return Result.success(service.updateCategoryStatus(request));
    }

    @GetMapping
    public Result<DevicePageResponse> devices(@RequestParam(required = false) String keyword,
                                              @RequestParam(required = false) Long categoryId,
                                              @RequestParam(required = false) Long departmentId,
                                              @RequestParam(required = false) String status,
                                              @RequestParam(required = false) String groupCode,
                                              @RequestParam(required = false) Integer page,
                                              @RequestParam(required = false) Integer pageSize) {
        return Result.success(service.devices(keyword, categoryId, departmentId, status, groupCode, page, pageSize));
    }

    @GetMapping("/groups")
    public Result<List<MedicalDeviceManagementService.DeviceGroupResponse>> groups(
            @RequestParam(required = false) String kind) {
        return Result.success(service.groups(kind));
    }

    @GetMapping("/{deviceId}")
    public Result<DeviceDetailResponse> device(@PathVariable Long deviceId) {
        return Result.success(service.device(deviceId));
    }

    @PostMapping("/save")
    public Result<DeviceSaveResponse> saveDevice(@RequestBody DeviceSaveRequest request) {
        return Result.success(service.saveDevice(request));
    }

    @PostMapping("/status")
    public Result<DeviceStatusResponse> updateDeviceStatus(@RequestBody DeviceStatusRequest request) {
        return Result.success(service.updateDeviceStatus(request));
    }

    @GetMapping("/maintenance/list")
    public Result<MaintenanceListResponse> maintenanceList(@RequestParam(required = false) Long deviceId) {
        return Result.success(service.maintenanceList(deviceId));
    }

    @PostMapping("/maintenance/save")
    public Result<MaintenanceSaveResponse> saveMaintenance(@RequestBody MaintenanceSaveRequest request) {
        return Result.success(service.saveMaintenance(request));
    }

    @GetMapping("/usage-records")
    public Result<UsageRecordPageResponse> usageRecords(@RequestParam(required = false) Long deviceId,
                                                        @RequestParam(required = false) LocalDate startDate,
                                                        @RequestParam(required = false) LocalDate endDate,
                                                        @RequestParam(required = false) String patientName,
                                                        @RequestParam(required = false) Integer page,
                                                        @RequestParam(required = false) Integer pageSize) {
        return Result.success(service.usageRecords(deviceId, startDate, endDate, patientName, page, pageSize));
    }

    @GetMapping("/statistics")
    public Result<DeviceStatisticsResponse> statistics(@RequestParam(required = false) LocalDate startDate,
                                                       @RequestParam(required = false) LocalDate endDate,
                                                       @RequestParam(required = false) Long departmentId,
                                                       @RequestParam(required = false) Long categoryId) {
        return Result.success(service.statistics(startDate, endDate, departmentId, categoryId));
    }
}
