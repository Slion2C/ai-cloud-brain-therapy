package com.cloudbrain.ai.rag.dto;

import com.cloudbrain.ai.rag.domain.RagKnowledge;

public record RagKnowledgeHit(
        Long ragKnowledgeId,
        String scene,
        String primaryKeyword,
        String title,
        String content,
        String departmentName,
        String riskLevel,
        double score,
        boolean vectorMatched
) {
    public static RagKnowledgeHit of(RagKnowledge knowledge, double score, boolean vectorMatched) {
        return new RagKnowledgeHit(
                knowledge.getId(),
                knowledge.getScene(),
                knowledge.getPrimaryKeyword(),
                knowledge.getTitle(),
                knowledge.getContent(),
                knowledge.getDepartmentName(),
                knowledge.getRiskLevel(),
                score,
                vectorMatched
        );
    }

    public static RagKnowledgeHit of(RagDocumentHit hit) {
        return new RagKnowledgeHit(hit.chunkId(), hit.scene(), hit.docType(), hit.title(), hit.content(),
                null, null, hit.score(), hit.vectorMatched());
    }
}
