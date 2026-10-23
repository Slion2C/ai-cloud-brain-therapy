package com.cloudbrain.registration.domain;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.doctor.domain.Doctor;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "doctor_schedule")
public class DoctorSchedule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "doctor_id", nullable = false)
    private Doctor doctor;

    @Column(name = "schedule_date", nullable = false)
    private LocalDate scheduleDate;

    @Column(name = "time_slot", nullable = false, length = 64)
    private String timeSlot;

    @Column(name = "total_quota", nullable = false)
    private Integer totalQuota;

    @Column(name = "left_quota", nullable = false)
    private Integer leftQuota;

    @Column(nullable = false)
    private Boolean enabled = true;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    private LocalDateTime updatedAt;

    protected DoctorSchedule() {
    }

    public DoctorSchedule(Doctor doctor, LocalDate scheduleDate, String timeSlot, Integer totalQuota, Integer leftQuota) {
        this.doctor = doctor;
        update(scheduleDate, timeSlot, totalQuota, leftQuota);
        this.createdAt = LocalDateTime.now();
    }

    public void update(LocalDate scheduleDate, String timeSlot, Integer totalQuota, Integer leftQuota) {
        if (totalQuota == null || totalQuota <= 0) {
            throw new BusinessException(400, "totalQuota must be greater than 0");
        }
        int normalizedLeftQuota = leftQuota == null ? totalQuota : leftQuota;
        if (normalizedLeftQuota < 0 || normalizedLeftQuota > totalQuota) {
            throw new BusinessException(400, "leftQuota must be between 0 and totalQuota");
        }
        this.scheduleDate = scheduleDate;
        this.timeSlot = timeSlot;
        this.totalQuota = totalQuota;
        this.leftQuota = normalizedLeftQuota;
        this.updatedAt = LocalDateTime.now();
    }

    public void setDoctor(Doctor doctor) {
        this.doctor = doctor;
        this.updatedAt = LocalDateTime.now();
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Doctor getDoctor() {
        return doctor;
    }

    public LocalDate getScheduleDate() {
        return scheduleDate;
    }

    public String getTimeSlot() {
        return timeSlot;
    }

    public Integer getTotalQuota() {
        return totalQuota;
    }

    public Integer getLeftQuota() {
        return leftQuota;
    }

    public Boolean getEnabled() {
        return enabled;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
