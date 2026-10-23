package com.cloudbrain.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AiRagPropertiesTest {

    @Test
    void defaultValues_shouldBeConfigured() {
        AiRagProperties properties = new AiRagProperties();

        // Rag defaults
        assertThat(properties.getRag().isEnabled()).isTrue();
        assertThat(properties.getRag().isSyncOnStartup()).isTrue();
        assertThat(properties.getRag().getTopK()).isEqualTo(3);

        // Embedding defaults
        assertThat(properties.getEmbedding().getBaseUrl()).isEqualTo("https://api.siliconflow.cn/v1");
        assertThat(properties.getEmbedding().getApiKey()).isEmpty();
        assertThat(properties.getEmbedding().getModel()).isEqualTo("Qwen/Qwen3-Embedding-8B");
        assertThat(properties.getEmbedding().getTimeoutSeconds()).isEqualTo(15);

        // Chroma defaults
        assertThat(properties.getChroma().getBaseUrl()).isEqualTo("http://localhost:8000");
        assertThat(properties.getChroma().getCollectionName()).isEqualTo("cloudbrain_triage");

        // LLM defaults
        assertThat(properties.getLlm().isEnabled()).isTrue();
        assertThat(properties.getLlm().getBaseUrl()).isEqualTo("https://api.siliconflow.cn/v1");
        assertThat(properties.getLlm().getApiKey()).isEmpty();
        assertThat(properties.getLlm().getModel()).isEqualTo("Qwen/Qwen2.5-72B-Instruct");
        assertThat(properties.getLlm().getTimeoutSeconds()).isEqualTo(20);
    }

    @Test
    void rag_settersAndGetters_shouldWork() {
        AiRagProperties properties = new AiRagProperties();
        AiRagProperties.Rag rag = properties.getRag();

        rag.setEnabled(false);
        rag.setSyncOnStartup(false);
        rag.setTopK(10);

        assertThat(properties.getRag().isEnabled()).isFalse();
        assertThat(properties.getRag().isSyncOnStartup()).isFalse();
        assertThat(properties.getRag().getTopK()).isEqualTo(10);
    }

    @Test
    void embedding_settersAndGetters_shouldWork() {
        AiRagProperties properties = new AiRagProperties();
        AiRagProperties.Embedding embedding = properties.getEmbedding();

        embedding.setBaseUrl("https://custom-embedding.example.com");
        embedding.setApiKey("sk-test-key");
        embedding.setModel("custom-model");
        embedding.setTimeoutSeconds(30);

        assertThat(embedding.getBaseUrl()).isEqualTo("https://custom-embedding.example.com");
        assertThat(embedding.getApiKey()).isEqualTo("sk-test-key");
        assertThat(embedding.getModel()).isEqualTo("custom-model");
        assertThat(embedding.getTimeoutSeconds()).isEqualTo(30);
    }

    @Test
    void embedding_defaultApiKey_isEmptyString() {
        AiRagProperties properties = new AiRagProperties();
        assertThat(properties.getEmbedding().getApiKey()).isNotNull().isEmpty();
    }

    @Test
    void chroma_settersAndGetters_shouldWork() {
        AiRagProperties properties = new AiRagProperties();
        AiRagProperties.Chroma chroma = properties.getChroma();

        chroma.setBaseUrl("http://chroma-custom:8001");
        chroma.setCollectionName("custom_collection");

        assertThat(chroma.getBaseUrl()).isEqualTo("http://chroma-custom:8001");
        assertThat(chroma.getCollectionName()).isEqualTo("custom_collection");
    }

    @Test
    void llm_settersAndGetters_shouldWork() {
        AiRagProperties properties = new AiRagProperties();
        AiRagProperties.Llm llm = properties.getLlm();

        llm.setEnabled(false);
        llm.setBaseUrl("https://custom-llm.example.com");
        llm.setApiKey("sk-llm-test-key");
        llm.setModel("gpt-4");
        llm.setTimeoutSeconds(60);

        assertThat(llm.isEnabled()).isFalse();
        assertThat(llm.getBaseUrl()).isEqualTo("https://custom-llm.example.com");
        assertThat(llm.getApiKey()).isEqualTo("sk-llm-test-key");
        assertThat(llm.getModel()).isEqualTo("gpt-4");
        assertThat(llm.getTimeoutSeconds()).isEqualTo(60);
    }

    @Test
    void llm_defaultApiKey_isEmptyString() {
        AiRagProperties properties = new AiRagProperties();
        assertThat(properties.getLlm().getApiKey()).isNotNull().isEmpty();
    }

    @Test
    void nestedObjects_areDistinct() {
        AiRagProperties properties1 = new AiRagProperties();
        AiRagProperties properties2 = new AiRagProperties();

        properties1.getRag().setTopK(5);
        properties2.getRag().setTopK(10);

        assertThat(properties1.getRag().getTopK()).isEqualTo(5);
        assertThat(properties2.getRag().getTopK()).isEqualTo(10);
    }
}
