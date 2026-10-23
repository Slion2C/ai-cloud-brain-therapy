package com.cloudbrain.ai.rag.service;

import com.cloudbrain.ai.springai.CloudBrainEmbeddingClient;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class SiliconFlowEmbeddingClient {

    private final CloudBrainEmbeddingClient embeddingClient;

    public SiliconFlowEmbeddingClient(CloudBrainEmbeddingClient embeddingClient) {
        this.embeddingClient = embeddingClient;
    }

    public boolean configured() {
        return embeddingClient.configured();
    }

    public List<Double> embed(String input) {
        return embeddingClient.embed(input);
    }
}
