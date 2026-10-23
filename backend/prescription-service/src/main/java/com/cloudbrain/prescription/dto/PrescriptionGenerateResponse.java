package com.cloudbrain.prescription.dto;

import java.util.List;

public record PrescriptionGenerateResponse(
        List<Item> items,
        String reasoning,
        boolean modelUsed,
        boolean mockUsed
) {
    public record Item(
            String drugName,
            String specification,
            String dosage,
            String frequency,
            String usageMethod,
            String quantity,
            String reason
    ) {
    }
}
