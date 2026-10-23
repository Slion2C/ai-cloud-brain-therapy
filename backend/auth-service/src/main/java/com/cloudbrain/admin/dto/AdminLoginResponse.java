package com.cloudbrain.admin.dto;

import com.cloudbrain.rbac.dto.RbacDtos;

public record AdminLoginResponse(
        String token,
        String tokenType,
        long expiresIn,
        AdminAccountProfile admin,
        RbacDtos.LoginUserInfo userInfo
) {
}
