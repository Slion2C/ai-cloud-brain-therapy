package com.cloudbrain.patient.dto;

import com.cloudbrain.patient.domain.PatientHealthTrend;

import java.math.BigDecimal;
import java.time.LocalDate;

public record HealthTrendResponse(
        LocalDate recordDate,
        String bloodPressure,
        Integer heartRate,
        BigDecimal bloodGlucose,
        BigDecimal weight,
        String summary
) {
    public static HealthTrendResponse from(PatientHealthTrend trend) {
        return new HealthTrendResponse(
                trend.getRecordDate(),
                trend.getBloodPressure(),
                trend.getHeartRate(),
                trend.getBloodGlucose(),
                trend.getWeight(),
                trend.getSummary()
        );
    }
}
