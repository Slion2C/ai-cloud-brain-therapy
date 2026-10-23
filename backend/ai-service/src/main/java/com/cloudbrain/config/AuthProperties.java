package com.cloudbrain.config;

import com.cloudbrain.common.security.RotatingJwtProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "cloudbrain.auth")
public class AuthProperties extends RotatingJwtProperties {

    private long jwtExpireSeconds = 7200;
    private int rememberExpireDays = 30;
    private String aesSecret;
    private String mockCaptchaCode = "123456";

    public long getJwtExpireSeconds() {
        return jwtExpireSeconds;
    }

    public void setJwtExpireSeconds(long jwtExpireSeconds) {
        this.jwtExpireSeconds = jwtExpireSeconds;
    }

    public int getRememberExpireDays() {
        return rememberExpireDays;
    }

    public void setRememberExpireDays(int rememberExpireDays) {
        this.rememberExpireDays = rememberExpireDays;
    }

    public String getAesSecret() {
        return aesSecret;
    }

    public void setAesSecret(String aesSecret) {
        this.aesSecret = aesSecret;
    }

    public String getMockCaptchaCode() {
        return mockCaptchaCode;
    }

    public void setMockCaptchaCode(String mockCaptchaCode) {
        this.mockCaptchaCode = mockCaptchaCode;
    }
}
