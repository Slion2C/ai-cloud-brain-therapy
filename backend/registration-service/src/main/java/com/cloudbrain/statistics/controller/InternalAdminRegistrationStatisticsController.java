package com.cloudbrain.statistics.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.common.internal.client.ChartResponse;
import com.cloudbrain.statistics.service.RegistrationStatisticsService;
import com.cloudbrain.statistics.service.RegistrationStatisticsService.DepartmentStatistics;
import com.cloudbrain.statistics.service.RegistrationStatisticsService.DoctorStatistics;
import com.cloudbrain.statistics.service.RegistrationStatisticsService.OverviewStatistics;
import com.cloudbrain.statistics.service.RegistrationStatisticsService.VisitTrendStatistics;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/internal/admin/statistics")
public class InternalAdminRegistrationStatisticsController {

    private final RegistrationStatisticsService service;

    public InternalAdminRegistrationStatisticsController(RegistrationStatisticsService service) {
        this.service = service;
    }

    @GetMapping("/overview")
    public Result<OverviewStatistics> overview(@RequestParam(required = false) LocalDate startDate,
                                               @RequestParam(required = false) LocalDate endDate,
                                               @RequestParam(required = false) Long departmentId,
                                               @RequestParam(required = false) Long doctorId) {
        return Result.success(service.overview(startDate, endDate, departmentId, doctorId));
    }

    @GetMapping("/visits/trend")
    public Result<VisitTrendStatistics> visitTrend(@RequestParam(required = false) LocalDate startDate,
                                                   @RequestParam(required = false) LocalDate endDate,
                                                   @RequestParam(required = false) Long departmentId,
                                                   @RequestParam(required = false) Long doctorId,
                                                   @RequestParam(required = false) String granularity) {
        return Result.success(service.visitTrend(startDate, endDate, departmentId, doctorId, granularity));
    }

    @GetMapping("/departments")
    public Result<DepartmentStatistics> departments(@RequestParam(required = false) LocalDate startDate,
                                                    @RequestParam(required = false) LocalDate endDate,
                                                    @RequestParam(required = false) Long departmentId,
                                                    @RequestParam(required = false) Long doctorId) {
        return Result.success(service.departments(startDate, endDate, departmentId, doctorId));
    }

    @GetMapping("/doctors")
    public Result<DoctorStatistics> doctors(@RequestParam(required = false) LocalDate startDate,
                                            @RequestParam(required = false) LocalDate endDate,
                                            @RequestParam(required = false) Long departmentId,
                                            @RequestParam(required = false) Long doctorId) {
        return Result.success(service.doctors(startDate, endDate, departmentId, doctorId));
    }

    @GetMapping("/charts/visit-trend")
    public Result<ChartResponse> visitTrendChart(@RequestParam(required = false) LocalDate startDate,
                                                 @RequestParam(required = false) LocalDate endDate,
                                                 @RequestParam(required = false) Long departmentId,
                                                 @RequestParam(required = false) Long doctorId) {
        return Result.success(service.visitTrendChart(startDate, endDate, departmentId, doctorId));
    }

    @GetMapping("/charts/department-distribution")
    public Result<ChartResponse> departmentDistributionChart(@RequestParam(required = false) LocalDate startDate,
                                                             @RequestParam(required = false) LocalDate endDate,
                                                             @RequestParam(required = false) Long departmentId,
                                                             @RequestParam(required = false) Long doctorId) {
        return Result.success(service.departmentDistributionChart(startDate, endDate, departmentId, doctorId));
    }

    @GetMapping("/charts/doctor-ranking")
    public Result<ChartResponse> doctorRankingChart(@RequestParam(required = false) LocalDate startDate,
                                                    @RequestParam(required = false) LocalDate endDate,
                                                    @RequestParam(required = false) Long departmentId,
                                                    @RequestParam(required = false) Long doctorId,
                                                    @RequestParam(required = false) Integer limit) {
        return Result.success(service.doctorRankingChart(startDate, endDate, departmentId, doctorId, limit));
    }
}
