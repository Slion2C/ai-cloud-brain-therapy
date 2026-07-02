package com.cloudbrain.prescription.dto;

import java.util.List;

public record PrescriptionCheckResponse(
        String riskLevel,
        String reviewResult,
        String reviewSuggestion,
        List<PrescriptionInteractionResponse> interactions,
        List<AllergyRiskResponse> allergyRisks,
        boolean modelUsed,
        boolean mockUsed,
        boolean allowSubmit
) {
}
