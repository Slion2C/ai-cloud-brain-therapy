package com.cloudbrain.prescription.dto;

import com.cloudbrain.common.ai.AiEvidenceSummary;
import java.util.List;

public record PrescriptionCheckResponse(
        String riskLevel,
        String reviewResult,
        String reviewSuggestion,
        List<PrescriptionInteractionResponse> interactions,
        List<AllergyRiskResponse> allergyRisks,
        boolean modelUsed,
        boolean mockUsed,
        boolean allowSubmit,
        AiEvidenceSummary evidenceSummary
) {
    public PrescriptionCheckResponse(String riskLevel, String reviewResult, String reviewSuggestion,
                                     List<PrescriptionInteractionResponse> interactions,
                                     List<AllergyRiskResponse> allergyRisks,
                                     boolean modelUsed, boolean mockUsed, boolean allowSubmit) {
        this(riskLevel, reviewResult, reviewSuggestion, interactions, allergyRisks, modelUsed, mockUsed,
                allowSubmit, null);
    }
}
