package com.cloudbrain.patient.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A phone is reserved before creating a patient, so concurrent logins share one account. */
@Entity
@Table(name = "patient_phone_binding")
public class PatientPhoneBinding {
    @Id
    @Column(length = 11)
    private String phone;

    @Column(unique = true)
    private Long patientId;

    protected PatientPhoneBinding() { }

    public PatientPhoneBinding(String phone, Long patientId) {
        this.phone = phone;
        this.patientId = patientId;
    }

    public String getPhone() { return phone; }
    public Long getPatientId() { return patientId; }
    public void bind(Long patientId) { this.patientId = patientId; }
}
