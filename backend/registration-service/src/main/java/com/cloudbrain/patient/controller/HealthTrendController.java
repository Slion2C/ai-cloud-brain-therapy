package com.cloudbrain.patient.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.domain.PatientHealthTrend;
import com.cloudbrain.patient.repository.PatientHealthTrendRepository;
import com.cloudbrain.patient.service.CurrentPatientService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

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
            @RequestHeader("Authorization") String authorization,
            @RequestParam(required = false) String metric,
            @RequestParam(name = "from", required = false) LocalDate from,
            @RequestParam(name = "to", required = false) LocalDate to) {

        Patient patient = currentPatientService.requirePatient(authorization);
        List<PatientHealthTrend> trends = healthTrendRepository
                .findByPatientIdOrderByRecordDateDesc(patient.getId());

        List<HealthTrendItem> items = new java.util.ArrayList<>();
        for (PatientHealthTrend t : trends) {
            if (from != null && t.getRecordDate() != null && t.getRecordDate().isBefore(from)) continue;
            if (to != null && t.getRecordDate() != null && t.getRecordDate().isAfter(to)) continue;
            String date = t.getRecordDate() != null ? t.getRecordDate().toString() : "";
            if (matches(metric, "bloodPressure", "BLOOD_PRESSURE", "血压") && t.getBloodPressure() != null) {
                items.add(new HealthTrendItem(date, date, "bloodPressure", "血压", t.getBloodPressure(), t.getBloodPressure(), null, "mmHg", null, null, "UNASSESSED", "PATIENT_REPORTED", null));
            }
            if (matches(metric, "heartRate", "HEART_RATE", "心率") && t.getHeartRate() != null) {
                items.add(new HealthTrendItem(date, date, "heartRate", "心率", String.valueOf(t.getHeartRate()), String.valueOf(t.getHeartRate()), BigDecimal.valueOf(t.getHeartRate()), "bpm", new BigDecimal("60"), new BigDecimal("100"), rangeStatus(t.getHeartRate(), 60, 100), "PATIENT_RECORD", null));
            }
            if (matches(metric, "bloodGlucose", "BLOOD_GLUCOSE", "血糖") && t.getBloodGlucose() != null) {
                items.add(new HealthTrendItem(date, date, "bloodGlucose", "血糖", t.getBloodGlucose().toString(), t.getBloodGlucose().toString(), t.getBloodGlucose(), "mmol/L", new BigDecimal("3.9"), new BigDecimal("6.1"), rangeStatus(t.getBloodGlucose(), new BigDecimal("3.9"), new BigDecimal("6.1")), "PATIENT_RECORD", null));
            }
            if (matches(metric, "weight", "WEIGHT", "体重") && t.getWeight() != null) {
                items.add(new HealthTrendItem(date, date, "weight", "体重", t.getWeight().toString(), t.getWeight().toString(), t.getWeight(), "kg", null, null, "UNASSESSED", "PATIENT_REPORTED", null));
            }
        }

        return Result.success(items);
    }

    public record HealthTrendItem(
            String date,
            String measuredAt,
            String metricKey,
            String metricName,
            String metricValue,
            String valueText,
            BigDecimal valueNumeric,
            String unit,
            BigDecimal referenceLow,
            BigDecimal referenceHigh,
            String status,
            String source,
            String recordedBy) {}

    private static boolean matches(String metric, String... aliases) {
        if (metric == null || metric.isBlank()) return true;
        String normalized = metric.trim().toLowerCase(Locale.ROOT);
        for (String alias : aliases) {
            if (normalized.equals(alias.toLowerCase(Locale.ROOT))) return true;
        }
        return false;
    }

    private static String rangeStatus(Number value, double low, double high) {
        return value.doubleValue() < low ? "LOW" : value.doubleValue() > high ? "HIGH" : "NORMAL";
    }

    private static String rangeStatus(BigDecimal value, BigDecimal low, BigDecimal high) {
        return value.compareTo(low) < 0 ? "LOW" : value.compareTo(high) > 0 ? "HIGH" : "NORMAL";
    }
}
