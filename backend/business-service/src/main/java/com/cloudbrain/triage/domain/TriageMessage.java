package com.cloudbrain.triage.domain;

import com.cloudbrain.patient.domain.Patient;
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
@Table(name = "triage_message")
public class TriageMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id", nullable = false)
    private TriageSession session;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @Column(nullable = false, length = 20)
    private String role;

    @Column(length = 64)
    private String questionKey;

    @Column(nullable = false, length = 2000)
    private String content;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    protected TriageMessage() {
    }

    public TriageMessage(TriageSession session, Patient patient, String role, String questionKey, String content) {
        this.session = session;
        this.patient = patient;
        this.role = role;
        this.questionKey = questionKey;
        this.content = content;
    }

    public Long getId() {
        return id;
    }

    public TriageSession getSession() {
        return session;
    }

    public Patient getPatient() {
        return patient;
    }

    public String getRole() {
        return role;
    }

    public String getQuestionKey() {
        return questionKey;
    }

    public String getContent() {
        return content;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
