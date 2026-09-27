package com.cloudbrain.patient.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record PatientInfoUpdateRequest(
        @NotBlank(message = "姓名不能为空")
        String name,

        @Min(value = 0, message = "年龄不能小于 0")
        @Max(value = 120, message = "年龄不能大于 120")
        Integer age,

        String gender,

        @NotBlank(message = "手机号不能为空")
        @Pattern(regexp = "^1\\d{10}$", message = "手机号格式错误")
        String phone,

        String allergyHistory,
        String pastHistory,
        String currentMedication
) {
}
