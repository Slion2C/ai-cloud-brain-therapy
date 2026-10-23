package com.cloudbrain.ai.springai;

import com.cloudbrain.config.AiRagProperties;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class OpenAiCompatibleEmbeddingModel implements EmbeddingModel {

    private final AiRagProperties properties;
    private final RestClient restClient;

    public OpenAiCompatibleEmbeddingModel(AiRagProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.restClient = restClientBuilder.build();
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        List<String> inputs = request.getInstructions();
        List<Embedding> embeddings = new ArrayList<>(inputs.size());
        for (int i = 0; i < inputs.size(); i++) {
            embeddings.add(new Embedding(embed(inputs.get(i)), i));
        }
        return new EmbeddingResponse(embeddings);
    }

    @Override
    public float[] embed(Document document) {
        return embed(document == null ? "" : document.getText());
    }

    @Override
    @SuppressWarnings("unchecked")
    public float[] embed(String input) {
        AiRagProperties.Embedding embeddingProperties = properties.getEmbedding();
        Map<String, Object> response = restClient.post()
                .uri(embeddingProperties.getBaseUrl() + "/embeddings")
                .header("Authorization", "Bearer " + embeddingProperties.getApiKey())
                .body(Map.of(
                        "model", embeddingProperties.getModel(),
                        "input", input
                ))
                .retrieve()
                .body(Map.class);
        if (response == null || !(response.get("data") instanceof List<?> data) || data.isEmpty()) {
            throw new IllegalStateException("Embedding 响应为空");
        }
        Object first = data.get(0);
        if (!(first instanceof Map<?, ?> item) || !(item.get("embedding") instanceof List<?> embedding)) {
            throw new IllegalStateException("Embedding 响应格式错误");
        }
        float[] result = new float[embedding.size()];
        for (int i = 0; i < embedding.size(); i++) {
            result[i] = ((Number) embedding.get(i)).floatValue();
        }
        return result;
    }
}
