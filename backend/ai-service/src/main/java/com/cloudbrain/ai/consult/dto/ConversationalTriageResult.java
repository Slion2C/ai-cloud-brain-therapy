package com.cloudbrain.ai.consult.dto;

import java.util.List;

public record ConversationalTriageResult(
        String reply,
        boolean ready,
        String departmentName,
        String riskLevel,
        String reason,
        List<String> suggestions,
        boolean modelUsed,
        String model,
        String rawResponse,
        String errorMessage
) {
    public ConversationalTriageResult {
        suggestions = suggestions == null ? List.of() : suggestions;
    }

    public static ConversationalTriageResult continueChat(String reply, boolean modelUsed,
                                                          String model, String rawResponse) {
        return new ConversationalTriageResult(reply, false, null, null, null,
                List.of(), modelUsed, model, rawResponse, null);
    }

    public static ConversationalTriageResult finalResult(String reply, String departmentName,
                                                         String riskLevel, String reason,
                                                         List<String> suggestions,
                                                         boolean modelUsed, String model, String rawResponse) {
        return new ConversationalTriageResult(reply, true, departmentName, riskLevel, reason,
                suggestions, modelUsed, model, rawResponse, null);
    }

    public static ConversationalTriageResult failure(String errorMessage, boolean modelUsed,
                                                     String model, String rawResponse) {
        return new ConversationalTriageResult(null, false, null, null, null,
                List.of(), modelUsed, model, rawResponse, errorMessage);
    }

    public boolean success() {
        return errorMessage == null || errorMessage.isBlank();
    }
}
