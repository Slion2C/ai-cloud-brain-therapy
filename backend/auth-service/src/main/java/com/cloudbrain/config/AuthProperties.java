package com.cloudbrain.config;

import com.cloudbrain.common.security.RotatingJwtProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "cloudbrain.auth")
public class AuthProperties extends RotatingJwtProperties {

    private long jwtExpireSeconds = 7200;
    private int rememberExpireDays = 30;
    private String aesSecret;
    private String apiEncryptionSecret;
    private String mockCaptchaCode = "123456";
    /**
     * Captcha provider. Keep the default as mock so local development and the
     * existing automated tests do not send real messages accidentally.
     */
    private String captchaProvider = "mock";
    private boolean aliyunSmsEnabled = false;
    private String aliyunSmsAccessKeyId;
    private String aliyunSmsAccessKeySecret;
    private String aliyunDypnsEndpoint = "https://dypnsapi.aliyuncs.com";
    private String aliyunDypnsSchemeName;
    private String aliyunDypnsSignName;
    private String aliyunDypnsTemplateCode;
    private String aliyunDypnsTemplateParam = "{\"code\":\"##code##\",\"min\":\"5\"}";
    private String aliyunDypnsCountryCode = "86";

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

    public String getApiEncryptionSecret() {
        return hasText(apiEncryptionSecret) ? apiEncryptionSecret : aesSecret;
    }

    public void setApiEncryptionSecret(String apiEncryptionSecret) {
        this.apiEncryptionSecret = apiEncryptionSecret;
    }

    public String getMockCaptchaCode() {
        return mockCaptchaCode;
    }

    public void setMockCaptchaCode(String mockCaptchaCode) {
        this.mockCaptchaCode = mockCaptchaCode;
    }

    public String getCaptchaProvider() {
        return captchaProvider;
    }

    public void setCaptchaProvider(String captchaProvider) {
        this.captchaProvider = captchaProvider;
    }

    public boolean isAliyunSmsEnabled() {
        return aliyunSmsEnabled;
    }

    public void setAliyunSmsEnabled(boolean aliyunSmsEnabled) {
        this.aliyunSmsEnabled = aliyunSmsEnabled;
    }

    public String getAliyunSmsAccessKeyId() {
        return aliyunSmsAccessKeyId;
    }

    public void setAliyunSmsAccessKeyId(String aliyunSmsAccessKeyId) {
        this.aliyunSmsAccessKeyId = aliyunSmsAccessKeyId;
    }

    public String getAliyunSmsAccessKeySecret() {
        return aliyunSmsAccessKeySecret;
    }

    public void setAliyunSmsAccessKeySecret(String aliyunSmsAccessKeySecret) {
        this.aliyunSmsAccessKeySecret = aliyunSmsAccessKeySecret;
    }

    public String getAliyunDypnsEndpoint() {
        return aliyunDypnsEndpoint;
    }

    public void setAliyunDypnsEndpoint(String aliyunDypnsEndpoint) {
        this.aliyunDypnsEndpoint = aliyunDypnsEndpoint;
    }

    public String getAliyunDypnsSchemeName() {
        return aliyunDypnsSchemeName;
    }

    public void setAliyunDypnsSchemeName(String aliyunDypnsSchemeName) {
        this.aliyunDypnsSchemeName = aliyunDypnsSchemeName;
    }

    public String getAliyunDypnsSignName() {
        return aliyunDypnsSignName;
    }

    public void setAliyunDypnsSignName(String aliyunDypnsSignName) {
        this.aliyunDypnsSignName = aliyunDypnsSignName;
    }

    public String getAliyunDypnsTemplateCode() {
        return aliyunDypnsTemplateCode;
    }

    public void setAliyunDypnsTemplateCode(String aliyunDypnsTemplateCode) {
        this.aliyunDypnsTemplateCode = aliyunDypnsTemplateCode;
    }

    public String getAliyunDypnsTemplateParam() {
        return aliyunDypnsTemplateParam;
    }

    public void setAliyunDypnsTemplateParam(String aliyunDypnsTemplateParam) {
        this.aliyunDypnsTemplateParam = aliyunDypnsTemplateParam;
    }

    public String getAliyunDypnsCountryCode() {
        return aliyunDypnsCountryCode;
    }

    public void setAliyunDypnsCountryCode(String aliyunDypnsCountryCode) {
        this.aliyunDypnsCountryCode = aliyunDypnsCountryCode;
    }

    public boolean isAliyunCaptchaConfigured() {
        return isAliyunCaptchaRequested()
                && hasText(aliyunSmsAccessKeyId)
                && hasText(aliyunSmsAccessKeySecret)
                && hasText(aliyunDypnsSignName)
                && hasText(aliyunDypnsTemplateCode);
    }

    public boolean isAliyunCaptchaRequested() {
        return aliyunSmsEnabled || "aliyun".equalsIgnoreCase(captchaProvider);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
