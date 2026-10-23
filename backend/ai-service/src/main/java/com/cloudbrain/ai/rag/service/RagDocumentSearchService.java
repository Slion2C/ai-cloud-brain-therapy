package com.cloudbrain.ai.rag.service;

import com.cloudbrain.ai.rag.domain.RagChunk;
import com.cloudbrain.ai.rag.dto.RagDocumentHit;
import com.cloudbrain.ai.rag.repository.RagChunkRepository;
import com.cloudbrain.config.AiRagProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** Searches reviewed rag_document chunks for a specific business scene. */
@Service
public class RagDocumentSearchService {
    private final RagChunkRepository repository;
    private final SiliconFlowEmbeddingClient embedding;
    private final ChromaClient chroma;
    private final AiRagProperties properties;

    public RagDocumentSearchService(RagChunkRepository repository,
                                    SiliconFlowEmbeddingClient embedding,
                                    ChromaClient chroma,
                                    AiRagProperties properties) {
        this.repository = repository;
        this.embedding = embedding;
        this.chroma = chroma;
        this.properties = properties;
    }

    @Transactional(readOnly = true)
    public List<RagDocumentHit> search(String scene, String query, int topK) {
        if (!properties.getRag().isEnabled() || scene == null || scene.isBlank() || query == null || query.isBlank()) {
            return List.of();
        }
        int limit = Math.max(1, topK);
        List<RagChunk> active = repository.findExamChunks(scene).stream()
                .filter(chunk -> scene.equals(chunk.getScene()))
                .filter(chunk -> Boolean.TRUE.equals(chunk.getEnabled()) && Boolean.TRUE.equals(chunk.getDocument().getEnabled()))
                .filter(chunk -> "READY".equals(chunk.getDocument().getStatus()))
                .filter(chunk -> chunk.getDocument().getSource() != null && !chunk.getDocument().getSource().isBlank())
                .filter(chunk -> chunk.getDocument().getVersion() != null && !chunk.getDocument().getVersion().isBlank())
                .toList();
        if (active.isEmpty()) return List.of();

        Map<Long, Double> scores = new HashMap<>();
        Map<Long, Boolean> vectorMatches = new HashMap<>();
        List<RagChunk> keyword = active.stream()
                .filter(chunk -> keywordOverlap(query, chunk) > 0)
                .sorted(Comparator.comparingInt((RagChunk chunk) -> keywordOverlap(query, chunk)).reversed()
                        .thenComparing(RagChunk::getId))
                .limit(Math.max(limit, 12))
                .toList();
        for (int i = 0; i < keyword.size(); i++) {
            scores.put(keyword.get(i).getId(), 1.0 / (60 + i + 1));
        }

        try {
            if (embedding.configured()) {
                List<ChromaClient.DocumentChunkMatch> matches = chroma.queryDocumentChunks(
                        embedding.embed(query), scene, Math.max(limit, 12));
                Map<Long, RagChunk> activeById = new HashMap<>();
                for (RagChunk chunk : active) activeById.put(chunk.getId(), chunk);
                for (int i = 0; i < matches.size(); i++) {
                    ChromaClient.DocumentChunkMatch match = matches.get(i);
                    if (activeById.containsKey(match.chunkId()) && match.distance() < 0.5) {
                        scores.merge(match.chunkId(), 1.0 / (60 + i + 1), Double::sum);
                        vectorMatches.put(match.chunkId(), true);
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // Keyword retrieval remains available when embedding or Chroma is unavailable.
        }

        return active.stream()
                .filter(chunk -> scores.containsKey(chunk.getId()))
                .sorted(Comparator.comparingDouble((RagChunk chunk) -> scores.get(chunk.getId())).reversed()
                        .thenComparing(RagChunk::getId))
                .limit(limit)
                .map(chunk -> new RagDocumentHit(
                        chunk.getId(), chunk.getDocument().getId(), chunk.getScene(), chunk.getDocument().getTitle(), chunk.getContent(),
                        chunk.getDocument().getSource(), chunk.getDocument().getVersion(), chunk.getDocument().getDocType(),
                        scores.get(chunk.getId()), Boolean.TRUE.equals(vectorMatches.get(chunk.getId())), chunk.getDocument().getReviewStatus()))
                .toList();
    }

    private int keywordOverlap(String query, RagChunk chunk) {
        String keywords = Objects.toString(chunk.getKeywords(), "");
        String normalizedQuery = query.toLowerCase(Locale.ROOT);
        int keywordMatches = (int) Arrays.stream(keywords.split("[,，;；\\s]+"))
                .filter(word -> !word.isBlank() && normalizedQuery.contains(word.toLowerCase(Locale.ROOT)))
                .distinct().count();
        if (keywordMatches > 0) return keywordMatches;
        String content = Objects.toString(chunk.getContent(), "").toLowerCase(Locale.ROOT);
        return content.contains(normalizedQuery) ? 1 : 0;
    }
}
