package com.cloudbrain.doctor.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.dto.DoctorLoginRequest;
import com.cloudbrain.doctor.dto.DoctorLoginResponse;
import com.cloudbrain.doctor.dto.DoctorResponse;
import com.cloudbrain.doctor.dto.DoctorStatisticsResponse;
import com.cloudbrain.doctor.dto.DoctorWorkbenchResponse;
import com.cloudbrain.doctor.repository.DoctorRepository;
import com.cloudbrain.doctor.service.CurrentDoctorService;
import com.cloudbrain.doctor.service.DoctorAuthService;
import com.cloudbrain.doctor.service.DoctorWorkbenchService;
import jakarta.validation.Valid;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Comparator;
import java.util.List;

@RestController
@RequestMapping("/api/doctor")
public class DoctorController {

    private final DoctorRepository doctorRepository;
    private final DoctorAuthService doctorAuthService;
    private final CurrentDoctorService currentDoctorService;
    private final DoctorWorkbenchService doctorWorkbenchService;

    public DoctorController(DoctorRepository doctorRepository,
                            DoctorAuthService doctorAuthService,
                            CurrentDoctorService currentDoctorService,
                            DoctorWorkbenchService doctorWorkbenchService) {
        this.doctorRepository = doctorRepository;
        this.doctorAuthService = doctorAuthService;
        this.currentDoctorService = currentDoctorService;
        this.doctorWorkbenchService = doctorWorkbenchService;
    }

    @PostMapping("/login")
    public Result<DoctorLoginResponse> login(@Valid @RequestBody DoctorLoginRequest request) {
        return Result.success(doctorAuthService.login(request));
    }

    @GetMapping("/today-statistics")
    public Result<DoctorStatisticsResponse> todayStatistics(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) String roleId) {
        currentDoctorService.requireDoctor(authorization);
        return Result.success(doctorWorkbenchService.statistics(roleId));
    }

    @GetMapping("/workbench")
    public Result<DoctorWorkbenchResponse> workbench(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) String roleId) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(doctorWorkbenchService.workbench(account, roleId));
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
}
