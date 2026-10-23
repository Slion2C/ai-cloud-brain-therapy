package com.cloudbrain.doctor.dto;

public record DoctorStatisticsResponse(
        int pendingCount,
        int completedCount,
        int highRiskCount,
        int pendingPrescriptionReviewCount
) {
}
