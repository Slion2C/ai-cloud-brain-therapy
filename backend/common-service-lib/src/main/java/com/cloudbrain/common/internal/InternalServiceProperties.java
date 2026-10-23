package com.cloudbrain.common.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "cloudbrain.internal")
public class InternalServiceProperties {

    private boolean enabled = true;

    private String serviceName = "unknown-service";

    private String signatureSecret = "cloudbrain-internal-demo-secret-please-change";

    private String currentKeyId = "current";

    private String currentSignatureSecret;

    private String previousKeyId;

    private String previousSignatureSecret;

    private long maxSkewSeconds = 300;

    private String[] allowedServices = new String[] {
            "gateway-service",
            "auth-service",
            "ai-service",
            "notification-service",
            "registration-service",
            "outpatient-service",
            "prescription-service",
            "inspection-service",
            "admin-service"
    };

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getServiceName() {
        return serviceName;
    }

    public void setServiceName(String serviceName) {
        this.serviceName = serviceName;
    }

    public String getSignatureSecret() {
        return signatureSecret;
    }

    public void setSignatureSecret(String signatureSecret) {
        this.signatureSecret = signatureSecret;
    }

    public String getCurrentKeyId() {
        return currentKeyId;
    }

    public void setCurrentKeyId(String currentKeyId) {
        this.currentKeyId = currentKeyId;
    }

    public String getCurrentSignatureSecret() {
        return currentSignatureSecret == null || currentSignatureSecret.isBlank()
                ? signatureSecret
                : currentSignatureSecret;
    }

    public void setCurrentSignatureSecret(String currentSignatureSecret) {
        this.currentSignatureSecret = currentSignatureSecret;
    }

    public String getPreviousKeyId() {
        return previousKeyId;
    }

    public void setPreviousKeyId(String previousKeyId) {
        this.previousKeyId = previousKeyId;
    }

    public String getPreviousSignatureSecret() {
        return previousSignatureSecret;
    }

    public void setPreviousSignatureSecret(String previousSignatureSecret) {
        this.previousSignatureSecret = previousSignatureSecret;
    }

    public long getMaxSkewSeconds() {
        return maxSkewSeconds;
    }

    public void setMaxSkewSeconds(long maxSkewSeconds) {
        this.maxSkewSeconds = maxSkewSeconds;
    }

    public String[] getAllowedServices() {
        return allowedServices;
    }

    public void setAllowedServices(String[] allowedServices) {
        this.allowedServices = allowedServices;
    }
}
