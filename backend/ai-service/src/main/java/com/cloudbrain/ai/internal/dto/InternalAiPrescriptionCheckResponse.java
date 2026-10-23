package com.cloudbrain.ai.internal.dto;

import com.cloudbrain.common.ai.AiEvidenceSummary;
import java.util.List;

public record InternalAiPrescriptionCheckResponse(
        String riskLevel,
        String reviewResult,
        String reviewSuggestion,
        List<Interaction> interactions,
        List<AllergyRisk> allergyRisks,
        boolean modelUsed,
        boolean mockUsed,
        boolean allowSubmit,
        AiEvidenceSummary evidenceSummary
) {
    public InternalAiPrescriptionCheckResponse(String riskLevel, String reviewResult, String reviewSuggestion,
                                               List<Interaction> interactions, List<AllergyRisk> allergyRisks,
                                               boolean modelUsed, boolean mockUsed, boolean allowSubmit) {
        this(riskLevel, reviewResult, reviewSuggestion, interactions, allergyRisks, modelUsed, mockUsed,
                allowSubmit, null);
    }
    public record Interaction(String level, String message) {
    }

    public record AllergyRisk(String drugName, String allergen, String description) {
    }
}
