package com.cloudbrain.prescription.dto;

import com.cloudbrain.prescription.domain.Prescription;

import java.time.LocalDateTime;
import java.util.stream.Collectors;

public record InternalPrescriptionSummary(
        Long prescriptionId,
        String prescriptionNo,
        Long patientId,
        Long registrationId,
        String diagnosis,
        String doctorName,
        String drugSummary,
        String reviewRiskLevel,
        String reviewResult,
        String reviewSuggestion,
        String status,
        LocalDateTime createdAt
) {
    public static InternalPrescriptionSummary from(Prescription prescription) {
        String drugSummary = prescription.getItems() == null || prescription.getItems().isEmpty()
                ? ""
                : prescription.getItems().stream()
                        .map(item -> item.getDrugName())
                        .limit(5)
                        .collect(Collectors.joining("、"));
        if (prescription.getItems() != null && prescription.getItems().size() > 5) {
            drugSummary += " 等";
        }
        return new InternalPrescriptionSummary(
                prescription.getId(),
                prescription.getPrescriptionNo(),
                prescription.getPatient().getId(),
                prescription.getRegistration() == null ? null : prescription.getRegistration().getId(),
                prescription.getDiagnosis(),
                prescription.getDoctor() == null ? "" : prescription.getDoctor().getName(),
                drugSummary,
                prescription.getReviewRiskLevel(),
                prescription.getReviewResult(),
                prescription.getReviewSuggestion(),
                prescription.getStatus(),
                prescription.getCreatedAt()
        );
    }
}
