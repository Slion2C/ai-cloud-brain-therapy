package com.cloudbrain.patient.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record HomeSummaryResponse(
        HomePatient patient,
        int pendingRegistrationCount,
        List<RecentMedicalRecord> recentMedicalRecords,
        List<RecentPrescription> recentPrescriptions,
        List<RecentCheckResult> recentCheckResults,
        HealthTrendSummary healthTrendSummary,
        List<String> quickEntries
) {
    public record HomePatient(Long patientId, String name, String phone) {
    }

    public record HealthTrendSummary(LocalDate latestRecordDate, String summary) {
    }

    public record RecentMedicalRecord(
            Long recordId,
            String chiefComplaint,
            String diagnosis,
            String departmentName,
            String doctorName,
            LocalDateTime visitTime,
            Boolean aiGenerated,
            Boolean doctorConfirmed
    ) {
    }

    public record RecentPrescription(
            Long prescriptionId,
            String prescriptionNo,
            String diagnosis,
            String reviewRiskLevel,
            String statusLabel,
            LocalDateTime createdAt
    ) {
    }

    public record RecentCheckResult(
            Long examId,
            String examItem,
            String examType,
            String summary,
            String abnormalFlags,
            LocalDateTime examTime,
            String sourceLabel
    ) {
    }
}
