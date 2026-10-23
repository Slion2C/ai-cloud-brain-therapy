package com.cloudbrain.common.security;

import org.springframework.util.StringUtils;

public class RotatingJwtProperties {

    private String jwtSecret;
    private String currentKeyId = "current";
    private String currentSecret;
    private String previousKeyId;
    private String previousSecret;

    public String getJwtSecret() {
        return jwtSecret;
    }

    public void setJwtSecret(String jwtSecret) {
        this.jwtSecret = jwtSecret;
    }

    public String getCurrentKeyId() {
        return currentKeyId;
    }

    public void setCurrentKeyId(String currentKeyId) {
        this.currentKeyId = currentKeyId;
    }

    public String getCurrentSecret() {
        return StringUtils.hasText(currentSecret) ? currentSecret : jwtSecret;
    }

    public void setCurrentSecret(String currentSecret) {
        this.currentSecret = currentSecret;
    }

    public String getPreviousKeyId() {
        return previousKeyId;
    }

    public void setPreviousKeyId(String previousKeyId) {
        this.previousKeyId = previousKeyId;
    }

    public String getPreviousSecret() {
        return previousSecret;
    }

    public void setPreviousSecret(String previousSecret) {
        this.previousSecret = previousSecret;
    }
}
