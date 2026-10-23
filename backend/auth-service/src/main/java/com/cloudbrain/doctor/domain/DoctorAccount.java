package com.cloudbrain.doctor.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "doctor_account")
public class DoctorAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String username;

    @Column(nullable = false, length = 100)
    private String passwordHash;

    @Column(nullable = false, length = 64)
    private String name;

    @Column(nullable = false, length = 32)
    private String roleId;

    @Column(nullable = false, length = 64)
    private String roleName;

    @Column(length = 64)
    private String departmentName;

    @Column(length = 64)
    private String title;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "linked_doctor_id")
    private Doctor linkedDoctor;

    @Column(nullable = false)
    private Boolean enabled = true;

    /** Set only for self-registered training students; used to group exports by pilot session. */
    @Column(name = "training_invite_id")
    private Long trainingInviteId;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    protected DoctorAccount() {
    }

    public DoctorAccount(String username,
                         String passwordHash,
                         String name,
                         String roleId,
                         String roleName,
                         String departmentName,
                         String title,
                         Doctor linkedDoctor) {
        this.username = username;
        this.passwordHash = passwordHash;
        this.name = name;
        this.roleId = roleId;
        this.roleName = roleName;
        this.departmentName = departmentName;
        this.title = title;
        this.linkedDoctor = linkedDoctor;
    }

    public void updateProfile(String name,
                              String roleId,
                              String roleName,
                              String departmentName,
                              String title,
                              Doctor linkedDoctor) {
        this.name = name;
        this.roleId = roleId;
        this.roleName = roleName;
        this.departmentName = departmentName;
        this.title = title;
        this.linkedDoctor = linkedDoctor;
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

    public void setTrainingInviteId(Long trainingInviteId) {
        this.trainingInviteId = trainingInviteId;
    }

    public Long getTrainingInviteId() {
        return trainingInviteId;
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

    public String getDepartmentName() {
        return departmentName;
    }

    public String getTitle() {
        return title;
    }

    public Doctor getLinkedDoctor() {
        return linkedDoctor;
    }

    public Boolean getEnabled() {
        return enabled;
    }
}