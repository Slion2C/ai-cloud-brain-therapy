package com.cloudbrain.patient.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "patient_health_trend")
public class PatientHealthTrend {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @Column(nullable = false)
    private LocalDate recordDate;

    @Column(length = 20)
    private String bloodPressure;

    private Integer heartRate;

    private BigDecimal bloodGlucose;

    private BigDecimal weight;

    @Column(length = 200)
    private String summary;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    protected PatientHealthTrend() {
    }

    public PatientHealthTrend(Patient patient,
                              LocalDate recordDate,
                              String bloodPressure,
                              Integer heartRate,
                              BigDecimal bloodGlucose,
                              BigDecimal weight,
                              String summary) {
        this.patient = patient;
        this.recordDate = recordDate;
        this.bloodPressure = bloodPressure;
        this.heartRate = heartRate;
        this.bloodGlucose = bloodGlucose;
        this.weight = weight;
        this.summary = summary;
    }

    public Long getId() {
        return id;
    }

    public Patient getPatient() {
        return patient;
    }

    public LocalDate getRecordDate() {
        return recordDate;
    }

    public String getBloodPressure() {
        return bloodPressure;
    }

    public Integer getHeartRate() {
        return heartRate;
    }

    public BigDecimal getBloodGlucose() {
        return bloodGlucose;
    }

    public BigDecimal getWeight() {
        return weight;
    }

    public String getSummary() {
        return summary;
    }
}
