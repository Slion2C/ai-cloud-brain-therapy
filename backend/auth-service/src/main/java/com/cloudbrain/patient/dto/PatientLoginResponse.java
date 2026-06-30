package com.cloudbrain.patient.dto;

import com.cloudbrain.rbac.dto.RbacDtos;

public record PatientLoginResponse(
        String token,
        String tokenType,
        Long expiresIn,
        PatientProfile patient,
        RbacDtos.LoginUserInfo userInfo
) {
}
