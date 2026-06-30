package com.cloudbrain.ai.consult.dto;

public record AiConsultChatResponse(
        String sessionId,
        String reply,
        boolean completed,
        Long draftTriageId,
        Long departmentId,
        String recommendedDepartment,
        Long doctorId,
        String recommendedDoctor,
        String riskLevel,
        String evidence,
        Boolean modelUsed,
        Boolean mockUsed,
        Boolean ragHit
) {
}
