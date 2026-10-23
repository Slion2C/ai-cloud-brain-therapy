package com.cloudbrain.prescription.controller;

import com.cloudbrain.ai.stream.SseStreamService;
import com.cloudbrain.common.Result;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.service.CurrentDoctorService;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.service.CurrentPatientService;
import com.cloudbrain.prescription.dto.PrescriptionCheckRequest;
import com.cloudbrain.prescription.dto.PrescriptionCheckResponse;
import com.cloudbrain.prescription.dto.PrescriptionCreateRequest;
import com.cloudbrain.prescription.dto.PrescriptionResponse;
import com.cloudbrain.prescription.service.PrescriptionService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.util.List;

@RestController
@RequestMapping("/api/prescription")
public class PrescriptionController {

    private final CurrentPatientService currentPatientService;
    private final CurrentDoctorService currentDoctorService;
    private final PrescriptionService prescriptionService;
    private final SseStreamService sseStreamService;

    public PrescriptionController(CurrentPatientService currentPatientService,
                                  CurrentDoctorService currentDoctorService,
                                  PrescriptionService prescriptionService,
                                  SseStreamService sseStreamService) {
        this.currentPatientService = currentPatientService;
        this.currentDoctorService = currentDoctorService;
        this.prescriptionService = prescriptionService;
        this.sseStreamService = sseStreamService;
    }

    @GetMapping("/list")
    public Result<List<PrescriptionResponse>> list(@RequestHeader(value = "Authorization", required = false) String authorization) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(prescriptionService.list(patient));
    }

    @GetMapping("/detail/{prescriptionId}")
    public Result<PrescriptionResponse> detail(@RequestHeader(value = "Authorization", required = false) String authorization,
                                               @PathVariable Long prescriptionId) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(prescriptionService.detail(patient, prescriptionId));
    }

    @PostMapping("/check")
    public Result<PrescriptionCheckResponse> check(@RequestHeader(value = "Authorization", required = false) String authorization,
                                                   @RequestBody PrescriptionCheckRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(prescriptionService.check(account, request));
    }

    @PostMapping(path = "/check/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public StreamingResponseBody checkStream(@RequestHeader(value = "Authorization", required = false) String authorization,
                                  @RequestBody PrescriptionCheckRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return sseStreamService.stream(
                () -> prescriptionService.check(account, request),
                result -> String.join("\n", result.riskLevel(), result.reviewResult(), result.reviewSuggestion())
        );
    }

    @PostMapping("/create")
    public Result<PrescriptionResponse> create(@RequestHeader(value = "Authorization", required = false) String authorization,
                                               @RequestBody PrescriptionCreateRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(prescriptionService.create(account, request));
    }

    @GetMapping("/doctor/detail/{prescriptionId}")
    public Result<PrescriptionResponse> doctorDetail(@RequestHeader(value = "Authorization", required = false) String authorization,
                                                     @PathVariable Long prescriptionId) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(prescriptionService.doctorDetail(account, prescriptionId));
    }
}

