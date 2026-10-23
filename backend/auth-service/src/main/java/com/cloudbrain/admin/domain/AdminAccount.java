package com.cloudbrain.admin.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "admin_account")
public class AdminAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String username;

    @Column(nullable = false, length = 100)
    private String passwordHash;

    @Column(nullable = false, length = 64)
    private String name;

    @Column(length = 32)
    private String roleId;

    @Column(nullable = false, length = 64)
    private String roleName;

    @Column(length = 32)
    private String phone;

    @Column(nullable = false)
    private Boolean enabled = true;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    protected AdminAccount() {
    }

    public AdminAccount(String username,
                        String passwordHash,
                        String name,
                        String roleId,
                        String roleName,
                        String phone) {
        this.username = username;
        this.passwordHash = passwordHash;
        this.name = name;
        this.roleId = roleId;
        this.roleName = roleName;
        this.phone = phone;
    }

    public void updateProfile(String name, String roleId, String roleName, String phone) {
        this.name = name;
        this.roleId = roleId;
        this.roleName = roleName;
        this.phone = phone;
        this.updatedAt = LocalDateTime.now();
    }

    public void updatePassword(String passwordHash) {
        this.passwordHash = passwordHash;
        this.updatedAt = LocalDateTime.now();
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled;
        this.updatedAt = LocalDateTime.now();
    }

    public AdminAccount(String username,
                        String passwordHash,
                        String name,
                        String roleName,
                        String phone) {
        this(username, passwordHash, name, null, roleName, phone);
    }

    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getName() {
        return name;
    }

    public String getRoleId() {
        return roleId;
    }

    public String getRoleName() {
        return roleName;
    }

    public String getPhone() {
        return phone;
    }

    public Boolean getEnabled() {
        return enabled;
    }
}
