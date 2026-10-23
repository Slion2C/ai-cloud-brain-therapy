package com.cloudbrain.copilot.domain;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "copilot_session", uniqueConstraints = @UniqueConstraint(name = "uk_copilot_registration", columnNames = "registration_id"))
public class CopilotSession {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "session_id", nullable = false, unique = true, length = 100) private String sessionId;
    @Column(name = "registration_id", nullable = false) private Long registrationId;
    @Column(name = "patient_id", nullable = false) private Long patientId;
    @Column(name = "doctor_id", nullable = false) private Long doctorId;
    @Column(nullable = false) private Long version = 1L;
    @Column(nullable = false, length = 20) private String status = "ACTIVE";
    @Column(name = "updated_at", nullable = false) private LocalDateTime updatedAt = LocalDateTime.now();
    @Column(name = "completed_at") private LocalDateTime completedAt;
    protected CopilotSession() {}
    public CopilotSession(String sessionId, Long registrationId, Long patientId, Long doctorId) { this.sessionId=sessionId; this.registrationId=registrationId; this.patientId=patientId; this.doctorId=doctorId; }
    public Long getId(){return id;} public String getSessionId(){return sessionId;} public Long getRegistrationId(){return registrationId;} public Long getPatientId(){return patientId;} public Long getDoctorId(){return doctorId;} public Long getVersion(){return version;} public String getStatus(){return status;} public LocalDateTime getUpdatedAt(){return updatedAt;} public LocalDateTime getCompletedAt(){return completedAt;}
    public void touch(){version++; updatedAt=LocalDateTime.now();}
    public void complete(){status="COMPLETED"; completedAt=LocalDateTime.now(); updatedAt=LocalDateTime.now();}
}
