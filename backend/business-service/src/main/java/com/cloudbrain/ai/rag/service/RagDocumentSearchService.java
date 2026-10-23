package com.cloudbrain.ai.rag.service;

import com.cloudbrain.ai.rag.domain.RagChunk;
import com.cloudbrain.ai.rag.dto.RagDocumentHit;
import com.cloudbrain.ai.rag.repository.RagChunkRepository;
import com.cloudbrain.config.AiRagProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class RagDocumentSearchService {
    private final RagChunkRepository repository;
    private final SiliconFlowEmbeddingClient embedding;
    private final ChromaClient chroma;
    private final AiRagProperties properties;

    public RagDocumentSearchService(RagChunkRepository repository, SiliconFlowEmbeddingClient embedding,
                                    ChromaClient chroma, AiRagProperties properties) {
        this.repository = repository;
        this.embedding = embedding;
        this.chroma = chroma;
        this.properties = properties;
    }

    @Transactional(readOnly = true)
    public List<RagDocumentHit> search(String scene, String query, int topK) {
        if (!properties.getRag().isEnabled() || scene == null || scene.isBlank() || query == null || query.isBlank()) return List.of();
        int limit = Math.max(1, topK);
        List<RagChunk> active = repository.findBySceneWithDocument(scene).stream()
                .filter(chunk -> Boolean.TRUE.equals(chunk.getEnabled()) && Boolean.TRUE.equals(chunk.getDocument().getEnabled()))
                .filter(chunk -> "READY".equals(chunk.getDocument().getStatus()))
                .filter(chunk -> chunk.getDocument().getSource() != null && !chunk.getDocument().getSource().isBlank())
                .filter(chunk -> chunk.getDocument().getVersion() != null && !chunk.getDocument().getVersion().isBlank()).toList();
        if (active.isEmpty()) return List.of();
        Map<Long, Double> scores = new HashMap<>();
        Map<Long, Boolean> vectors = new HashMap<>();
        List<RagChunk> keyword = active.stream().filter(c -> keywordOverlap(query, c) > 0)
                .sorted(Comparator.comparingInt((RagChunk c) -> keywordOverlap(query, c)).reversed().thenComparing(RagChunk::getId))
                .limit(Math.max(limit, 12)).toList();
        for (int i = 0; i < keyword.size(); i++) scores.put(keyword.get(i).getId(), 1.0 / (60 + i + 1));
        try {
            if (embedding.configured()) {
                List<ChromaClient.DocumentChunkMatch> matches = chroma.queryDocumentChunks(embedding.embed(query), scene, Math.max(limit, 12));
                Map<Long, RagChunk> byId = new HashMap<>(); for (RagChunk c : active) byId.put(c.getId(), c);
                for (int i = 0; i < matches.size(); i++) {
                    ChromaClient.DocumentChunkMatch match = matches.get(i);
                    if (byId.containsKey(match.chunkId()) && match.distance() < 0.5) {
                        scores.merge(match.chunkId(), 1.0 / (60 + i + 1), Double::sum); vectors.put(match.chunkId(), true);
                    }
                }
            }
        } catch (RuntimeException ignored) { }
        return active.stream().filter(c -> scores.containsKey(c.getId()))
                .sorted(Comparator.comparingDouble((RagChunk c) -> scores.get(c.getId())).reversed().thenComparing(RagChunk::getId))
                .limit(limit).map(c -> new RagDocumentHit(c.getId(), c.getDocument().getId(), c.getScene(), c.getDocument().getTitle(),
                        c.getContent(), c.getDocument().getSource(), c.getDocument().getVersion(), c.getDocument().getDocType(),
                        scores.get(c.getId()), Boolean.TRUE.equals(vectors.get(c.getId())))).toList();
    }

    private int keywordOverlap(String query, RagChunk chunk) {
        String normalized = query.toLowerCase(Locale.ROOT);
        int matches = (int) Arrays.stream(Objects.toString(chunk.getKeywords(), "").split("[,，;；\\s]+"))
                .filter(word -> !word.isBlank() && normalized.contains(word.toLowerCase(Locale.ROOT))).distinct().count();
        if (matches > 0) return matches;
        return Objects.toString(chunk.getContent(), "").toLowerCase(Locale.ROOT).contains(normalized) ? 1 : 0;
    }
}
