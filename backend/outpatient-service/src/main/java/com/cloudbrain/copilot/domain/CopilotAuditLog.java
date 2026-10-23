package com.cloudbrain.copilot.domain;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "copilot_audit_log")
public class CopilotAuditLog {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "session_id", nullable = false) private Long sessionId;
    @Column(name = "registration_id", nullable = false) private Long registrationId;
    @Column(name = "doctor_id", nullable = false) private Long doctorId;
    @Column(nullable = false, length = 50) private String action;
    @Column(name = "payload_json", columnDefinition = "TEXT") private String payloadJson;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();

    protected CopilotAuditLog() {}
    public CopilotAuditLog(Long sessionId, Long registrationId, Long doctorId, String action, String payloadJson) {
        this.sessionId = sessionId;
        this.registrationId = registrationId;
        this.doctorId = doctorId;
        this.action = action;
        this.payloadJson = payloadJson;
    }
}
