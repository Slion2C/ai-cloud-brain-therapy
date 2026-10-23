package com.cloudbrain.ai.functioncall.dto;

public record AiToolResult(
        String toolName,
        String argumentsSummary,
        String resultSummary,
        boolean success,
        String errorMessage
) {
    public static AiToolResult success(String toolName, String argumentsSummary, String resultSummary) {
        return new AiToolResult(toolName, argumentsSummary, resultSummary, true, null);
    }

    public static AiToolResult failure(String toolName, String argumentsSummary, String errorMessage) {
        return new AiToolResult(toolName, argumentsSummary, "", false, errorMessage);
    }
}
