package com.cloudbrain.labresult.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.labresult.dto.LabResultResponse;
import com.cloudbrain.labresult.service.LabResultService;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.service.CurrentPatientService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/lab-result")
public class LabResultController {

    private final CurrentPatientService currentPatientService;
    private final LabResultService labResultService;

    public LabResultController(CurrentPatientService currentPatientService,
                               LabResultService labResultService) {
        this.currentPatientService = currentPatientService;
        this.labResultService = labResultService;
    }

    @GetMapping("/list")
    public Result<List<LabResultResponse>> list(@RequestHeader(value = "Authorization", required = false) String authorization) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(labResultService.list(patient));
    }

    @GetMapping("/detail/{labId}")
    public Result<LabResultResponse> detail(@RequestHeader(value = "Authorization", required = false) String authorization,
                                            @PathVariable Long labId) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(labResultService.detail(patient, labId));
    }
}
