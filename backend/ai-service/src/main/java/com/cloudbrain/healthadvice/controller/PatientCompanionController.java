package com.cloudbrain.healthadvice.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.healthadvice.dto.CompanionPlanRequest;
import com.cloudbrain.healthadvice.dto.CompanionPlanResponse;
import com.cloudbrain.healthadvice.service.HealthCompanionService;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.service.CurrentPatientService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ai/patient/companion")
public class PatientCompanionController {

    private final CurrentPatientService currentPatientService;
    private final HealthCompanionService healthCompanionService;

    public PatientCompanionController(CurrentPatientService currentPatientService,
                                      HealthCompanionService healthCompanionService) {
        this.currentPatientService = currentPatientService;
        this.healthCompanionService = healthCompanionService;
    }

    @PostMapping("/plan")
    public Result<CompanionPlanResponse> plan(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody(required = false) CompanionPlanRequest request) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(healthCompanionService.generate(patient, request));
    }
}

