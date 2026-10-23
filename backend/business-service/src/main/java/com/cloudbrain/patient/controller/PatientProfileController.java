package com.cloudbrain.patient.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.dto.HealthTrendResponse;
import com.cloudbrain.patient.dto.HomeSummaryResponse;
import com.cloudbrain.patient.dto.PatientInfoResponse;
import com.cloudbrain.patient.dto.PatientInfoUpdateRequest;
import com.cloudbrain.patient.service.CurrentPatientService;
import com.cloudbrain.patient.service.PatientProfileService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/patient")
public class PatientProfileController {

    private final CurrentPatientService currentPatientService;
    private final PatientProfileService patientProfileService;

    public PatientProfileController(CurrentPatientService currentPatientService,
                                    PatientProfileService patientProfileService) {
        this.currentPatientService = currentPatientService;
        this.patientProfileService = patientProfileService;
    }

    @GetMapping("/info")
    public Result<PatientInfoResponse> info(@RequestHeader(value = "Authorization", required = false) String authorization) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(patientProfileService.getInfo(patient));
    }

    @PutMapping("/info")
    public Result<PatientInfoResponse> updateInfo(@RequestHeader(value = "Authorization", required = false) String authorization,
                                                  @Valid @RequestBody PatientInfoUpdateRequest request) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(patientProfileService.updateInfo(patient, request));
    }

    @GetMapping("/home/summary")
    public Result<HomeSummaryResponse> homeSummary(@RequestHeader(value = "Authorization", required = false) String authorization) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(patientProfileService.getHomeSummary(patient));
    }

    @GetMapping("/health-trend")
    public Result<List<HealthTrendResponse>> healthTrend(@RequestHeader(value = "Authorization", required = false) String authorization) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(patientProfileService.getHealthTrend(patient));
    }
}
