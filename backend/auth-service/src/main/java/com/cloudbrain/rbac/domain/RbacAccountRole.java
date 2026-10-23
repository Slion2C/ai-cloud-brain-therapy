package com.cloudbrain.rbac.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "rbac_account_role")
@IdClass(RbacAccountRoleId.class)
public class RbacAccountRole {

    @Id
    @Column(length = 32)
    private String accountType;

    @Id
    private Long accountId;

    @Id
    private Long roleId;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    protected RbacAccountRole() {
    }

    public RbacAccountRole(String accountType, Long accountId, Long roleId) {
        this.accountType = accountType;
        this.accountId = accountId;
        this.roleId = roleId;
    }

    public String getAccountType() {
        return accountType;
    }

    public Long getAccountId() {
        return accountId;
    }

    public Long getRoleId() {
        return roleId;
    }
}
