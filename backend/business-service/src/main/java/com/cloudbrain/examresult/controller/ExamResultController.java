package com.cloudbrain.examresult.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.examresult.dto.ExamResultResponse;
import com.cloudbrain.examresult.service.ExamResultService;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.service.CurrentPatientService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/exam-result")
public class ExamResultController {

    private final CurrentPatientService currentPatientService;
    private final ExamResultService examResultService;

    public ExamResultController(CurrentPatientService currentPatientService,
                                ExamResultService examResultService) {
        this.currentPatientService = currentPatientService;
        this.examResultService = examResultService;
    }

    @GetMapping("/list")
    public Result<List<ExamResultResponse>> list(@RequestHeader(value = "Authorization", required = false) String authorization) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(examResultService.list(patient));
    }

    @GetMapping("/detail/{examId}")
    public Result<ExamResultResponse> detail(@RequestHeader(value = "Authorization", required = false) String authorization,
                                             @PathVariable Long examId) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(examResultService.detail(patient, examId));
    }

    @PostMapping("/mock-sync")
    public Result<ExamResultResponse> mockSync(@RequestHeader(value = "Authorization", required = false) String authorization) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(examResultService.mockSync(patient));
    }
}
