package com.cloudbrain.ai.consult.dto;

public record AiConsultChatResponse(
        String sessionId,
        String reply,
        String questionKey,
        boolean completed,
        Long draftTriageId,
        Long departmentId,
        String recommendedDepartment,
        Long doctorId,
        String recommendedDoctor,
        CollectedTriageInfo collectedInfo,
        String riskLevel,
        String evidence,
        Boolean modelUsed,
        Boolean mockUsed
) {
}
