package com.cloudbrain.ai.rag.service;

import com.cloudbrain.ai.rag.domain.RagKnowledge;
import com.cloudbrain.ai.rag.repository.RagKnowledgeRepository;
import com.cloudbrain.config.AiRagProperties;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class RagVectorSyncService implements ApplicationRunner {

    private final AiRagProperties properties;
    private final RagKnowledgeRepository ragKnowledgeRepository;
    private final SiliconFlowEmbeddingClient embeddingClient;
    private final ChromaClient chromaClient;

    public RagVectorSyncService(AiRagProperties properties,
                                RagKnowledgeRepository ragKnowledgeRepository,
                                SiliconFlowEmbeddingClient embeddingClient,
                                ChromaClient chromaClient) {
        this.properties = properties;
        this.ragKnowledgeRepository = ragKnowledgeRepository;
        this.embeddingClient = embeddingClient;
        this.chromaClient = chromaClient;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.getRag().isEnabled() || !properties.getRag().isSyncOnStartup()) {
            return;
        }
        try {
            syncTriageKnowledge();
        } catch (Exception ignored) {
            // RAG vector sync is best-effort; keyword fallback keeps the backend usable.
        }
    }

    @Transactional
    public void syncTriageKnowledge() {
        if (!embeddingClient.configured() || !chromaClient.available()) {
            return;
        }
        chromaClient.ensureCollection();
        List<RagKnowledge> knowledgeList = ragKnowledgeRepository.findBySceneAndEnabledTrue("TRIAGE");
        for (RagKnowledge knowledge : knowledgeList) {
            String vectorId = "rag_knowledge:" + knowledge.getId();
            String document = toEmbeddingText(knowledge);
            List<Double> embedding = embeddingClient.embed(document);
            chromaClient.upsert(vectorId, embedding, document, Map.of(
                    "ragKnowledgeId", knowledge.getId(),
                    "scene", knowledge.getScene(),
                    "primaryKeyword", knowledge.getPrimaryKeyword(),
                    "departmentName", knowledge.getDepartmentName(),
                    "riskLevel", knowledge.getRiskLevel(),
                    "priority", knowledge.getPriority()
            ));
            knowledge.markVectorSynced(vectorId);
            ragKnowledgeRepository.save(knowledge);
        }
    }

    private String toEmbeddingText(RagKnowledge knowledge) {
        return String.join(" ",
                knowledge.getTitle(),
                knowledge.getPrimaryKeyword(),
                knowledge.getSynonymsJson() == null ? "" : knowledge.getSynonymsJson(),
                knowledge.getContent(),
                knowledge.getDepartmentName(),
                knowledge.getRiskLevel()
        );
    }
}
