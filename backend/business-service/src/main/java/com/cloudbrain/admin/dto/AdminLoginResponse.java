package com.cloudbrain.admin.dto;

public record AdminLoginResponse(
        String token,
        String tokenType,
        long expiresIn,
        AdminAccountProfile admin
) {
}
