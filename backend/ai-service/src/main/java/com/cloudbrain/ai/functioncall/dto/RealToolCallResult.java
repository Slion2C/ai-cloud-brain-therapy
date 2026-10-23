package com.cloudbrain.ai.functioncall.dto;

import java.util.List;

public record RealToolCallResult(
        boolean success,
        boolean toolCallUsed,
        String content,
        String model,
        String errorMessage,
        List<ModelToolCall> toolCalls
) {
    public static RealToolCallResult success(String model, boolean toolCallUsed, String content, List<ModelToolCall> toolCalls) {
        return new RealToolCallResult(true, toolCallUsed, content, model, null, toolCalls == null ? List.of() : toolCalls);
    }

    public static RealToolCallResult failure(String model, String errorMessage) {
        return new RealToolCallResult(false, false, "", model, errorMessage, List.of());
    }

    public record ModelToolCall(
            String id,
            String name,
            String argumentsJson
    ) {
    }
}
