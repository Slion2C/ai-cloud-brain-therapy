package com.cloudbrain.prescription.dto;

import com.cloudbrain.prescription.domain.Prescription;

import java.time.LocalDateTime;
import java.util.List;

public record PrescriptionResponse(
        Long prescriptionId,
        String prescriptionNo,
        String diagnosis,
        String reviewRiskLevel,
        String reviewResult,
        String reviewSuggestion,
        String status,
        String statusLabel,
        Long departmentId,
        String departmentName,
        Long doctorId,
        String doctorName,
        String doctorTitle,
        LocalDateTime createdAt,
        List<PrescriptionItemResponse> items
) {
    public static PrescriptionResponse of(Prescription prescription) {
        return new PrescriptionResponse(
                prescription.getId(),
                prescription.getPrescriptionNo(),
                prescription.getDiagnosis(),
                prescription.getReviewRiskLevel(),
                prescription.getReviewResult(),
                prescription.getReviewSuggestion(),
                prescription.getStatus(),
                statusLabel(prescription.getStatus()),
                prescription.getDepartment() == null ? null : prescription.getDepartment().getId(),
                prescription.getDepartment() == null ? null : prescription.getDepartment().getName(),
                prescription.getDoctor() == null ? null : prescription.getDoctor().getId(),
                prescription.getDoctor() == null ? null : prescription.getDoctor().getName(),
                prescription.getDoctor() == null ? null : prescription.getDoctor().getTitle(),
                prescription.getCreatedAt(),
                prescription.getItems().stream().map(PrescriptionItemResponse::of).toList()
        );
    }

    private static String statusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "PENDING_DISPENSE" -> "待取药";
            case "DISPENSED" -> "已发药";
            case "COMPLETED" -> "已完成";
            default -> "已开具";
        };
    }
}
