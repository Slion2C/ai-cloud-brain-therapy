package com.cloudbrain.patient.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.AssertTrue;

public record PatientRegisterRequest(
        @NotBlank(message = "账号不能为空")
        @Size(max = 64, message = "账号长度不能超过 64 个字符")
        String username,

        @NotBlank(message = "密码不能为空")
        @Size(min = 6, max = 64, message = "密码长度应为 6 到 64 个字符")
        String password,

        @NotBlank(message = "姓名不能为空")
        @Size(max = 32, message = "姓名长度不能超过 32 个字符")
        String name,

        @NotBlank(message = "手机号不能为空")
        @Size(max = 20, message = "手机号长度不能超过 20 个字符")
        String phone,

        @Min(value = 0, message = "年龄不能小于 0")
        @Max(value = 120, message = "年龄不能大于 120")
        Integer age,

        String gender,
        String allergyHistory,
        String pastHistory,
        String currentMedication,

        @AssertTrue(message = "请先同意隐私与敏感个人信息处理说明")
        Boolean privacyConsent,

        @AssertTrue(message = "请单独同意敏感个人信息处理")
        Boolean sensitiveDataConsent,

        String captchaToken,
        String captchaCode
) {
    public PatientRegisterRequest(String username, String password, String name, String phone, Integer age,
                                  String gender, String allergyHistory, String pastHistory, String currentMedication,
                                  Boolean privacyConsent, Boolean sensitiveDataConsent) {
        this(username, password, name, phone, age, gender, allergyHistory, pastHistory, currentMedication,
                privacyConsent, sensitiveDataConsent, null, null);
    }

    /** Source compatibility for internal callers created before the explicit consent field was added. */
    public PatientRegisterRequest(String username, String password, String name, String phone, Integer age,
                                  String gender, String allergyHistory, String pastHistory, String currentMedication) {
        this(username, password, name, phone, age, gender, allergyHistory, pastHistory, currentMedication, true, true, null, null);
    }
}
