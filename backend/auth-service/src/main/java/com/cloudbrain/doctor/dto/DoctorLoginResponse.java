package com.cloudbrain.doctor.dto;

import com.cloudbrain.rbac.dto.RbacDtos;

public record DoctorLoginResponse(
        String token,
        String tokenType,
        long expiresIn,
        DoctorAccountResponse doctor,
        RbacDtos.LoginUserInfo userInfo
) {
}
