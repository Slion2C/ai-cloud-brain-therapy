package com.cloudbrain.ai.springai;

import com.cloudbrain.ai.config.repository.AiProviderConfigRepository;
import com.cloudbrain.ai.llm.dto.LlmCallResult;
import com.cloudbrain.config.AiRagProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "cloudbrain.llm.api-key=",
        "cloudbrain.embedding.api-key="})
class SpringAiAdapterFallbackTest {

    @Autowired
    private CloudBrainChatClient chatClient;

    @Autowired
    private CloudBrainEmbeddingClient embeddingClient;

    @Autowired
    private AiProviderConfigRepository aiProviderConfigRepository;

    @Autowired
    private AiRagProperties properties;

    @BeforeEach
    void resetAiProviderConfig() {
        aiProviderConfigRepository.deleteAll();
        properties.getLlm().setEnabled(true);
        properties.getLlm().setBaseUrl("https://api.siliconflow.cn/v1");
        properties.getLlm().setApiKey("");
        properties.getLlm().setModel("Qwen/Qwen2.5-72B-Instruct");
        properties.getEmbedding().setBaseUrl("https://api.siliconflow.cn/v1");
        properties.getEmbedding().setApiKey("");
        properties.getEmbedding().setModel("Qwen/Qwen3-Embedding-8B");
    }

    @Test
    void chatReturnsFailureWithoutApiKey() {
        LlmCallResult result = chatClient.chat("test prompt");

        assertThat(result.success()).isFalse();
        assertThat(result.modelUsed()).isFalse();
        assertThat(result.errorMessage()).contains("API Key");
    }

    @Test
    void embeddingReportsUnconfiguredWithoutApiKey() {
        assertThat(embeddingClient.configured()).isFalse();
        assertThatThrownBy(() -> embeddingClient.embed("test text"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Embedding");
    }
}
