package com.cloudbrain.ai.consult.dto;

import com.cloudbrain.common.ai.AiEvidenceSummary;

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
        Boolean ragHit,
        java.util.List<com.cloudbrain.ai.rag.dto.KnowledgeRef> references,
        AiEvidenceSummary evidenceSummary
) {
    /** A follow-up question: nothing was concluded, so there is nothing to cite yet. */
    public AiConsultChatResponse(String sessionId, String reply, boolean completed, Long draftTriageId, Long departmentId,
                                 String recommendedDepartment, Long doctorId, String recommendedDoctor, String riskLevel,
                                 String evidence, Boolean modelUsed, Boolean mockUsed, Boolean ragHit) {
        this(sessionId, reply, completed, draftTriageId, departmentId, recommendedDepartment, doctorId, recommendedDoctor,
                riskLevel, evidence, modelUsed, mockUsed, ragHit, java.util.List.of(), null);
    }

    public AiConsultChatResponse(String sessionId, String reply, boolean completed, Long draftTriageId, Long departmentId,
                                 String recommendedDepartment, Long doctorId, String recommendedDoctor, String riskLevel,
                                 String evidence, Boolean modelUsed, Boolean mockUsed, Boolean ragHit,
                                 java.util.List<com.cloudbrain.ai.rag.dto.KnowledgeRef> references) {
        this(sessionId, reply, completed, draftTriageId, departmentId, recommendedDepartment, doctorId, recommendedDoctor,
                riskLevel, evidence, modelUsed, mockUsed, ragHit, references, null);
    }
}
