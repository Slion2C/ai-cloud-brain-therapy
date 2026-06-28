package com.cloudbrain.ai.internal.dto;

public record InternalAiClinicalInterpretResponse(
        String aiInterpretation,
        boolean modelUsed,
        boolean mockUsed
) {
}
