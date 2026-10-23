package com.cloudbrain.ai.rag.service;

import com.cloudbrain.ai.rag.domain.RagKnowledge;
import com.cloudbrain.ai.rag.dto.RagKnowledgeHit;
import com.cloudbrain.ai.rag.dto.TriageRagSearchRequest;
import com.cloudbrain.ai.rag.repository.RagKnowledgeRepository;
import com.cloudbrain.config.AiRagProperties;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class RagKnowledgeService {

    private final AiRagProperties properties;
    private final RagKnowledgeRepository ragKnowledgeRepository;
    private final SymptomNormalizer symptomNormalizer;
    private final RagMatchScorer ragMatchScorer;
    private final SiliconFlowEmbeddingClient embeddingClient;
    private final ChromaClient chromaClient;
    private final RagDocumentSearchService documentSearch;

    public RagKnowledgeService(AiRagProperties properties,
                               RagKnowledgeRepository ragKnowledgeRepository,
                               SymptomNormalizer symptomNormalizer,
                               RagMatchScorer ragMatchScorer,
                               SiliconFlowEmbeddingClient embeddingClient,
                               ChromaClient chromaClient,
                               RagDocumentSearchService documentSearch) {
        this.properties = properties;
        this.ragKnowledgeRepository = ragKnowledgeRepository;
        this.symptomNormalizer = symptomNormalizer;
        this.ragMatchScorer = ragMatchScorer;
        this.embeddingClient = embeddingClient;
        this.chromaClient = chromaClient;
        this.documentSearch = documentSearch;
    }

    public List<RagKnowledgeHit> search(TriageRagSearchRequest request) {
        String normalizedText = symptomNormalizer.normalize(request.toSearchText());
        List<RagKnowledgeHit> hits = searchByVector(normalizedText, request);
        if (hits.isEmpty()) {
            hits = searchByKeyword(normalizedText, request);
        }
        List<RagKnowledgeHit> documentHits = documentSearch.search("GENERAL", normalizedText, properties.getRag().getTopK()).stream()
                .map(RagKnowledgeHit::of)
                .toList();
        if (!documentHits.isEmpty()) {
            hits = java.util.stream.Stream.concat(hits.stream(), documentHits.stream())
                    .sorted(Comparator.comparingDouble(RagKnowledgeHit::score).reversed())
                    .limit(properties.getRag().getTopK())
                    .toList();
        }
        if (hits.isEmpty()) {
            hits = defaultGeneralKnowledge();
        }
        return hits.stream()
                .sorted(Comparator.comparingDouble(RagKnowledgeHit::score).reversed())
                .limit(properties.getRag().getTopK())
                .toList();
    }

    private List<RagKnowledgeHit> searchByVector(String normalizedText, TriageRagSearchRequest request) {
        try {
            if (!embeddingClient.configured() || !chromaClient.available()) {
                return List.of();
            }
            List<Double> embedding = embeddingClient.embed(normalizedText);
            List<ChromaClient.ChromaMatch> matches = chromaClient.query(embedding, properties.getRag().getTopK());
            Map<Long, RagKnowledgeHit> hits = new LinkedHashMap<>();
            for (ChromaClient.ChromaMatch match : matches) {
                ragKnowledgeRepository.findById(match.ragKnowledgeId()).ifPresent(knowledge -> {
                    double score = ragMatchScorer.score(knowledge, normalizedText, request, match.score());
                    hits.put(knowledge.getId(), RagKnowledgeHit.of(knowledge, score, true));
                });
            }
            return List.copyOf(hits.values());
        } catch (Exception exception) {
            return List.of();
        }
    }

    private List<RagKnowledgeHit> searchByKeyword(String normalizedText, TriageRagSearchRequest request) {
        return ragKnowledgeRepository.findBySceneAndEnabledTrue("TRIAGE")
                .stream()
                .map(knowledge -> RagKnowledgeHit.of(
                        knowledge,
                        ragMatchScorer.score(knowledge, normalizedText, request, 0),
                        false
                ))
                .filter(hit -> hit.score() > basePriority(hit))
                .sorted(Comparator.comparingDouble(RagKnowledgeHit::score).reversed())
                .limit(properties.getRag().getTopK())
                .toList();
    }

    private double basePriority(RagKnowledgeHit hit) {
        return ragKnowledgeRepository.findById(hit.ragKnowledgeId())
                .map(knowledge -> knowledge.getPriority() == null ? 0 : knowledge.getPriority())
                .orElse(0);
    }

    private List<RagKnowledgeHit> defaultGeneralKnowledge() {
        return ragKnowledgeRepository.findFirstBySceneAndDepartmentNameAndEnabledTrue("TRIAGE", "全科医学科")
                .map(knowledge -> List.of(RagKnowledgeHit.of(knowledge, 1, false)))
                .orElseGet(List::of);
    }
}
