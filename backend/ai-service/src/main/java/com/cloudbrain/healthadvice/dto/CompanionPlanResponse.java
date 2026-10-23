package com.cloudbrain.healthadvice.dto;

import java.time.LocalDateTime;
import java.util.List;

public record CompanionPlanResponse(
        String greeting,
        String summary,
        String focus,
        int confidence,
        LocalDateTime generatedAt,
        List<CompanionAction> actions,
        List<String> signals,
        List<String> questions,
        List<CompanionEvidence> evidence,
        String safetyNote,
        boolean modelUsed,
        boolean mockUsed
) {
    public record CompanionAction(String id, String title, String description, String duration, String type) {
    }

    public record CompanionEvidence(String label, String value, String source) {
    }
}

