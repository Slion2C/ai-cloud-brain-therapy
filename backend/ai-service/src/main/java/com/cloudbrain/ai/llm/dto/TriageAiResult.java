package com.cloudbrain.ai.llm.dto;

import java.util.List;

public record TriageAiResult(
        String departmentName,
        String riskLevel,
        String reason,
        List<String> suggestions,
        boolean modelUsed,
        String model,
        String rawResponse,
        String errorMessage
) {
    public static TriageAiResult success(String departmentName,
                                         String riskLevel,
                                         String reason,
                                         List<String> suggestions,
                                         boolean modelUsed,
                                         String model,
                                         String rawResponse) {
        return new TriageAiResult(
                departmentName,
                riskLevel,
                reason,
                suggestions == null ? List.of() : suggestions,
                modelUsed,
                model,
                rawResponse,
                null
        );
    }

    public static TriageAiResult failure(String errorMessage, boolean modelUsed, String model, String rawResponse) {
        return new TriageAiResult(null, null, null, List.of(), modelUsed, model, rawResponse, errorMessage);
    }

    public boolean success() {
        return errorMessage == null || errorMessage.isBlank();
    }
}
