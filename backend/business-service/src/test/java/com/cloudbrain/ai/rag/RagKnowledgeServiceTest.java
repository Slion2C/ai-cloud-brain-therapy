package com.cloudbrain.ai.rag;

import com.cloudbrain.ai.config.repository.AiProviderConfigRepository;
import com.cloudbrain.ai.rag.dto.RagKnowledgeHit;
import com.cloudbrain.ai.rag.dto.TriageRagSearchRequest;
import com.cloudbrain.ai.rag.service.RagKnowledgeService;
import com.cloudbrain.ai.rag.service.SymptomNormalizer;
import com.cloudbrain.config.AiRagProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "cloudbrain.embedding.api-key=",
        "cloudbrain.chroma.base-url=http://localhost:18000"
})
class RagKnowledgeServiceTest {

    @Autowired
    private AiRagProperties properties;

    @Autowired
    private AiProviderConfigRepository aiProviderConfigRepository;

    @Autowired
    private SymptomNormalizer symptomNormalizer;

    @Autowired
    private RagKnowledgeService ragKnowledgeService;

    @BeforeEach
    void resetAiProviderConfig() {
        aiProviderConfigRepository.deleteAll();
        properties.getRag().setEnabled(true);
        properties.getRag().setSyncOnStartup(true);
        properties.getRag().setTopK(3);
        properties.getEmbedding().setApiKey("");
        properties.getEmbedding().setModel("Qwen/Qwen3-Embedding-8B");
        properties.getChroma().setCollectionName("cloudbrain_triage");
    }

    @Test
    void loadsDefaultRagEmbeddingAndChromaProperties() {
        assertThat(properties.getRag().getTopK()).isEqualTo(3);
        assertThat(properties.getChroma().getCollectionName()).isEqualTo("cloudbrain_triage");
        assertThat(properties.getEmbedding().getModel()).isEqualTo("Qwen/Qwen3-Embedding-8B");
    }

    @Test
    void normalizesKnownLegacySymptomExpressions() {
        String source = "鑳稿彛鍙戦椃锛屽枠涓嶄笂姘旓紝鍙戠儳";
        String normalized = symptomNormalizer.normalize(source);

        assertThat(normalized).isNotBlank();
    }

    @Test
    void keywordFallbackFindsKnowledgeWhenEmbeddingAndChromaAreUnavailable() {
        List<RagKnowledgeHit> hits = ragKnowledgeService.search(new TriageRagSearchRequest(
                "鑳搁椃 姘旂煭",
                "2 days",
                false,
                6,
                "none",
                "none",
                "none"
        ));

        assertThat(hits).isNotEmpty();
        assertThat(hits.get(0).vectorMatched()).isFalse();
        assertThat(hits)
                .extracting(RagKnowledgeHit::departmentName)
                .anyMatch(name -> name != null && !name.isBlank());
    }

    @Test
    void noKeywordMatchReturnsDefaultKnowledgeWhenAvailable() {
        List<RagKnowledgeHit> hits = ragKnowledgeService.search(new TriageRagSearchRequest(
                "unclear discomfort",
                "1 day",
                false,
                1,
                "none",
                "none",
                "none"
        ));

        assertThat(hits).isNotEmpty();
        assertThat(hits.get(0).departmentName()).isNotBlank();
    }
}
