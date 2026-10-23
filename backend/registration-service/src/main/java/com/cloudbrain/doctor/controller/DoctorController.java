package com.cloudbrain.doctor.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.dto.DoctorDetailResponse;
import com.cloudbrain.doctor.dto.DoctorResponse;
import com.cloudbrain.doctor.dto.DoctorScheduleResponse;
import com.cloudbrain.doctor.dto.DoctorStatisticsResponse;
import com.cloudbrain.doctor.dto.DoctorWorkbenchResponse;
import com.cloudbrain.doctor.repository.DoctorRepository;
import com.cloudbrain.doctor.service.CurrentDoctorService;
import com.cloudbrain.doctor.service.DoctorWorkbenchService;
import com.cloudbrain.registration.repository.DoctorScheduleRepository;
import com.cloudbrain.registration.service.RegistrationService;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

@RestController
@RequestMapping("/api/doctor")
public class DoctorController {

    private final DoctorRepository doctorRepository;
    private final CurrentDoctorService currentDoctorService;
    private final DoctorWorkbenchService doctorWorkbenchService;
    private final DoctorScheduleRepository doctorScheduleRepository;
    private final RegistrationService registrationService;

    public DoctorController(DoctorRepository doctorRepository,
                            CurrentDoctorService currentDoctorService,
                            DoctorWorkbenchService doctorWorkbenchService,
                            DoctorScheduleRepository doctorScheduleRepository,
                            RegistrationService registrationService) {
        this.doctorRepository = doctorRepository;
        this.currentDoctorService = currentDoctorService;
        this.doctorWorkbenchService = doctorWorkbenchService;
        this.doctorScheduleRepository = doctorScheduleRepository;
        this.registrationService = registrationService;
    }

    @GetMapping("/today-statistics")
    public Result<DoctorStatisticsResponse> todayStatistics(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) String roleId) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(doctorWorkbenchService.statistics(account, roleId));
    }

    @GetMapping("/workbench")
    public Result<DoctorWorkbenchResponse> workbench(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) String roleId) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(doctorWorkbenchService.workbench(account, roleId));
    }

    @GetMapping("/my-schedule")
    public Result<List<DoctorScheduleResponse>> mySchedule(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        // Only outpatient doctors use registration schedules. Other clinical
        // roles have their own order/dispensing queues.
        if (!"doctor".equals(account.getRoleId()) || account.getLinkedDoctor() == null) {
            return Result.success(List.of());
        }
        List<DoctorScheduleResponse> schedules = doctorScheduleRepository
                .findByDoctorIdAndScheduleDate(account.getLinkedDoctor().getId(), LocalDate.now())
                .stream()
                .map(DoctorScheduleResponse::from)
                .toList();
        return Result.success(schedules);
    }

    @GetMapping("/list")
    @Transactional(readOnly = true)
    public Result<List<DoctorResponse>> list(@RequestParam(required = false) Long departmentId) {
        List<DoctorResponse> doctors = (departmentId == null
                ? doctorRepository.findAll().stream()
                : doctorRepository.findByDepartmentIdAndEnabledTrue(departmentId).stream())
                .filter(doctor -> Boolean.TRUE.equals(doctor.getEnabled()))
                .sorted(Comparator.comparing(doctor -> doctor.getId()))
                .map(DoctorResponse::of)
                .toList();
        return Result.success(doctors);
    }

    @GetMapping("/{doctorId}")
    public Result<DoctorDetailResponse> detail(@PathVariable Long doctorId,
                                               @RequestParam(required = false) String visitDate) {
        return Result.success(registrationService.doctorDetail(doctorId, visitDate));
    }
}
