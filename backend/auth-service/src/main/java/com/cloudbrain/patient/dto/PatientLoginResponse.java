package com.cloudbrain.patient.dto;

import com.cloudbrain.rbac.dto.RbacDtos;

public record PatientLoginResponse(
        String token,
        String tokenType,
        Long expiresIn,
        PatientProfile patient,
        RbacDtos.LoginUserInfo userInfo,
        boolean newlyRegistered,
        boolean profileCompletionRequired
) {
    public PatientLoginResponse(String token, String tokenType, Long expiresIn, PatientProfile patient,
                                RbacDtos.LoginUserInfo userInfo) {
        this(token, tokenType, expiresIn, patient, userInfo, false, patient != null && !patient.profileCompleted());
    }
}
