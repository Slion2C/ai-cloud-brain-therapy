package com.cloudbrain.ai.llm.dto;

public record LlmCallResult(
        boolean success,
        boolean modelUsed,
        String model,
        String content,
        String errorMessage
) {
    public static LlmCallResult success(String model, String content) {
        return new LlmCallResult(true, true, model, content, null);
    }

    public static LlmCallResult failure(String model, boolean modelUsed, String errorMessage) {
        return new LlmCallResult(false, modelUsed, model, null, errorMessage);
    }
}
