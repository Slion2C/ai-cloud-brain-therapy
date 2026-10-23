package com.cloudbrain.prescription.dto;

public record PrescriptionItemRequest(
        String drugName,
        String specification,
        String dosage,
        String frequency,
        String usageMethod,
        String quantity,
        String notes
) {
}
