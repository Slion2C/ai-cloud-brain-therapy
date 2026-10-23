package com.cloudbrain.ai.rag.service;

import com.cloudbrain.ai.rag.domain.RagChunk;
import com.cloudbrain.ai.rag.domain.RagDocument;
import com.cloudbrain.ai.rag.repository.RagChunkRepository;
import com.cloudbrain.ai.rag.repository.RagDocumentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class RagDocumentVectorSyncService {

    private final SiliconFlowEmbeddingClient embeddingClient;
    private final ChromaClient chromaClient;
    private final RagDocumentRepository documentRepository;
    private final RagChunkRepository chunkRepository;

    public RagDocumentVectorSyncService(SiliconFlowEmbeddingClient embeddingClient,
                                        ChromaClient chromaClient,
                                        RagDocumentRepository documentRepository,
                                        RagChunkRepository chunkRepository) {
        this.embeddingClient = embeddingClient;
        this.chromaClient = chromaClient;
        this.documentRepository = documentRepository;
        this.chunkRepository = chunkRepository;
    }

    @Transactional
    public RagDocument syncDocument(Long documentId) {
        RagDocument document = documentRepository.findById(documentId)
                .orElseThrow(() -> new IllegalArgumentException("RAG 文档不存在"));
        List<RagChunk> chunks = chunkRepository.findByDocument_IdOrderByChunkIndexAscIdAsc(documentId);
        if (chunks.isEmpty()) {
            document.markVectorFailed("文档没有可同步的切片");
            return documentRepository.save(document);
        }
        if (!embeddingClient.configured()) {
            return markFailed(document, chunks, "Embedding API Key 未配置");
        }
        if (!chromaClient.available()) {
            return markFailed(document, chunks, "Chroma 服务不可用");
        }
        try {
            if (!document.getScene().startsWith("EXAM_")&&!document.getScene().startsWith("LAB_")&&!"MANAGEMENT".equals(document.getScene())) chromaClient.ensureCollection();
            for (RagChunk chunk : chunks) {
                if (!Boolean.TRUE.equals(chunk.getEnabled())) {
                    continue;
                }
                String vectorId = "rag_chunk:" + chunk.getId();
                List<Double> embedding = embeddingClient.embed(toEmbeddingText(document, chunk));
                Map<String, Object> metadata = Map.of(
                        "documentId", document.getId(),
                        "chunkId", chunk.getId(),
                        "scene", document.getScene(),
                        "title", document.getTitle(),
                        "docType", document.getDocType()
                );
                if ("MANAGEMENT".equals(document.getScene())) {
                    chromaClient.upsertManagement(vectorId, embedding, chunk.getContent(), metadata);
                } else if (document.getScene().startsWith("EXAM_")||document.getScene().startsWith("LAB_")) {
                    chromaClient.upsertExam(vectorId, embedding, chunk.getContent(), metadata);
                } else {
                    chromaClient.upsert(vectorId, embedding, chunk.getContent(), metadata);
                }
                chunk.markVectorSynced(vectorId);
            }
            document.markVectorSynced();
        } catch (Exception exception) {
            return markFailed(document, chunks, exception.getMessage());
        }
        chunkRepository.saveAll(chunks);
        return documentRepository.save(document);
    }

    private RagDocument markFailed(RagDocument document, List<RagChunk> chunks, String reason) {
        for (RagChunk chunk : chunks) {
            chunk.markVectorFailed(reason);
        }
        chunkRepository.saveAll(chunks);
        document.markVectorFailed(reason);
        return documentRepository.save(document);
    }

    private String toEmbeddingText(RagDocument document, RagChunk chunk) {
        return String.join("\n",
                "标题：" + document.getTitle(),
                "场景：" + document.getScene(),
                "类型：" + document.getDocType(),
                "关键词：" + (chunk.getKeywords() == null ? "" : chunk.getKeywords()),
                "内容：" + chunk.getContent()
        );
    }
}
