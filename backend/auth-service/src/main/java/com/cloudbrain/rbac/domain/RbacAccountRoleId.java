package com.cloudbrain.rbac.domain;

import java.io.Serializable;
import java.util.Objects;

public class RbacAccountRoleId implements Serializable {

    private String accountType;
    private Long accountId;
    private Long roleId;

    public RbacAccountRoleId() {
    }

    public RbacAccountRoleId(String accountType, Long accountId, Long roleId) {
        this.accountType = accountType;
        this.accountId = accountId;
        this.roleId = roleId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof RbacAccountRoleId that)) {
            return false;
        }
        return Objects.equals(accountType, that.accountType)
                && Objects.equals(accountId, that.accountId)
                && Objects.equals(roleId, that.roleId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(accountType, accountId, roleId);
    }
}
