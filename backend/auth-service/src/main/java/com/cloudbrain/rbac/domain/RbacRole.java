package com.cloudbrain.rbac.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "rbac_role")
public class RbacRole {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String roleCode;

    @Column(nullable = false, length = 100)
    private String roleName;

    @Column(nullable = false)
    private Boolean enabled = true;

    @Column(length = 500)
    private String remark;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    protected RbacRole() {
    }

    public RbacRole(String roleCode, String roleName, Boolean enabled, String remark) {
        this.roleCode = roleCode;
        this.roleName = roleName;
        this.enabled = enabled == null || enabled;
        this.remark = remark;
    }

    public void update(String roleCode, String roleName, Boolean enabled, String remark) {
        this.roleCode = roleCode;
        this.roleName = roleName;
        this.enabled = enabled == null || enabled;
        this.remark = remark;
        this.updatedAt = LocalDateTime.now();
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getRoleCode() {
        return roleCode;
    }

    public String getRoleName() {
        return roleName;
    }

    public Boolean getEnabled() {
        return enabled;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
