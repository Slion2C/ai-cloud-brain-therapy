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
        boolean vectorMatched,
        Long documentId,
        String source,
        String version,
        String reviewStatus
) {
    /** A triage rule hit without provenance (tests and older callers). */
    public RagKnowledgeHit(Long ragKnowledgeId, String scene, String primaryKeyword, String title, String content,
                           String departmentName, String riskLevel, double score, boolean vectorMatched) {
        this(ragKnowledgeId, scene, primaryKeyword, title, content, departmentName, riskLevel, score, vectorMatched, null, null, null, null);
    }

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
                vectorMatched,
                null,
                knowledge.getSource(),
                knowledge.getVersion(),
                knowledge.getReviewStatus()
        );
    }

    public static RagKnowledgeHit of(RagDocumentHit hit) {
        return new RagKnowledgeHit(
                hit.chunkId(), hit.scene(), hit.docType(), hit.title(), hit.content(),
                null, null, hit.score(), hit.vectorMatched(), hit.documentId(), hit.source(), hit.version(), hit.reviewStatus()
        );
    }
}
