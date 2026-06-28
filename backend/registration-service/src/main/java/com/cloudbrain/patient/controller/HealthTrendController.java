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

        List<HealthTrendItem> items = trends.stream().map(t -> {
            String metricName = "血压";
            String metricValue = t.getBloodPressure() != null ? t.getBloodPressure() : "—";
            if (t.getHeartRate() != null) { metricName = "心率"; metricValue = String.valueOf(t.getHeartRate()); }
            if (t.getBloodGlucose() != null) { metricName = "血糖"; metricValue = t.getBloodGlucose().toString(); }
            if (t.getWeight() != null) { metricName = "体重"; metricValue = t.getWeight().toString() + "kg"; }

            return new HealthTrendItem(
                    t.getRecordDate() != null ? t.getRecordDate().toString() : "",
                    metricName,
                    metricValue,
                    "—",
                    "NORMAL"
            );
        }).toList();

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
