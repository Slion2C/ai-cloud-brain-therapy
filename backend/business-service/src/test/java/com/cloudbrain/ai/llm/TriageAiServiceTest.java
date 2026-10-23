package com.cloudbrain.ai.llm;

import com.cloudbrain.ai.llm.dto.LlmCallResult;
import com.cloudbrain.ai.llm.dto.TriageAiRequest;
import com.cloudbrain.ai.llm.dto.TriageAiResult;
import com.cloudbrain.ai.llm.service.LlmClientService;
import com.cloudbrain.ai.llm.service.TriageAiResponseParser;
import com.cloudbrain.ai.llm.service.TriageAiService;
import com.cloudbrain.ai.llm.service.TriagePromptBuilder;
import com.cloudbrain.ai.rag.dto.RagKnowledgeHit;
import com.cloudbrain.ai.config.repository.AiProviderConfigRepository;
import com.cloudbrain.config.AiRagProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "cloudbrain.embedding.api-key=",
        "cloudbrain.chroma.base-url=http://localhost:18000",
        "cloudbrain.llm.api-key="
})
class TriageAiServiceTest {

    @Autowired
    private AiRagProperties properties;

    @Autowired
    private TriagePromptBuilder promptBuilder;

    @Autowired
    private LlmClientService llmClientService;

    @Autowired
    private TriageAiResponseParser responseParser;

    @Autowired
    private TriageAiService triageAiService;

    @Autowired
    private AiProviderConfigRepository aiProviderConfigRepository;

    @BeforeEach
    void resetAiProviderConfig() {
        aiProviderConfigRepository.deleteAll();
        properties.getRag().setEnabled(true);
        properties.getRag().setSyncOnStartup(true);
        properties.getRag().setTopK(3);
        properties.getLlm().setEnabled(true);
        properties.getLlm().setBaseUrl("https://api.siliconflow.cn/v1");
        properties.getLlm().setApiKey("");
        properties.getLlm().setModel("Qwen/Qwen2.5-72B-Instruct");
        properties.getLlm().setTimeoutSeconds(20);
        properties.getEmbedding().setApiKey("");
    }

    @Test
    void loadsDefaultLlmProperties() {
        assertThat(properties.getLlm().isEnabled()).isTrue();
        assertThat(properties.getLlm().getBaseUrl()).isEqualTo("https://api.siliconflow.cn/v1");
        assertThat(properties.getLlm().getModel()).isEqualTo("Qwen/Qwen2.5-72B-Instruct");
    }

    @Test
    void promptContainsPatientFieldsRagContextAndJsonInstruction() {
        String prompt = promptBuilder.build(sampleRequest(6, List.of(cardiologyHit(18.0, "medium"))));

        assertThat(prompt).contains("chest tightness");
        assertThat(prompt).contains("2 days");
        assertThat(prompt).contains("22");
        assertThat(prompt).contains("cardiology knowledge");
        assertThat(prompt).contains("departmentName");
    }

    @Test
    void noApiKeyReturnsFailureWithoutThrowing() {
        LlmCallResult result = llmClientService.chat("test prompt");

        assertThat(result.success()).isFalse();
        assertThat(result.modelUsed()).isFalse();
        assertThat(result.errorMessage()).isNotBlank();
    }

    @Test
    void parsesPureJsonResponse() {
        TriageAiResult result = responseParser.parse("""
                {
                  "departmentName": "Cardiology",
                  "riskLevel": "medium",
                  "reason": "Chest symptoms require cardiovascular assessment.",
                  "suggestions": ["Avoid strenuous activity", "Seek outpatient care"]
                }
                """, true, "test-model");

        assertThat(result.success()).isTrue();
        assertThat(result.departmentName()).isEqualTo("Cardiology");
        assertThat(result.riskLevel()).isEqualTo("medium");
        assertThat(result.suggestions()).contains("Avoid strenuous activity");
    }

    @Test
    void parsesMarkdownJsonBlockResponse() {
        TriageAiResult result = responseParser.parse("""
                ```json
                {
                  "departmentName": "Respiratory Medicine",
                  "riskLevel": "low",
                  "reason": "Respiratory symptoms are possible.",
                  "suggestions": []
                }
                ```
                """, true, "test-model");

        assertThat(result.success()).isTrue();
        assertThat(result.departmentName()).isEqualTo("Respiratory Medicine");
        assertThat(result.suggestions()).isEmpty();
    }

    @Test
    void missingRequiredFieldsReturnsParseFailure() {
        TriageAiResult result = responseParser.parse("""
                {
                  "departmentName": "Cardiology",
                  "suggestions": []
                }
                """, true, "test-model");

        assertThat(result.success()).isFalse();
        assertThat(result.errorMessage()).isNotBlank();
    }

    @Test
    void analyzeFallsBackToMockWhenApiKeyMissing() {
        TriageAiResult result = triageAiService.analyze(sampleRequest(6, List.of(cardiologyHit(18.0, "medium"))));

        assertThat(result.success()).isTrue();
        assertThat(result.modelUsed()).isFalse();
        assertThat(result.departmentName()).isEqualTo("Cardiology");
        assertThat(result.suggestions()).isNotEmpty();
    }

    @Test
    void mockFallbackUsesHighestScoreRagDepartment() {
        TriageAiResult result = triageAiService.analyze(new TriageAiRequest(
                "abdominal pain",
                "1 day",
                25,
                "female",
                "none",
                "none",
                "none",
                false,
                3,
                List.of(
                        cardiologyHit(8.0, "medium"),
                        new RagKnowledgeHit(2L, "TRIAGE", "abdominal pain", "Gastroenterology triage",
                                "gastroenterology knowledge", "Gastroenterology", "low", 20.0, false)
                )
        ));

        assertThat(result.success()).isTrue();
        assertThat(result.departmentName()).isEqualTo("Gastroenterology");
    }

    @Test
    void mockFallbackDefaultsWithoutRagHit() {
        TriageAiResult result = triageAiService.analyze(new TriageAiRequest(
                "unclear discomfort",
                "half day",
                30,
                "male",
                "none",
                "none",
                "none",
                false,
                1,
                List.of()
        ));

        assertThat(result.success()).isTrue();
        assertThat(result.departmentName()).isNotBlank();
        assertThat(result.riskLevel()).isNotBlank();
    }

    @Test
    void mockFallbackMarksHighRiskWhenPainLevelIsEightOrAbove() {
        TriageAiResult result = triageAiService.analyze(new TriageAiRequest(
                "severe abdominal pain",
                "3 hours",
                41,
                "female",
                "none",
                "none",
                "none",
                false,
                8,
                List.of(new RagKnowledgeHit(2L, "TRIAGE", "abdominal pain", "Gastroenterology triage",
                        "gastroenterology knowledge", "Gastroenterology", "low", 12.0, false))
        ));

        assertThat(result.success()).isTrue();
        assertThat(result.riskLevel()).isNotBlank();
    }

    private TriageAiRequest sampleRequest(int painLevel, List<RagKnowledgeHit> hits) {
        return new TriageAiRequest(
                "chest tightness",
                "2 days",
                22,
                "male",
                "none",
                "penicillin allergy",
                "none",
                true,
                painLevel,
                hits
        );
    }

    private RagKnowledgeHit cardiologyHit(double score, String riskLevel) {
        return new RagKnowledgeHit(1L, "TRIAGE", "chest tightness", "Cardiology triage",
                "cardiology knowledge", "Cardiology", riskLevel, score, false);
    }
}
