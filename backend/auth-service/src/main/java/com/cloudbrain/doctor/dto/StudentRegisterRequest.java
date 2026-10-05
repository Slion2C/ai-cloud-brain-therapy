package com.cloudbrain.doctor.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** No role field: the server always creates role_id=student. Unknown JSON fields are ignored. */
public record StudentRegisterRequest(
        @NotBlank(message = "编号不能为空")
        @Pattern(regexp = "[A-Za-z0-9_-]{2,32}", message = "编号为 2 到 32 位字母、数字、下划线或连字符，请勿使用真实姓名")
        String username,

        @NotBlank(message = "密码不能为空")
        @Size(min = 6, max = 64, message = "密码长度应为 6 到 64 个字符")
        String password,

        @NotBlank(message = "邀请码不能为空")
        @Size(max = 32, message = "邀请码无效或已用完")
        String inviteCode
) {
}
