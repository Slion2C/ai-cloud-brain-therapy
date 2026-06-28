package com.cloudbrain.ai.internal.dto;

import java.util.List;

public record InternalAiPrescriptionCheckResponse(
        String riskLevel,
        String reviewResult,
        String reviewSuggestion,
        List<Interaction> interactions,
        boolean modelUsed,
        boolean mockUsed,
        boolean allowSubmit
) {
    public record Interaction(String level, String message) {
    }
}
