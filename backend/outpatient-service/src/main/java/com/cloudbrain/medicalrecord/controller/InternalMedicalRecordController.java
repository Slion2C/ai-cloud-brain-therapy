package com.cloudbrain.medicalrecord.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.medicalrecord.dto.InternalMedicalRecordSummary;
import com.cloudbrain.medicalrecord.dto.InternalMedicalRecordStatus;
import com.cloudbrain.medicalrecord.repository.MedicalRecordRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/internal/medical-records")
public class InternalMedicalRecordController {

    private final MedicalRecordRepository medicalRecordRepository;

    public InternalMedicalRecordController(MedicalRecordRepository medicalRecordRepository) {
        this.medicalRecordRepository = medicalRecordRepository;
    }

    @GetMapping("/patients/{patientId}/recent")
    @Transactional(readOnly = true)
    public Result<List<InternalMedicalRecordSummary>> recentByPatient(@PathVariable Long patientId,
                                                                      @RequestParam(defaultValue = "2") int limit) {
        return Result.success(medicalRecordRepository.findByPatientIdOrderByVisitTimeDesc(patientId).stream()
                .limit(Math.max(1, limit))
                .map(InternalMedicalRecordSummary::from)
                .toList());
    }

    @GetMapping("/registrations/{registrationId}/status")
    @Transactional(readOnly = true)
    public Result<InternalMedicalRecordStatus> byRegistration(@PathVariable Long registrationId) {
        return Result.success(medicalRecordRepository.findByRegistrationId(registrationId)
                .map(record -> new InternalMedicalRecordStatus(
                        registrationId,
                        Boolean.TRUE.equals(record.getDoctorConfirmed()),
                        record.getId()
                ))
                .orElseGet(() -> new InternalMedicalRecordStatus(registrationId, false, null)));
    }
}
