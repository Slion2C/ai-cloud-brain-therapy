package com.cloudbrain.patient.dto;

import jakarta.validation.constraints.NotBlank;

public record PatientLoginRequest(
        @NotBlank(message = "账号不能为空")
        String username,

        @NotBlank(message = "密码不能为空")
        String password,

        @NotBlank(message = "验证码不能为空")
        String captchaCode,

        @NotBlank(message = "验证码凭证不能为空")
        String captchaToken,

        Boolean rememberPassword,

        @NotBlank(message = "设备 ID 不能为空")
        String deviceId
) {
    public boolean rememberPasswordEnabled() {
        return Boolean.TRUE.equals(rememberPassword);
    }
}
