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

import java.time.LocalDateTime;
import java.time.LocalTime;

@Entity
@Table(name = "doctor_schedule_slot")
public class DoctorScheduleSlot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "schedule_id", nullable = false)
    private DoctorSchedule schedule;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "doctor_id", nullable = false)
    private Doctor doctor;

    @Column(name = "slot_start_time", nullable = false)
    private LocalTime slotStartTime;

    @Column(name = "slot_end_time", nullable = false)
    private LocalTime slotEndTime;

    @Column(name = "max_visit_count", nullable = false)
    private Integer maxVisitCount;

    @Column(name = "left_visit_count", nullable = false)
    private Integer leftVisitCount;

    @Column(nullable = false)
    private Boolean enabled = true;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    private LocalDateTime updatedAt;

    protected DoctorScheduleSlot() {
    }

    public DoctorScheduleSlot(DoctorSchedule schedule,
                              Doctor doctor,
                              LocalTime slotStartTime,
                              LocalTime slotEndTime,
                              Integer maxVisitCount,
                              Integer leftVisitCount) {
        this.schedule = schedule;
        this.doctor = doctor;
        update(slotStartTime, slotEndTime, maxVisitCount, leftVisitCount);
        this.createdAt = LocalDateTime.now();
    }

    public void update(LocalTime slotStartTime, LocalTime slotEndTime, Integer maxVisitCount, Integer leftVisitCount) {
        if (slotStartTime == null || slotEndTime == null || !slotEndTime.isAfter(slotStartTime)) {
            throw new BusinessException(400, "slotEndTime must be after slotStartTime");
        }
        if (maxVisitCount == null || maxVisitCount < 0) {
            throw new BusinessException(400, "slot maxVisitCount must be greater than or equal to 0");
        }
        int normalizedLeft = leftVisitCount == null ? maxVisitCount : leftVisitCount;
        if (normalizedLeft < 0 || normalizedLeft > maxVisitCount) {
            throw new BusinessException(400, "slot leftVisitCount must be between 0 and maxVisitCount");
        }
        this.slotStartTime = slotStartTime;
        this.slotEndTime = slotEndTime;
        this.maxVisitCount = maxVisitCount;
        this.leftVisitCount = normalizedLeft;
        this.updatedAt = LocalDateTime.now();
    }

    public void setSchedule(DoctorSchedule schedule) {
        this.schedule = schedule;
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

    public void occupyQuota() {
        if (!Boolean.TRUE.equals(enabled)) {
            throw new BusinessException(400, "该时间段已停用，不能挂号");
        }
        if (leftVisitCount == null || leftVisitCount <= 0) {
            throw new BusinessException(400, "该时间段剩余号源不足");
        }
        this.leftVisitCount = leftVisitCount - 1;
        this.updatedAt = LocalDateTime.now();
    }

    public void releaseQuota() {
        int currentLeft = leftVisitCount == null ? 0 : leftVisitCount;
        int currentMax = maxVisitCount == null ? 0 : maxVisitCount;
        this.leftVisitCount = Math.min(currentLeft + 1, currentMax);
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public DoctorSchedule getSchedule() {
        return schedule;
    }

    public Doctor getDoctor() {
        return doctor;
    }

    public LocalTime getSlotStartTime() {
        return slotStartTime;
    }

    public LocalTime getSlotEndTime() {
        return slotEndTime;
    }

    public Integer getMaxVisitCount() {
        return maxVisitCount;
    }

    public Integer getLeftVisitCount() {
        return leftVisitCount;
    }

    public Boolean getEnabled() {
        return enabled;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
