package com.cloudbrain.prescription.dto;

import com.cloudbrain.prescription.domain.Prescription;

import java.time.LocalDateTime;

public record InternalPrescriptionSummary(
        Long prescriptionId,
        String prescriptionNo,
        Long patientId,
        Long registrationId,
        String diagnosis,
        String reviewRiskLevel,
        String reviewResult,
        String reviewSuggestion,
        String status,
        LocalDateTime createdAt
) {
    public static InternalPrescriptionSummary from(Prescription prescription) {
        return new InternalPrescriptionSummary(
                prescription.getId(),
                prescription.getPrescriptionNo(),
                prescription.getPatient().getId(),
                prescription.getRegistration() == null ? null : prescription.getRegistration().getId(),
                prescription.getDiagnosis(),
                prescription.getReviewRiskLevel(),
                prescription.getReviewResult(),
                prescription.getReviewSuggestion(),
                prescription.getStatus(),
                prescription.getCreatedAt()
        );
    }
}
