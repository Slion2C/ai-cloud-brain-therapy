package com.cloudbrain.rbac.domain;

import java.io.Serializable;
import java.util.Objects;

public class RbacRolePermissionId implements Serializable {

    private Long roleId;
    private Long permissionId;

    public RbacRolePermissionId() {
    }

    public RbacRolePermissionId(Long roleId, Long permissionId) {
        this.roleId = roleId;
        this.permissionId = permissionId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof RbacRolePermissionId that)) {
            return false;
        }
        return Objects.equals(roleId, that.roleId) && Objects.equals(permissionId, that.permissionId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(roleId, permissionId);
    }
}
