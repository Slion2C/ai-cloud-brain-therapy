package com.cloudbrain.pharmacy.dto;

public record PharmacyConfirmRequest(
        Long prescriptionId,
        String reason
) {
}
