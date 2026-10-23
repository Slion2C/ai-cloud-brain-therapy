package com.cloudbrain.medicalrecord.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.medicalrecord.dto.MedicalRecordDraftResponse;
import com.cloudbrain.medicalrecord.dto.MedicalRecordGenerateRequest;
import com.cloudbrain.medicalrecord.dto.MedicalRecordResponse;
import com.cloudbrain.medicalrecord.dto.MedicalRecordSaveRequest;
import com.cloudbrain.medicalrecord.dto.SpeakerAttributeRequest;
import com.cloudbrain.medicalrecord.dto.SpeakerAttributeResponse;
import com.cloudbrain.medicalrecord.service.MedicalRecordService;
import com.cloudbrain.medicalrecord.service.SpeakerAttributeService;
import com.cloudbrain.outpatient.auth.CurrentDoctorContext;
import com.cloudbrain.outpatient.auth.CurrentPatientContext;
import com.cloudbrain.outpatient.auth.OutpatientCurrentUserService;
import com.cloudbrain.outpatient.stream.SseStreamService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.util.List;

@RestController
@RequestMapping("/api/medical-record")
public class MedicalRecordController {

    private final OutpatientCurrentUserService currentUserService;
    private final MedicalRecordService medicalRecordService;
    private final SseStreamService sseStreamService;
    private final SpeakerAttributeService speakerAttributeService;
    private final com.cloudbrain.medicalrecord.service.DiagnosisCodeSearch diagnosisCodeSearch;

    public MedicalRecordController(OutpatientCurrentUserService currentUserService,
                                   MedicalRecordService medicalRecordService,
                                   SseStreamService sseStreamService,
                                   SpeakerAttributeService speakerAttributeService,
                                   com.cloudbrain.medicalrecord.service.DiagnosisCodeSearch diagnosisCodeSearch) {
        this.currentUserService = currentUserService;
        this.medicalRecordService = medicalRecordService;
        this.sseStreamService = sseStreamService;
        this.speakerAttributeService = speakerAttributeService;
        this.diagnosisCodeSearch = diagnosisCodeSearch;
    }

    @GetMapping("/list")
    public Result<List<MedicalRecordResponse>> list(@RequestHeader(value = "Authorization", required = false) String authorization) {
        CurrentPatientContext patient = currentUserService.requirePatient(authorization);
        return Result.success(medicalRecordService.list(patient));
    }

    @GetMapping("/doctor/list")
    public Result<List<MedicalRecordResponse>> doctorList(@RequestHeader(value = "Authorization", required = false) String authorization,
                                                          @RequestParam Long patientId,
                                                          @RequestParam(required = false) Long registrationId) {
        CurrentDoctorContext account = currentUserService.requireDoctor(authorization);
        return Result.success(medicalRecordService.doctorList(account, patientId, registrationId));
    }

    @GetMapping("/detail/{recordId}")
    public Result<MedicalRecordResponse> detail(@RequestHeader(value = "Authorization", required = false) String authorization,
                                                @PathVariable Long recordId) {
        CurrentPatientContext patient = currentUserService.requirePatient(authorization);
        return Result.success(medicalRecordService.detail(patient, recordId));
    }

    @GetMapping("/doctor/detail/{recordId}")
    public Result<MedicalRecordResponse> doctorDetail(@RequestHeader(value = "Authorization", required = false) String authorization,
                                                      @PathVariable Long recordId) {
        CurrentDoctorContext account = currentUserService.requireDoctor(authorization);
        return Result.success(medicalRecordService.doctorDetail(account, recordId));
    }

    @PostMapping("/generate")
    public Result<MedicalRecordDraftResponse> generate(@RequestHeader(value = "Authorization", required = false) String authorization,
                                                       @RequestBody MedicalRecordGenerateRequest request) {
        CurrentDoctorContext account = currentUserService.requireDoctor(authorization);
        return Result.success(medicalRecordService.generate(account, request.consultationId(), request.transcriptSegments()));
    }

    @PostMapping(path = "/generate/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public StreamingResponseBody generateStream(@RequestHeader(value = "Authorization", required = false) String authorization,
                                                @RequestBody MedicalRecordGenerateRequest request) {
        CurrentDoctorContext account = currentUserService.requireDoctor(authorization);
        return sseStreamService.stream(
                () -> medicalRecordService.generate(account, request.consultationId(), request.transcriptSegments()),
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
        CurrentDoctorContext account = currentUserService.requireDoctor(authorization);
        return Result.success(medicalRecordService.save(account, request));
    }

    /** Diagnosis codes imported from the official ICD-10 file; empty until an administrator imports one. */
    @GetMapping("/doctor/diagnosis-codes")
    public Result<List<com.cloudbrain.medicalrecord.service.DiagnosisCodeSearch.Code>> diagnosisCodes(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false, defaultValue = "") String q) {
        currentUserService.requireDoctor(authorization);
        return Result.success(diagnosisCodeSearch.search(q));
    }

    @PostMapping("/attribute")
    public Result<SpeakerAttributeResponse> attribute(@RequestHeader(value = "Authorization", required = false) String authorization,
                                                     @RequestBody SpeakerAttributeRequest request) {
        currentUserService.requireDoctor(authorization);
        return Result.success(speakerAttributeService.attribute(request));
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
