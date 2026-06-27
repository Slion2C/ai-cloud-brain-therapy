package com.cloudbrain.auth.dto;

import com.cloudbrain.admin.domain.AdminAccount;

public record InternalAdminAccountSummary(
        Long adminAccountId,
        String username,
        String name,
        String roleId,
        String roleName,
        Boolean enabled
) {
    public static InternalAdminAccountSummary from(AdminAccount account) {
        return new InternalAdminAccountSummary(
                account.getId(),
                account.getUsername(),
                account.getName(),
                account.getRoleId(),
                account.getRoleName(),
                account.getEnabled()
        );
    }
}
