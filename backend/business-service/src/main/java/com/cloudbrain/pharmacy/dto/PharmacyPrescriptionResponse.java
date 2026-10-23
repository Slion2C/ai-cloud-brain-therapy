package com.cloudbrain.pharmacy.dto;

import com.cloudbrain.prescription.domain.Prescription;

import java.time.LocalDateTime;
import java.util.List;

public record PharmacyPrescriptionResponse(
        Long prescriptionId,
        String prescriptionNo,
        String outpatientNo,
        Long patientId,
        String patientName,
        String diagnosis,
        String doctorName,
        String departmentName,
        String status,
        String statusLabel,
        LocalDateTime createdAt,
        List<PharmacyPrescriptionItemResponse> items
) {
    public static PharmacyPrescriptionResponse of(Prescription prescription) {
        return new PharmacyPrescriptionResponse(
                prescription.getId(),
                prescription.getPrescriptionNo(),
                prescription.getRegistration() == null ? "" : prescription.getRegistration().getRegistrationNo(),
                prescription.getPatient().getId(),
                prescription.getPatient().getName(),
                prescription.getDiagnosis(),
                prescription.getDoctor() == null ? "" : prescription.getDoctor().getName(),
                prescription.getDepartment() == null ? "" : prescription.getDepartment().getName(),
                prescription.getStatus(),
                statusLabel(prescription.getStatus()),
                prescription.getCreatedAt(),
                prescription.getItems().stream().map(PharmacyPrescriptionItemResponse::of).toList()
        );
    }

    private static String statusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "PENDING_DISPENSE" -> "待发药";
            case "DISPENSED" -> "已发药";
            case "RETURNED" -> "已退药";
            default -> "已开具";
        };
    }
}
