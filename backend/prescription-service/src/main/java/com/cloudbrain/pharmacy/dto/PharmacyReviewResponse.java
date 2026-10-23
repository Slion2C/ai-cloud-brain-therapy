package com.cloudbrain.pharmacy.dto;

import java.time.LocalDateTime;
import java.util.List;

public record PharmacyReviewResponse(
        Long snapshotId,
        Long prescriptionId,
        String stage,
        String sourceType,
        String sourceLabel,
        String riskLevel,
        String reviewResult,
        String reviewSuggestion,
        List<Interaction> interactions,
        List<AllergyRisk> allergyRisks,
        List<RuleFinding> ruleFindings,
        String status,
        Boolean hardBlocked,
        Boolean requiresAcknowledgement,
        Boolean acknowledged,
        String reviewNote,
        Boolean structuredDetailAvailable,
        List<String> sourceLabels,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public record Interaction(String level, String text) {
    }

    public record AllergyRisk(String drugName, String allergen, String description) {
    }

    public record RuleFinding(String level, String code, String message, Boolean hardBlocked) {
    }
}
