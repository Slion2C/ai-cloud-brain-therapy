package com.cloudbrain.prescription.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.common.security.SensitiveDataRedactor;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.service.CurrentDoctorService;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.service.CurrentPatientService;
import com.cloudbrain.prescription.dto.PrescriptionCheckRequest;
import com.cloudbrain.prescription.dto.PrescriptionCheckResponse;
import com.cloudbrain.prescription.dto.PrescriptionCreateRequest;
import com.cloudbrain.prescription.dto.PrescriptionGenerateRequest;
import com.cloudbrain.prescription.dto.PrescriptionGenerateResponse;
import com.cloudbrain.prescription.dto.PrescriptionResponse;
import com.cloudbrain.prescription.service.PrescriptionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

@RestController
@RequestMapping("/api/prescription")
public class PrescriptionController {

    private static final Logger log = LoggerFactory.getLogger(PrescriptionController.class);

    private final CurrentPatientService currentPatientService;
    private final CurrentDoctorService currentDoctorService;
    private final PrescriptionService prescriptionService;
    private final ObjectMapper objectMapper;

    public PrescriptionController(CurrentPatientService currentPatientService,
                                  CurrentDoctorService currentDoctorService,
                                  PrescriptionService prescriptionService,
                                  ObjectMapper objectMapper) {
        this.currentPatientService = currentPatientService;
        this.currentDoctorService = currentDoctorService;
        this.prescriptionService = prescriptionService;
        this.objectMapper = objectMapper;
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
        return outputStream -> {
            try {
                writeEvent(outputStream, "start", objectMapper.writeValueAsString(new StreamMessage("处方审核开始")));
                PrescriptionCheckResponse result = prescriptionService.check(account, request);
                writeEvent(outputStream, "delta", objectMapper.writeValueAsString(new DeltaMessage(
                        String.join("\n", result.riskLevel(), result.reviewResult(), result.reviewSuggestion())
                )));
                writeEvent(outputStream, "final", objectMapper.writeValueAsString(Result.success(result)));
                writeEvent(outputStream, "done", objectMapper.writeValueAsString(new StreamMessage("done")));
            } catch (Exception exception) {
                log.warn("Prescription stream check failed: type={}, message={}",
                        exception.getClass().getName(), SensitiveDataRedactor.redact(exception.getMessage()));
                String message = exception.getMessage() == null || exception.getMessage().isBlank()
                        ? "处方审核失败"
                        : SensitiveDataRedactor.redact(exception.getMessage());
                writeEvent(outputStream, "error", objectMapper.writeValueAsString(new StreamErrorMessage(message)));
                writeEvent(outputStream, "done", objectMapper.writeValueAsString(new StreamMessage("done")));
            }
        };
    }

    @PostMapping("/create")
    public Result<PrescriptionResponse> create(@RequestHeader(value = "Authorization", required = false) String authorization,
                                               @RequestBody PrescriptionCreateRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(prescriptionService.create(account, request));
    }

    @PostMapping("/generate")
    public Result<PrescriptionGenerateResponse> generate(@RequestHeader(value = "Authorization", required = false) String authorization,
                                                         @RequestBody PrescriptionGenerateRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(prescriptionService.generate(account, request));
    }

    @GetMapping("/doctor/detail/{prescriptionId}")
    public Result<PrescriptionResponse> doctorDetail(@RequestHeader(value = "Authorization", required = false) String authorization,
                                                     @PathVariable Long prescriptionId) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(prescriptionService.doctorDetail(account, prescriptionId));
    }

    @GetMapping("/doctor/by-registration/{registrationId}")
    public Result<PrescriptionResponse> byRegistration(@RequestHeader(value = "Authorization", required = false) String authorization,
                                                       @PathVariable Long registrationId) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(prescriptionService.byRegistration(account, registrationId));
    }

    private void writeEvent(java.io.OutputStream outputStream, String event, String data) throws java.io.IOException {
        String payload = "event: " + event + "\n" + "data: " + data + "\n\n";
        outputStream.write(payload.getBytes(StandardCharsets.UTF_8));
        outputStream.flush();
    }

    private record StreamMessage(String message) {
    }

    private record DeltaMessage(String content) {
    }

    private record StreamErrorMessage(String message) {
    }
}
