package com.cloudbrain.ai.consult.dto;

public record AiConsultChatResponse(
        String sessionId,
        String reply,
        String questionKey,
        boolean completed,
        Long draftTriageId,
        CollectedTriageInfo collectedInfo
) {
}
