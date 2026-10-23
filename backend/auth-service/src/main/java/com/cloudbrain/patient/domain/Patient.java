package com.cloudbrain.patient.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "patient")
public class Patient {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String username;

    @Column(nullable = false, length = 100)
    private String passwordHash;

    @Column(nullable = false, length = 32)
    private String name;

    @Column(nullable = false, length = 20)
    private String phone;

    private Integer age;

    @Column(length = 10)
    private String gender;

    @Column(length = 500)
    private String allergyHistory;

    @Column(length = 500)
    private String pastHistory;

    @Column(length = 500)
    private String currentMedication;

    @Column(nullable = false)
    private Boolean enabled = true;

    @Column(nullable = false)
    private boolean profileCompleted = true;

    @Column(nullable = false)
    private boolean passwordLoginEnabled = true;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    private LocalDateTime updatedAt;

    /** Versioned audit of the registration consent; never returned in patient profile DTOs. */
    @Column(length = 64)
    private String privacyPolicyVersion;
    private LocalDateTime privacyConsentAt;
    @Column(length = 64)
    private String sensitiveDataPolicyVersion;
    private LocalDateTime sensitiveDataConsentAt;

    protected Patient() {
    }

    public Patient(String username, String passwordHash, String name, String phone) {
        this.username = username;
        this.passwordHash = passwordHash;
        this.name = name;
        this.phone = phone;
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

    public String getPhone() {
        return phone;
    }

    public Integer getAge() {
        return age;
    }

    public String getGender() {
        return gender;
    }

    public String getAllergyHistory() {
        return allergyHistory;
    }

    public String getPastHistory() {
        return pastHistory;
    }

    public String getCurrentMedication() {
        return currentMedication;
    }

    public Boolean getEnabled() {
        return enabled;
    }

    public boolean isProfileCompleted() { return profileCompleted; }

    public void requireProfileCompletion() { this.profileCompleted = false; }

    public void completeProfile() { this.profileCompleted = true; }

    public boolean isPasswordLoginEnabled() { return passwordLoginEnabled; }

    public void disablePasswordLogin() { this.passwordLoginEnabled = false; }

    public void configureUsername(String username) {
        this.username = username;
        this.updatedAt = LocalDateTime.now();
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void updateProfile(String name,
                              Integer age,
                              String gender,
                              String phone,
                              String allergyHistory,
                              String pastHistory,
                              String currentMedication) {
        this.name = name;
        this.age = age;
        this.gender = gender;
        this.phone = phone;
        this.allergyHistory = allergyHistory;
        this.pastHistory = pastHistory;
        this.currentMedication = currentMedication;
        this.updatedAt = LocalDateTime.now();
    }

    public void updatePassword(String passwordHash) {
        this.passwordHash = passwordHash;
        this.passwordLoginEnabled = true;
        this.updatedAt = LocalDateTime.now();
    }

    public void updatePhone(String phone) {
        this.phone = phone;
        this.updatedAt = LocalDateTime.now();
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled;
        this.updatedAt = LocalDateTime.now();
    }

    public void recordPrivacyConsent(String policyVersion) {
        recordPrivacyConsent(policyVersion, "sensitive-v1");
    }

    public void recordPrivacyConsent(String policyVersion, String sensitivePolicyVersion) {
        recordAccountPrivacyConsent(policyVersion);
        this.sensitiveDataPolicyVersion = sensitivePolicyVersion;
        this.sensitiveDataConsentAt = LocalDateTime.now();
    }

    public void recordAccountPrivacyConsent(String policyVersion) {
        this.privacyPolicyVersion = policyVersion;
        this.privacyConsentAt = LocalDateTime.now();
    }

    public String getPrivacyPolicyVersion() { return privacyPolicyVersion; }
    public LocalDateTime getPrivacyConsentAt() { return privacyConsentAt; }
    public String getSensitiveDataPolicyVersion() { return sensitiveDataPolicyVersion; }
    public LocalDateTime getSensitiveDataConsentAt() { return sensitiveDataConsentAt; }
}
