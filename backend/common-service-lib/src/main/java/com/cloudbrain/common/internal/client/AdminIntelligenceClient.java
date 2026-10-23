package com.cloudbrain.common.internal.client;

import com.cloudbrain.common.Result;
import com.cloudbrain.common.internal.InternalRestClientFactory;
import com.cloudbrain.common.internal.InternalServiceEndpointsProperties;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;

/** Separate contract so clinical AI clients remain compatible. */
@Component
public class AdminIntelligenceClient extends AbstractInternalClient {
    public AdminIntelligenceClient(InternalRestClientFactory factory, InternalServiceEndpointsProperties endpoints) {
        super(factory, endpoints.baseUrl("ai-service"), 90);
    }
    public Answer explain(Request request) {
        return post("/internal/ai/admin/explain", request, new ParameterizedTypeReference<Result<Answer>>() {});
    }
    public record Request(String scene, String evidence, String question, String instruction) {}
    public record Answer(String text, boolean modelUsed, String model, String status) {}
    public java.util.Map<String,Object> knowledge(String path) {
        return get("/internal/ai/admin/knowledge-updates"+path,new ParameterizedTypeReference<Result<java.util.Map<String,Object>>>() {});
    }
    public java.util.Map<String,Object> knowledge(String path,java.util.Map<String,Object> body) {
        return post("/internal/ai/admin/knowledge-updates"+path,body,new ParameterizedTypeReference<Result<java.util.Map<String,Object>>>() {});
    }
}
