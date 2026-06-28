package com.cloudbrain.common.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.HashMap;
import java.util.Map;

@ConfigurationProperties(prefix = "cloudbrain.internal-services")
public class InternalServiceEndpointsProperties {

    private final Map<String, Endpoint> endpoints = new HashMap<>();

    public InternalServiceEndpointsProperties() {
        // 默认 localhost，非 Docker 开发环境可直接使用
        // Docker 环境下由 config-repo/application.yml 中 INTERNAL_URL_* 变量覆盖
        endpoints.put("auth-service", new Endpoint("http://localhost:8082"));
        endpoints.put("ai-service", new Endpoint("http://localhost:8083"));
        endpoints.put("notification-service", new Endpoint("http://localhost:8084"));
        endpoints.put("registration-service", new Endpoint("http://localhost:8085"));
        endpoints.put("outpatient-service", new Endpoint("http://localhost:8086"));
        endpoints.put("prescription-service", new Endpoint("http://localhost:8087"));
        endpoints.put("inspection-service", new Endpoint("http://localhost:8088"));
        endpoints.put("admin-service", new Endpoint("http://localhost:8089"));
    }

    public Map<String, Endpoint> getEndpoints() {
        return endpoints;
    }

    public String baseUrl(String serviceName) {
        Endpoint endpoint = endpoints.get(serviceName);
        if (endpoint == null || endpoint.getBaseUrl() == null || endpoint.getBaseUrl().isBlank()) {
            throw new InternalServiceException("Missing internal endpoint config for " + serviceName);
        }
        return endpoint.getBaseUrl();
    }

    public static class Endpoint {
        private String baseUrl;

        public Endpoint() {
        }

        public Endpoint(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }
    }
}
