package com.cloudbrain.ai.rag.service;

import com.cloudbrain.config.AiRagProperties;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class ChromaClient {

    private final AiRagProperties properties;
    private final RestClient restClient;

    public ChromaClient(AiRagProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.restClient = restClientBuilder.build();
    }

    public boolean available() {
        try {
            restClient.get()
                    .uri(properties.getChroma().getBaseUrl() + "/api/v1/heartbeat")
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (Exception exception) {
            return false;
        }
    }

    public void ensureCollection() {
        restClient.post()
                .uri(properties.getChroma().getBaseUrl() + "/api/v1/collections")
                .body(Map.of("name", properties.getChroma().getCollectionName(), "get_or_create", true))
                .retrieve()
                .toBodilessEntity();
    }

    public void upsert(String id, List<Double> embedding, String document, Map<String, Object> metadata) {
        restClient.post()
                .uri(properties.getChroma().getBaseUrl() + "/api/v1/collections/" + properties.getChroma().getCollectionName() + "/upsert")
                .body(Map.of(
                        "ids", List.of(id),
                        "embeddings", List.of(embedding),
                        "documents", List.of(document),
                        "metadatas", List.of(metadata)
                ))
                .retrieve()
                .toBodilessEntity();
    }

    @SuppressWarnings("unchecked")
    public List<ChromaMatch> query(List<Double> embedding, int topK) {
        Map<String, Object> response = restClient.post()
                .uri(properties.getChroma().getBaseUrl() + "/api/v1/collections/" + properties.getChroma().getCollectionName() + "/query")
                .body(Map.of(
                        "query_embeddings", List.of(embedding),
                        "n_results", topK,
                        "include", List.of("metadatas", "distances")
                ))
                .retrieve()
                .body(Map.class);
        if (response == null) {
            return List.of();
        }
        Object metadatasObject = response.get("metadatas");
        Object distancesObject = response.get("distances");
        if (!(metadatasObject instanceof List<?> metadatasOuter) || metadatasOuter.isEmpty()) {
            return List.of();
        }
        List<?> metadatas = (List<?>) metadatasOuter.get(0);
        List<?> distances = distancesObject instanceof List<?> distancesOuter && !distancesOuter.isEmpty()
                ? (List<?>) distancesOuter.get(0)
                : List.of();
        List<ChromaMatch> matches = new ArrayList<>();
        for (int i = 0; i < metadatas.size(); i++) {
            Object metadataObject = metadatas.get(i);
            if (metadataObject instanceof Map<?, ?> metadata) {
                Object id = metadata.get("ragKnowledgeId");
                double distance = i < distances.size() && distances.get(i) instanceof Number number ? number.doubleValue() : 1.0;
                if (id instanceof Number number) {
                    matches.add(new ChromaMatch(number.longValue(), Math.max(0, 1 - distance)));
                }
            }
        }
        return matches;
    }

    public record ChromaMatch(Long ragKnowledgeId, double score) {
    }

    public List<DocumentChunkMatch> queryDocumentChunks(List<Double> embedding, String scene, int topK) {
        Map<String, Object> response = restClient.post()
                .uri(properties.getChroma().getBaseUrl() + "/api/v1/collections/" + properties.getChroma().getCollectionName() + "/query")
                .body(Map.of("query_embeddings", List.of(embedding), "n_results", topK,
                        "where", Map.of("scene", scene), "include", List.of("metadatas", "distances")))
                .retrieve().body(Map.class);
        if (response == null || !(response.get("metadatas") instanceof List<?> outer) || outer.isEmpty()
                || !(outer.get(0) instanceof List<?> metadata)) return List.of();
        List<?> distances = response.get("distances") instanceof List<?> distanceOuter && !distanceOuter.isEmpty()
                && distanceOuter.get(0) instanceof List<?> values ? values : List.of();
        List<DocumentChunkMatch> matches = new ArrayList<>();
        for (int i = 0; i < metadata.size(); i++) {
            if (metadata.get(i) instanceof Map<?, ?> item && item.get("chunkId") instanceof Number id) {
                double distance = i < distances.size() && distances.get(i) instanceof Number number ? number.doubleValue() : 1.0;
                matches.add(new DocumentChunkMatch(id.longValue(), distance));
            }
        }
        return matches;
    }

    public record DocumentChunkMatch(Long chunkId, double distance) {}
}
