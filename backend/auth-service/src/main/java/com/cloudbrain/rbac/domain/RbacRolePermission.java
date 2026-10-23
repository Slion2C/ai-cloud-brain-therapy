package com.cloudbrain.rbac.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "rbac_role_permission")
@IdClass(RbacRolePermissionId.class)
public class RbacRolePermission {

    @Id
    private Long roleId;

    @Id
    private Long permissionId;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    protected RbacRolePermission() {
    }

    public RbacRolePermission(Long roleId, Long permissionId) {
        this.roleId = roleId;
        this.permissionId = permissionId;
    }

    public Long getRoleId() {
        return roleId;
    }

    public Long getPermissionId() {
        return permissionId;
    }
}
