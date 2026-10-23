package com.cloudbrain.ai.internal.dto;

import java.util.List;

public record InternalAiPrescriptionCheckRequest(
        Long patientId,
        String patientName,
        String allergyHistory,
        String diagnosis,
        List<Item> items
) {
    public record Item(
            String drugName,
            String specification,
            String dosage,
            String frequency,
            String usageMethod,
            String quantity,
            String notes
    ) {
    }
}
