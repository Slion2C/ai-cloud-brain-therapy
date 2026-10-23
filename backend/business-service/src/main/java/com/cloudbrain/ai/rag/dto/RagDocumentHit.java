package com.cloudbrain.ai.rag.dto;

public record RagDocumentHit(Long chunkId, Long documentId, String scene, String title, String content,
                             String source, String version, String docType, double score, boolean vectorMatched) {}
