package com.cloudbrain.ai.rag.service;

import com.cloudbrain.config.AiRagProperties;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class ChromaClient {

    public static final String EXAM_COLLECTION = "cloudbrain_exam";

    private String examCollectionsUrl() {
        return properties.getChroma().getBaseUrl() + "/api/v2/tenants/default_tenant/databases/default_database/collections";
    }

    private String examCollectionId(String scene) {
        Map<?, ?> collection = restClient.post()
                .uri(examCollectionsUrl())
                .body(Map.of("name", scene.startsWith("LAB_")?"cloudbrain_lab":EXAM_COLLECTION, "get_or_create", true, "metadata", Map.of("hnsw:space", "cosine")))
                .retrieve().body(Map.class);
        if (collection == null || collection.get("id") == null) throw new IllegalStateException("检查知识集合不可用");
        return collection.get("id").toString();
    }

    public void upsertExam(String id, List<Double> embedding, String document, Map<String, Object> metadata) {
        restClient.post().uri(examCollectionsUrl() + "/" + examCollectionId(metadata.get("scene").toString()) + "/upsert")
                .body(Map.of("ids", List.of(id), "embeddings", List.of(embedding), "documents", List.of(document), "metadatas", List.of(metadata)))
                .retrieve().toBodilessEntity();
    }

    public List<ExamChunkMatch> queryExam(List<Double> embedding, String scene, int topK) {
        Map<?, ?> response = restClient.post()
                .uri(examCollectionsUrl() + "/" + examCollectionId(scene) + "/query")
                .body(Map.of("query_embeddings", List.of(embedding), "n_results", topK,
                        "where", Map.of("scene", scene), "include", List.of("metadatas", "distances")))
                .retrieve().body(Map.class);
        List<ExamChunkMatch> result = new ArrayList<>();
        if (response != null && response.get("metadatas") instanceof List<?> outer && !outer.isEmpty()
                && outer.get(0) instanceof List<?> metadata && response.get("distances") instanceof List<?> distances
                && !distances.isEmpty() && distances.get(0) instanceof List<?> values) {
            for (int i = 0; i < metadata.size(); i++) {
                if (metadata.get(i) instanceof Map<?, ?> item && item.get("chunkId") instanceof Number id
                        && i < values.size() && values.get(i) instanceof Number distance)
                    result.add(new ExamChunkMatch(id.longValue(), distance.doubleValue()));
            }
        }
        return result;
    }

    public record ExamChunkMatch(Long chunkId, double distance) {}

    public List<DocumentChunkMatch> queryDocumentChunks(List<Double> embedding, String scene, int topK) {
        String collection = "MANAGEMENT".equals(scene) ? "cloudbrain_management" : properties.getChroma().getCollectionName();
        Map<?, ?> response = restClient.post()
                .uri(examCollectionsUrl() + "/" + collectionId(collection) + "/query")
                .body(Map.of("query_embeddings", List.of(embedding), "n_results", topK,
                        "where", Map.of("scene", scene), "include", List.of("metadatas", "distances")))
                .retrieve().body(Map.class);
        List<DocumentChunkMatch> result = new ArrayList<>();
        if (response != null && response.get("metadatas") instanceof List<?> outer && !outer.isEmpty()
                && outer.get(0) instanceof List<?> metadata && response.get("distances") instanceof List<?> distances
                && !distances.isEmpty() && distances.get(0) instanceof List<?> values) {
            for (int i = 0; i < metadata.size(); i++) {
                if (metadata.get(i) instanceof Map<?, ?> item && item.get("chunkId") instanceof Number id
                        && i < values.size() && values.get(i) instanceof Number distance) {
                    result.add(new DocumentChunkMatch(id.longValue(), distance.doubleValue()));
                }
            }
        }
        return result;
    }

    public record DocumentChunkMatch(Long chunkId, double distance) {}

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
            try {
                restClient.get().uri(properties.getChroma().getBaseUrl()+"/api/v2/heartbeat").retrieve().toBodilessEntity();
                return true;
            } catch(Exception unavailable) { return false; }
        }
    }

    public void ensureCollection() {
        collectionId(properties.getChroma().getCollectionName());
    }

    private String collectionId(String name) {
        Map<?, ?> collection=restClient.post().uri(examCollectionsUrl())
                .body(Map.of("name",name,"get_or_create",true)).retrieve().body(Map.class);
        if(collection==null || collection.get("id")==null) throw new IllegalStateException("知识集合不可用");
        return collection.get("id").toString();
    }

    public void upsertManagement(String id,List<Double> embedding,String document,Map<String,Object> metadata) {
        restClient.post().uri(examCollectionsUrl()+"/"+collectionId("cloudbrain_management")+"/upsert")
                .body(Map.of("ids",List.of(id),"embeddings",List.of(embedding),"documents",List.of(document),"metadatas",List.of(metadata)))
                .retrieve().toBodilessEntity();
    }

    public void upsert(String id, List<Double> embedding, String document, Map<String, Object> metadata) {
        restClient.post()
                .uri(examCollectionsUrl() + "/" + collectionId(properties.getChroma().getCollectionName()) + "/upsert")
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
                .uri(examCollectionsUrl() + "/" + collectionId(properties.getChroma().getCollectionName()) + "/query")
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
}
