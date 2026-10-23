package com.cloudbrain.common.internal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.HashMap;
import java.util.Map;

@ConfigurationProperties(prefix = "cloudbrain.internal-services")
public class InternalServiceEndpointsProperties {

    private static final Logger log = LoggerFactory.getLogger(InternalServiceEndpointsProperties.class);
    private static final String ENV_PREFIX = "CLOUDBRAIN_INTERNAL_SERVICES_ENDPOINTS_";
    private static final String ENV_SUFFIX = "_BASE_URL";

    /**
     * 服务名 → 基础 URL 映射。<br>
     * 默认值为 localhost 地址（本地开发），
     * Docker 部署时通过环境变量 {@code CLOUDBRAIN_INTERNAL_SERVICES_ENDPOINTS_<NAME>_BASE_URL} 覆盖。
     */
    private final Map<String, Endpoint> endpoints = new HashMap<>();

    public InternalServiceEndpointsProperties() {
        // 默认使用 localhost（本地开发），Docker 中通过环境变量覆盖
        put("auth-service", "8082");
        put("ai-service", "8083");
        put("notification-service", "8084");
        put("registration-service", "8085");
        put("outpatient-service", "8086");
        put("prescription-service", "8087");
        put("inspection-service", "8088");
        put("admin-service", "8089");
    }

    /**
     * 添加端点映射，优先从环境变量读取覆盖。
     * 环境变量命名规则：{@code CLOUDBRAIN_INTERNAL_SERVICES_ENDPOINTS_<NAME>_BASE_URL}
     * 例如 {@code CLOUDBRAIN_INTERNAL_SERVICES_ENDPOINTS_AUTH_SERVICE_BASE_URL=http://auth-service:8082}
     *
     * @param serviceName 服务标识（连字符格式，如 "auth-service"）
     * @param defaultPort 默认端口号
     */
    private void put(String serviceName, String defaultPort) {
        String envName = ENV_PREFIX + serviceName.replace("-", "_").toUpperCase() + ENV_SUFFIX;
        String url = System.getenv(envName);
        if (url != null && !url.isBlank()) {
            endpoints.put(serviceName, new Endpoint(url));
            log.info("内网端点 [{}] 通过环境变量 {} 覆盖为: {}", serviceName, envName, url);
        } else {
            endpoints.put(serviceName, new Endpoint("http://localhost:" + defaultPort));
        }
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
