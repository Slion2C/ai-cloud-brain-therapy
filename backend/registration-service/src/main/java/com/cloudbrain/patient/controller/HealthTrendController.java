package com.cloudbrain.patient.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.domain.PatientHealthTrend;
import com.cloudbrain.patient.repository.PatientHealthTrendRepository;
import com.cloudbrain.patient.service.CurrentPatientService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/patient")
public class HealthTrendController {

    private final CurrentPatientService currentPatientService;
    private final PatientHealthTrendRepository healthTrendRepository;

    public HealthTrendController(CurrentPatientService currentPatientService,
                                 PatientHealthTrendRepository healthTrendRepository) {
        this.currentPatientService = currentPatientService;
        this.healthTrendRepository = healthTrendRepository;
    }

    @GetMapping("/health-trend")
    public Result<List<HealthTrendItem>> getHealthTrend(
            @RequestHeader("Authorization") String authorization) {

        Patient patient = currentPatientService.requirePatient(authorization);
        List<PatientHealthTrend> trends = healthTrendRepository
                .findByPatientIdOrderByRecordDateDesc(patient.getId());

        List<HealthTrendItem> items = new java.util.ArrayList<>();
        for (PatientHealthTrend t : trends) {
            String date = t.getRecordDate() != null ? t.getRecordDate().toString() : "";
            if (t.getBloodPressure() != null) {
                items.add(new HealthTrendItem(date, "血压", t.getBloodPressure(), "mmHg", "NORMAL"));
            }
            if (t.getHeartRate() != null) {
                items.add(new HealthTrendItem(date, "心率", String.valueOf(t.getHeartRate()), "bpm", "NORMAL"));
            }
            if (t.getBloodGlucose() != null) {
                items.add(new HealthTrendItem(date, "血糖", t.getBloodGlucose().toString(), "mmol/L", "NORMAL"));
            }
            if (t.getWeight() != null) {
                items.add(new HealthTrendItem(date, "体重", t.getWeight().toString() + "kg", "kg", "NORMAL"));
            }
        }

        return Result.success(items);
    }

    public record HealthTrendItem(
            String date,
            String metricName,
            String metricValue,
            String unit,
            String status
    ) {}
}
