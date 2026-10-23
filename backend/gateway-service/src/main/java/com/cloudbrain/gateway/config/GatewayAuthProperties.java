package com.cloudbrain.gateway.config;

import com.cloudbrain.common.security.RotatingJwtProperties;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "cloudbrain.gateway-auth")
public class GatewayAuthProperties extends RotatingJwtProperties {

    private String internalServiceName = "gateway-service";

    private String internalSecret = "cloudbrain-demo-internal-secret-please-change";

    private String currentInternalKeyId = "current";

    private String currentInternalSecret;

    private String previousInternalKeyId;

    private String previousInternalSecret;

    private long internalTimestampToleranceSeconds = 300;

    private List<String> publicPaths = new ArrayList<>(List.of(
            "/api/auth/captcha/**",
            "/api/patient/login",
            "/api/patient/register",
            "/api/doctor/login",
            "/api/doctor/student-register",
            "/api/doctor/list",
            "/api/department/list",
            "/api/admin/login",
                        "/v3/api-docs/**",
            "/swagger-ui/**",
            "/swagger-ui.html",
            "/doc.html",
            "/webjars/**",
            "/favicon.ico",
            "/actuator/**",
            "/ws/**"
    ));

    public List<String> getPublicPaths() {
        return publicPaths;
    }

    public void setPublicPaths(List<String> publicPaths) {
        this.publicPaths = publicPaths;
    }

    public String getInternalServiceName() {
        return internalServiceName;
    }

    public void setInternalServiceName(String internalServiceName) {
        this.internalServiceName = internalServiceName;
    }

    public String getInternalSecret() {
        return internalSecret;
    }

    public void setInternalSecret(String internalSecret) {
        this.internalSecret = internalSecret;
    }

    public String getCurrentInternalKeyId() {
        return currentInternalKeyId;
    }

    public void setCurrentInternalKeyId(String currentInternalKeyId) {
        this.currentInternalKeyId = currentInternalKeyId;
    }

    public String getCurrentInternalSecret() {
        return currentInternalSecret == null || currentInternalSecret.isBlank()
                ? internalSecret
                : currentInternalSecret;
    }

    public void setCurrentInternalSecret(String currentInternalSecret) {
        this.currentInternalSecret = currentInternalSecret;
    }

    public String getPreviousInternalKeyId() {
        return previousInternalKeyId;
    }

    public void setPreviousInternalKeyId(String previousInternalKeyId) {
        this.previousInternalKeyId = previousInternalKeyId;
    }

    public String getPreviousInternalSecret() {
        return previousInternalSecret;
    }

    public void setPreviousInternalSecret(String previousInternalSecret) {
        this.previousInternalSecret = previousInternalSecret;
    }

    public long getInternalTimestampToleranceSeconds() {
        return internalTimestampToleranceSeconds;
    }

    public void setInternalTimestampToleranceSeconds(long internalTimestampToleranceSeconds) {
        this.internalTimestampToleranceSeconds = internalTimestampToleranceSeconds;
    }
}
