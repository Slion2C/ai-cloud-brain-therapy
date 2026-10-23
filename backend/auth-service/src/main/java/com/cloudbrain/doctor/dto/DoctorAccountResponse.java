package com.cloudbrain.doctor.dto;

import com.cloudbrain.doctor.domain.DoctorAccount;

public record DoctorAccountResponse(
        Long doctorAccountId,
        String username,
        String name,
        String roleId,
        String roleName,
        String departmentName,
        String title,
        Long linkedDoctorId
) {

    public static DoctorAccountResponse of(DoctorAccount account) {
        return new DoctorAccountResponse(
                account.getId(),
                account.getUsername(),
                account.getName(),
                account.getRoleId(),
                account.getRoleName(),
                account.getDepartmentName(),
                account.getTitle(),
                account.getLinkedDoctor() == null ? null : account.getLinkedDoctor().getId()
        );
    }
}
