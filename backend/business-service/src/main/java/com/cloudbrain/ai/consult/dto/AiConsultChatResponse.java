package com.cloudbrain.ai.consult.dto;

import com.cloudbrain.common.ai.AiEvidenceSummary;

public record AiConsultChatResponse(
        String sessionId,
        String reply,
        String questionKey,
        boolean completed,
        Long draftTriageId,
        CollectedTriageInfo collectedInfo,
        AiEvidenceSummary evidenceSummary
) {
    public AiConsultChatResponse(String sessionId, String reply, String questionKey, boolean completed,
                                 Long draftTriageId, CollectedTriageInfo collectedInfo) {
        this(sessionId, reply, questionKey, completed, draftTriageId, collectedInfo, null);
    }
}
