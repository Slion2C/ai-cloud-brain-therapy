package com.cloudbrain.ai.functioncall.dto;

public record AiToolCallResponse(
        String toolName,
        String argumentsSummary,
        String resultSummary,
        boolean success,
        String errorMessage
) {
}
