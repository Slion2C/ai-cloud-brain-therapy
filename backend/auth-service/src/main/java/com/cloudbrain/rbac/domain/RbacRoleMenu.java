package com.cloudbrain.rbac.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "rbac_role_menu")
@IdClass(RbacRoleMenuId.class)
public class RbacRoleMenu {

    @Id
    private Long roleId;

    @Id
    private Long menuId;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    protected RbacRoleMenu() {
    }

    public RbacRoleMenu(Long roleId, Long menuId) {
        this.roleId = roleId;
        this.menuId = menuId;
    }

    public Long getRoleId() {
        return roleId;
    }

    public Long getMenuId() {
        return menuId;
    }
}
