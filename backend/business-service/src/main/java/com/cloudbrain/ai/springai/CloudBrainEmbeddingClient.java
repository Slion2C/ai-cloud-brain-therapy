package com.cloudbrain.ai.springai;

import java.util.List;

public interface CloudBrainEmbeddingClient {

    boolean configured();

    List<Double> embed(String input);
}
