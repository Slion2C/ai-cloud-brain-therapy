package com.cloudbrain.auth.dto;

import com.cloudbrain.doctor.domain.DoctorAccount;

public record InternalDoctorAccountSummary(
        Long doctorAccountId,
        String username,
        String name,
        String roleId,
        String roleName,
        String departmentName,
        String title,
        Long linkedDoctorId,
        Boolean enabled
) {
    public static InternalDoctorAccountSummary from(DoctorAccount account) {
        return new InternalDoctorAccountSummary(
                account.getId(),
                account.getUsername(),
                account.getName(),
                account.getRoleId(),
                account.getRoleName(),
                account.getDepartmentName(),
                account.getTitle(),
                account.getLinkedDoctor() == null ? null : account.getLinkedDoctor().getId(),
                account.getEnabled()
        );
    }
}
