package com.cloudbrain.patient.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PatientAccountCredentialsRequest(
        @Size(max = 64, message = "账号不能超过64位")
        String username,
        @NotBlank(message = "请输入新密码")
        @Size(min = 8, max = 64, message = "密码长度必须为8到64位")
        String password,
        @NotBlank(message = "请先获取验证码")
        String captchaToken,
        @NotBlank(message = "请输入6位验证码")
        @Pattern(regexp = "[0-9]{6}", message = "请输入6位验证码")
        String captchaCode,
        @Pattern(regexp = "1[0-9]{10}", message = "请输入11位手机号")
        String phone
) {
    public PatientAccountCredentialsRequest(String username, String password, String captchaToken,
                                            String captchaCode) {
        this(username, password, captchaToken, captchaCode, null);
    }
}
