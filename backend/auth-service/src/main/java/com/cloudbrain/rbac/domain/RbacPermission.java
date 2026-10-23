package com.cloudbrain.rbac.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "rbac_permission")
public class RbacPermission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 120)
    private String permissionCode;

    @Column(nullable = false, length = 120)
    private String permissionName;

    @Column(nullable = false, length = 255)
    private String apiPattern;

    @Column(nullable = false, length = 16)
    private String method;

    @Column(nullable = false)
    private Boolean enabled = true;

    @Column(length = 500)
    private String remark;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    protected RbacPermission() {
    }

    public RbacPermission(String permissionCode, String permissionName, String apiPattern, String method,
                          Boolean enabled, String remark) {
        update(permissionCode, permissionName, apiPattern, method, enabled, remark);
    }

    public void update(String permissionCode, String permissionName, String apiPattern, String method,
                       Boolean enabled, String remark) {
        this.permissionCode = permissionCode;
        this.permissionName = permissionName;
        this.apiPattern = apiPattern;
        this.method = method;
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

    public String getPermissionCode() {
        return permissionCode;
    }

    public String getPermissionName() {
        return permissionName;
    }

    public String getApiPattern() {
        return apiPattern;
    }

    public String getMethod() {
        return method;
    }

    public Boolean getEnabled() {
        return enabled;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
