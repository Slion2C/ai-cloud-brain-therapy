package com.cloudbrain.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "cloudbrain.internal-auth")
public class InternalGatewayAuthProperties {

    private boolean enabled = true;

    private String trustedServiceName = "gateway-service";

    private String sharedSecret = "cloudbrain-demo-internal-secret-please-change";

    private long timestampToleranceSeconds = 300;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getTrustedServiceName() {
        return trustedServiceName;
    }

    public void setTrustedServiceName(String trustedServiceName) {
        this.trustedServiceName = trustedServiceName;
    }

    public String getSharedSecret() {
        return sharedSecret;
    }

    public void setSharedSecret(String sharedSecret) {
        this.sharedSecret = sharedSecret;
    }

    public long getTimestampToleranceSeconds() {
        return timestampToleranceSeconds;
    }

    public void setTimestampToleranceSeconds(long timestampToleranceSeconds) {
        this.timestampToleranceSeconds = timestampToleranceSeconds;
    }
}
