package com.cloudbrain.statistics.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.common.internal.client.ChartResponse;
import com.cloudbrain.common.internal.client.ChartResponse.ChartSeries;
import com.cloudbrain.device.service.MedicalDeviceManagementService;
import com.cloudbrain.statistics.service.InspectionStatisticsService;
import com.cloudbrain.statistics.service.InspectionStatisticsService.InspectionStatistics;
import com.cloudbrain.statistics.service.InspectionStatisticsService.OverviewStatistics;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/internal/admin/statistics")
public class InternalAdminInspectionStatisticsController {

    private final InspectionStatisticsService inspectionService;
    private final MedicalDeviceManagementService deviceService;

    public InternalAdminInspectionStatisticsController(InspectionStatisticsService inspectionService,
                                                       MedicalDeviceManagementService deviceService) {
        this.inspectionService = inspectionService;
        this.deviceService = deviceService;
    }

    @GetMapping("/overview")
    public Result<OverviewStatistics> overview(@RequestParam(required = false) LocalDate startDate,
                                               @RequestParam(required = false) LocalDate endDate,
                                               @RequestParam(required = false) Long departmentId,
                                               @RequestParam(required = false) Long doctorId) {
        return Result.success(inspectionService.overview(startDate, endDate, departmentId, doctorId));
    }

    @GetMapping("/inspection")
    public Result<InspectionStatistics> inspection(@RequestParam(required = false) LocalDate startDate,
                                                   @RequestParam(required = false) LocalDate endDate,
                                                   @RequestParam(required = false) Long departmentId,
                                                   @RequestParam(required = false) Long doctorId) {
        return Result.success(inspectionService.inspection(startDate, endDate, departmentId, doctorId));
    }

    @GetMapping("/devices")
    public Result<DeviceStatistics> devices(@RequestParam(required = false) LocalDate startDate,
                                            @RequestParam(required = false) LocalDate endDate,
                                            @RequestParam(required = false) Long departmentId) {
        var statistics = deviceService.statistics(startDate, endDate, departmentId, null);
        return Result.success(new DeviceStatistics(statistics.totalDevices(), statistics.usageCount(),
                statistics.maintenanceCount(), statistics.abnormalCount(), statistics.usageRate()));
    }

    @GetMapping("/charts/device-usage")
    public Result<ChartResponse> deviceUsageChart(@RequestParam(required = false) LocalDate startDate,
                                                  @RequestParam(required = false) LocalDate endDate,
                                                  @RequestParam(required = false) Long departmentId,
                                                  @RequestParam(required = false) Long categoryId) {
        var statistics = deviceService.statistics(startDate, endDate, departmentId, categoryId);
        List<String> labels = statistics.topDevices().stream()
                .map(MedicalDeviceManagementService.TopDeviceResponse::deviceName)
                .toList();
        List<Long> data = statistics.topDevices().stream()
                .map(MedicalDeviceManagementService.TopDeviceResponse::usageCount)
                .toList();
        List<ChartSeries> series = data.isEmpty()
                ? List.of()
                : List.of(new ChartSeries("使用次数", data));
        return Result.success(new ChartResponse("设备使用量", "BAR", "次", labels, series));
    }

    public record DeviceStatistics(long totalDevices, long usageCount, long maintenanceCount,
                                   long abnormalCount, double usageRate) {
    }
}
