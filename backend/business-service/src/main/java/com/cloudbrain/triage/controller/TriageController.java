package com.cloudbrain.triage.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.service.CurrentPatientService;
import com.cloudbrain.triage.dto.TriageConsultRequest;
import com.cloudbrain.triage.dto.TriageResultResponse;
import com.cloudbrain.triage.service.TriageService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/triage")
public class TriageController {

    private final CurrentPatientService currentPatientService;
    private final TriageService triageService;

    public TriageController(CurrentPatientService currentPatientService,
                            TriageService triageService) {
        this.currentPatientService = currentPatientService;
        this.triageService = triageService;
    }

    @PostMapping("/consult")
    public Result<TriageResultResponse> consult(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @Valid @RequestBody TriageConsultRequest request) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(triageService.confirm(patient, request));
    }

    @GetMapping("/result/{triageId}")
    public Result<TriageResultResponse> result(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long triageId) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(triageService.getResult(patient, triageId));
    }

    @GetMapping("/history")
    public Result<List<TriageResultResponse>> history(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(triageService.history(patient));
    }
}