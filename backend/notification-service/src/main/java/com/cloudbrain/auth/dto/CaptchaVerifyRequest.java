package com.cloudbrain.auth.dto;

import jakarta.validation.constraints.NotBlank;

public record CaptchaVerifyRequest(
        @NotBlank(message = "验证码凭证不能为空")
        String captchaToken,

        @NotBlank(message = "验证码不能为空")
        String captchaCode
) {
}
