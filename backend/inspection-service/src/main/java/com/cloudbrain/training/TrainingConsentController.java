package com.cloudbrain.training;

import com.cloudbrain.common.Result;
import com.cloudbrain.doctor.service.CurrentDoctorService;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.service.CurrentPatientService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping({"/api/training", "/api"})
public class TrainingConsentController {
    private final CurrentDoctorService doctors;
    private final CurrentPatientService patients;
    private final TrainingCaseConsentService consents;

    public TrainingConsentController(CurrentDoctorService doctors, CurrentPatientService patients,
                                     TrainingCaseConsentService consents) {
        this.doctors = doctors;
        this.patients = patients;
        this.consents = consents;
    }

    @PostMapping("/teacher/cases/{id}/consent-request")
    public Result<TrainingCaseConsentService.ConsentSummary> request(
            @RequestHeader("Authorization") String authorization,
            @PathVariable Long id,
            @RequestBody TrainingCaseConsentService.ScopeRequest input) {
        return Result.success(consents.request(doctors.requireDoctor(authorization), id, input));
    }

    @GetMapping("/teacher/cases/{id}/consent")
    public Result<TrainingCaseConsentService.ConsentSummary> teacherStatus(
            @RequestHeader("Authorization") String authorization,
            @PathVariable Long id) {
        return Result.success(consents.teacherStatus(doctors.requireDoctor(authorization), id));
    }

    @GetMapping("/patient/training-consents")
    public Result<List<TrainingCaseConsentService.ConsentSummary>> list(
            @RequestHeader("Authorization") String authorization) {
        Patient patient = patients.requirePatient(authorization);
        return Result.success(consents.patientList(patient.getId()));
    }

    @GetMapping("/patient/training-consents/{id}")
    public Result<TrainingCaseConsentService.ConsentDetail> detail(
            @RequestHeader("Authorization") String authorization,
            @PathVariable Long id) {
        Patient patient = patients.requirePatient(authorization);
        return Result.success(consents.patientDetail(patient.getId(), id));
    }

    @PostMapping("/patient/training-consents/{id}/decision")
    public Result<TrainingCaseConsentService.ConsentSummary> decision(
            @RequestHeader("Authorization") String authorization,
            @PathVariable Long id,
            @RequestBody TrainingCaseConsentService.Decision input) {
        Patient patient = patients.requirePatient(authorization);
        return Result.success(consents.decide(patient.getId(), id, input));
    }

    @PostMapping("/patient/training-consents/{id}/withdraw")
    public Result<TrainingCaseConsentService.ConsentSummary> withdraw(
            @RequestHeader("Authorization") String authorization,
            @PathVariable Long id) {
        Patient patient = patients.requirePatient(authorization);
        return Result.success(consents.withdraw(patient.getId(), id));
    }
}
