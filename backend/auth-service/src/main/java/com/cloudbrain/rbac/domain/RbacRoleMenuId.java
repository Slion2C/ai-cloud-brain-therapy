package com.cloudbrain.rbac.domain;

import java.io.Serializable;
import java.util.Objects;

public class RbacRoleMenuId implements Serializable {

    private Long roleId;
    private Long menuId;

    public RbacRoleMenuId() {
    }

    public RbacRoleMenuId(Long roleId, Long menuId) {
        this.roleId = roleId;
        this.menuId = menuId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof RbacRoleMenuId that)) {
            return false;
        }
        return Objects.equals(roleId, that.roleId) && Objects.equals(menuId, that.menuId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(roleId, menuId);
    }
}
