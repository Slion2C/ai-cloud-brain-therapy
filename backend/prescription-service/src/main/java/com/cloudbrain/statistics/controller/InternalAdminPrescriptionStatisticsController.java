package com.cloudbrain.statistics.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.common.internal.client.ChartResponse;
import com.cloudbrain.statistics.service.PrescriptionStatisticsService;
import com.cloudbrain.statistics.service.PrescriptionStatisticsService.DoctorPrescriptionStatistics;
import com.cloudbrain.statistics.service.PrescriptionStatisticsService.OverviewStatistics;
import com.cloudbrain.statistics.service.PrescriptionStatisticsService.PharmacyStatistics;
import com.cloudbrain.statistics.service.PrescriptionStatisticsService.PrescriptionStatistics;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/internal/admin/statistics")
public class InternalAdminPrescriptionStatisticsController {

    private final PrescriptionStatisticsService service;

    public InternalAdminPrescriptionStatisticsController(PrescriptionStatisticsService service) {
        this.service = service;
    }

    @GetMapping("/overview")
    public Result<OverviewStatistics> overview(@RequestParam(required = false) LocalDate startDate,
                                               @RequestParam(required = false) LocalDate endDate,
                                               @RequestParam(required = false) Long departmentId,
                                               @RequestParam(required = false) Long doctorId) {
        return Result.success(service.overview(startDate, endDate, departmentId, doctorId));
    }

    @GetMapping("/prescriptions")
    public Result<PrescriptionStatistics> prescriptions(@RequestParam(required = false) LocalDate startDate,
                                                        @RequestParam(required = false) LocalDate endDate,
                                                        @RequestParam(required = false) Long departmentId,
                                                        @RequestParam(required = false) Long doctorId) {
        return Result.success(service.prescriptions(startDate, endDate, departmentId, doctorId));
    }

    @GetMapping("/pharmacy")
    public Result<PharmacyStatistics> pharmacy(@RequestParam(required = false) LocalDate startDate,
                                               @RequestParam(required = false) LocalDate endDate) {
        return Result.success(service.pharmacy(startDate, endDate));
    }

    @GetMapping("/doctors")
    public Result<DoctorPrescriptionStatistics> doctors(@RequestParam(required = false) LocalDate startDate,
                                                        @RequestParam(required = false) LocalDate endDate,
                                                        @RequestParam(required = false) Long departmentId,
                                                        @RequestParam(required = false) Long doctorId) {
        return Result.success(service.doctors(startDate, endDate, departmentId, doctorId));
    }

    @GetMapping("/charts/prescription-risk")
    public Result<ChartResponse> prescriptionRiskChart(@RequestParam(required = false) LocalDate startDate,
                                                       @RequestParam(required = false) LocalDate endDate,
                                                       @RequestParam(required = false) Long departmentId,
                                                       @RequestParam(required = false) Long doctorId) {
        return Result.success(service.prescriptionRiskChart(startDate, endDate, departmentId, doctorId));
    }
}
