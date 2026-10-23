package com.cloudbrain.admin.dto;

import com.cloudbrain.admin.domain.AdminAccount;

public record AdminAccountProfile(
        Long adminAccountId,
        String username,
        String name,
        String roleId,
        String roleName,
        String phone
) {

    public static AdminAccountProfile of(AdminAccount account) {
        return new AdminAccountProfile(
                account.getId(),
                account.getUsername(),
                account.getName(),
                account.getRoleId(),
                account.getRoleName(),
                account.getPhone()
        );
    }
}
