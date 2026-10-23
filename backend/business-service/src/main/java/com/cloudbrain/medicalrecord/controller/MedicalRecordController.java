package com.cloudbrain.medicalrecord.controller;

import com.cloudbrain.ai.stream.SseStreamService;
import com.cloudbrain.common.Result;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.service.CurrentDoctorService;
import com.cloudbrain.medicalrecord.dto.MedicalRecordDraftResponse;
import com.cloudbrain.medicalrecord.dto.MedicalRecordGenerateRequest;
import com.cloudbrain.medicalrecord.dto.MedicalRecordResponse;
import com.cloudbrain.medicalrecord.dto.MedicalRecordSaveRequest;
import com.cloudbrain.medicalrecord.service.MedicalRecordService;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.service.CurrentPatientService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.util.List;

@RestController
@RequestMapping("/api/medical-record")
public class MedicalRecordController {

    private final CurrentPatientService currentPatientService;
    private final CurrentDoctorService currentDoctorService;
    private final MedicalRecordService medicalRecordService;
    private final SseStreamService sseStreamService;

    public MedicalRecordController(CurrentPatientService currentPatientService,
                                   CurrentDoctorService currentDoctorService,
                                   MedicalRecordService medicalRecordService,
                                   SseStreamService sseStreamService) {
        this.currentPatientService = currentPatientService;
        this.currentDoctorService = currentDoctorService;
        this.medicalRecordService = medicalRecordService;
        this.sseStreamService = sseStreamService;
    }

    @GetMapping("/list")
    public Result<List<MedicalRecordResponse>> list(@RequestHeader(value = "Authorization", required = false) String authorization) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(medicalRecordService.list(patient));
    }

    @GetMapping("/doctor/list")
    public Result<List<MedicalRecordResponse>> doctorList(@RequestHeader(value = "Authorization", required = false) String authorization,
                                                          @RequestParam Long patientId) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(medicalRecordService.doctorList(account, patientId));
    }

    @GetMapping("/detail/{recordId}")
    public Result<MedicalRecordResponse> detail(@RequestHeader(value = "Authorization", required = false) String authorization,
                                                @PathVariable Long recordId) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(medicalRecordService.detail(patient, recordId));
    }

    @GetMapping("/doctor/detail/{recordId}")
    public Result<MedicalRecordResponse> doctorDetail(@RequestHeader(value = "Authorization", required = false) String authorization,
                                                      @PathVariable Long recordId) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(medicalRecordService.doctorDetail(account, recordId));
    }

    @PostMapping("/generate")
    public Result<MedicalRecordDraftResponse> generate(@RequestHeader(value = "Authorization", required = false) String authorization,
                                                       @RequestBody MedicalRecordGenerateRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(medicalRecordService.generate(account, request.consultationId()));
    }

    @PostMapping(path = "/generate/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public StreamingResponseBody generateStream(@RequestHeader(value = "Authorization", required = false) String authorization,
                                     @RequestBody MedicalRecordGenerateRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return sseStreamService.stream(
                () -> medicalRecordService.generate(account, request.consultationId()),
                result -> String.join("\n",
                        safe(result.chiefComplaint()),
                        safe(result.presentIllness()),
                        safe(result.diagnosis()),
                        safe(result.treatmentAdvice()))
        );
    }

    @PostMapping("/save")
    public Result<MedicalRecordResponse> save(@RequestHeader(value = "Authorization", required = false) String authorization,
                                              @RequestBody MedicalRecordSaveRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(medicalRecordService.save(account, request));
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}

