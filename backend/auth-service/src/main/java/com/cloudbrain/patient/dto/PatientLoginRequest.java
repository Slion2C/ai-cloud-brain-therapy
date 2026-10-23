package com.cloudbrain.patient.dto;

import jakarta.validation.constraints.NotBlank;

public record PatientLoginRequest(
        @NotBlank(message = "账号不能为空")
        String username,

        String password,

        String captchaCode,

        String captchaToken,

        Boolean rememberPassword,

        String deviceId,

        String loginMode,

        Boolean privacyConsent
) {
    public PatientLoginRequest(String username, String password, String captchaCode, String captchaToken,
                               Boolean rememberPassword, String deviceId, String loginMode) {
        this(username, password, captchaCode, captchaToken, rememberPassword, deviceId, loginMode, null);
    }

    public PatientLoginRequest(String username, String password, String captchaCode, String captchaToken,
                               Boolean rememberPassword, String deviceId) {
        this(username, password, captchaCode, captchaToken, rememberPassword, deviceId, null, null);
    }

    public boolean rememberPasswordEnabled() {
        return Boolean.TRUE.equals(rememberPassword);
    }
}
