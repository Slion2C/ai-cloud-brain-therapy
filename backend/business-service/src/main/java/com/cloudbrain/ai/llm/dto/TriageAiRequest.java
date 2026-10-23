package com.cloudbrain.ai.llm.dto;

import com.cloudbrain.ai.rag.dto.RagKnowledgeHit;

import java.util.List;

public record TriageAiRequest(
        String symptomDescription,
        String duration,
        Integer age,
        String gender,
        String pastHistory,
        String allergyHistory,
        String currentMedication,
        Boolean fever,
        Integer painLevel,
        List<RagKnowledgeHit> ragHits
) {
    public List<RagKnowledgeHit> ragHits() {
        return ragHits == null ? List.of() : ragHits;
    }
}
