package com.cloudbrain.training;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "training_case_consent_request", indexes = {
        @Index(name = "idx_training_consent_patient", columnList = "patient_id,status,requested_at"),
        @Index(name = "idx_training_consent_case", columnList = "case_id,case_revision,status")
})
public class TrainingCaseConsentRequest {
    public static final String PENDING = "PENDING";
    public static final String CONSENTED = "CONSENTED";
    public static final String DECLINED = "DECLINED";
    public static final String EXPIRED = "EXPIRED";
    public static final String WITHDRAWN = "WITHDRAWN";
    public static final String SUPERSEDED = "SUPERSEDED";
    public static final String TERMS_VERSION = "training-consent-v1";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Version private long rowVersion;
    @Column(nullable = false)
    private Long caseId;
    @Column(nullable = false)
    private int caseRevision;
    @Column(nullable = false, length = 64)
    private String contentHash;
    @Column(nullable = false)
    private Long patientId;
    private Long sourceRegistrationId;
    private Long sourceOrderId;
    private Long sourceTaskId;
    @Column(nullable = false, length = 256)
    private String scopesJson;
    @Column(nullable = false, length = 256)
    private String grantedScopesJson = "[]";
    @Column(nullable = false, length = 32)
    private String termsVersion;
    @Column(nullable = false, length = 64)
    private String termsHash;
    @Column(nullable = false, length = 16)
    private String status = PENDING;
    @Column(nullable = false)
    private Long requestedBy;
    @Column(nullable = false)
    private LocalDateTime requestedAt = LocalDateTime.now();
    @Column(nullable = false)
    private LocalDateTime expiresAt;
    private LocalDateTime decidedAt;
    private LocalDateTime withdrawnAt;
    @Column(length = 500)
    private String decisionReason;

    protected TrainingCaseConsentRequest() {
    }

    public TrainingCaseConsentRequest(Long caseId, int caseRevision, String contentHash, Long patientId,
                                      Long sourceRegistrationId, Long sourceOrderId, Long sourceTaskId,
                                      String scopesJson, String termsVersion, Long requestedBy,
                                      LocalDateTime requestedAt, LocalDateTime expiresAt) {
        this.caseId = caseId;
        this.caseRevision = caseRevision;
        this.contentHash = contentHash;
        this.patientId = patientId;
        this.sourceRegistrationId = sourceRegistrationId;
        this.sourceOrderId = sourceOrderId;
        this.sourceTaskId = sourceTaskId;
        this.scopesJson = scopesJson;
        this.termsVersion = termsVersion;
        this.termsHash = TrainingCaseConsentService.TERMS_HASH;
        this.requestedBy = requestedBy;
        this.requestedAt = requestedAt == null ? LocalDateTime.now() : requestedAt;
        this.expiresAt = expiresAt;
    }

    public void consent() {
        if (!PENDING.equals(status)) return;
        this.status = CONSENTED;
        this.decidedAt = LocalDateTime.now();
        this.decisionReason = null;
    }

    public void replaceScopes(String scopesJson) {
        this.grantedScopesJson = scopesJson;
    }

    public void decline(String reason) {
        if (!PENDING.equals(status)) return;
        this.status = DECLINED;
        this.decidedAt = LocalDateTime.now();
        this.decisionReason = trim(reason);
    }

    public void expire() {
        if (PENDING.equals(status) || CONSENTED.equals(status)) {
            this.status = EXPIRED;
            this.decidedAt = LocalDateTime.now();
            this.decisionReason = "授权申请或授权已超过有效期";
        }
    }

    public void withdraw() {
        if (CONSENTED.equals(status)) {
            this.status = WITHDRAWN;
            this.withdrawnAt = LocalDateTime.now();
            this.decidedAt = this.withdrawnAt;
        }
    }

    public void supersede() {
        if (PENDING.equals(status) || CONSENTED.equals(status)) {
            this.status = SUPERSEDED;
            this.decidedAt = LocalDateTime.now();
        }
    }

    private static String trim(String value) {
        if (value == null || value.isBlank()) return null;
        return value.length() <= 500 ? value.strip() : value.strip().substring(0, 500);
    }

    public Long getId() { return id; }
    public Long getCaseId() { return caseId; }
    public int getCaseRevision() { return caseRevision; }
    public String getContentHash() { return contentHash; }
    public Long getPatientId() { return patientId; }
    public Long getSourceRegistrationId() { return sourceRegistrationId; }
    public Long getSourceOrderId() { return sourceOrderId; }
    public Long getSourceTaskId() { return sourceTaskId; }
    public String getScopesJson() { return scopesJson; }
    public String getGrantedScopesJson() { return grantedScopesJson; }
    public String getTermsHash() { return termsHash; }
    public void clearSourceReferences() { sourceRegistrationId=null; sourceOrderId=null; sourceTaskId=null; }
    public String getTermsVersion() { return termsVersion; }
    public String getStatus() { return status; }
    public Long getRequestedBy() { return requestedBy; }
    public LocalDateTime getRequestedAt() { return requestedAt; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public LocalDateTime getDecidedAt() { return decidedAt; }
    public LocalDateTime getWithdrawnAt() { return withdrawnAt; }
    public String getDecisionReason() { return decisionReason; }
}
