package com.cloudbrain.ai.springai;

import com.cloudbrain.config.AiRagProperties;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class SpringAiEmbeddingClientAdapter implements CloudBrainEmbeddingClient {

    private final AiRagProperties properties;
    private final EmbeddingModel embeddingModel;

    public SpringAiEmbeddingClientAdapter(AiRagProperties properties,
                                          OpenAiCompatibleEmbeddingModel embeddingModel) {
        this.properties = properties;
        this.embeddingModel = embeddingModel;
    }

    @Override
    public boolean configured() {
        return properties.getEmbedding().getApiKey() != null && !properties.getEmbedding().getApiKey().isBlank();
    }

    @Override
    public List<Double> embed(String input) {
        if (!configured()) {
            throw new IllegalStateException("Embedding 模型未配置");
        }
        try {
            float[] vector = embeddingModel.embed(input);
            List<Double> result = new ArrayList<>(vector.length);
            for (float value : vector) {
                result.add((double) value);
            }
            return result;
        } catch (Exception exception) {
            throw new IllegalStateException("Spring AI EmbeddingModel 调用失败：" + exception.getMessage(), exception);
        }
    }
}
