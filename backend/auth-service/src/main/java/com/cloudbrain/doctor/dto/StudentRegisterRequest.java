package com.cloudbrain.doctor.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** No role field: the server always creates role_id=student. Unknown JSON fields are ignored. */
public record StudentRegisterRequest(
        @NotBlank(message = "学号不能为空")
        @Pattern(regexp = "[A-Za-z0-9]{6,20}", message = "学号为 6 到 20 位字母或数字")
        String username,

        @NotBlank(message = "密码不能为空")
        @Size(min = 6, max = 64, message = "密码长度应为 6 到 64 个字符")
        String password,

        @NotBlank(message = "邀请码不能为空")
        @Size(max = 32, message = "邀请码无效或已用完")
        String inviteCode
) {
}
