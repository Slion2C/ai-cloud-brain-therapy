package com.cloudbrain.healthadvice.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.healthadvice.dto.HealthAdviceResponse;
import com.cloudbrain.healthadvice.service.HealthAdviceService;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.service.CurrentPatientService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/health-advice")
public class HealthAdviceController {

    private final CurrentPatientService currentPatientService;
    private final HealthAdviceService healthAdviceService;

    public HealthAdviceController(CurrentPatientService currentPatientService,
                                  HealthAdviceService healthAdviceService) {
        this.currentPatientService = currentPatientService;
        this.healthAdviceService = healthAdviceService;
    }

    @GetMapping("/latest")
    public Result<HealthAdviceResponse> latest(@RequestHeader(value = "Authorization", required = false) String authorization) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(healthAdviceService.latest(patient));
    }
}
