package com.cloudbrain.ai.internal.dto;

import java.util.List;

public record InternalAiPrescriptionGenerateResponse(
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
