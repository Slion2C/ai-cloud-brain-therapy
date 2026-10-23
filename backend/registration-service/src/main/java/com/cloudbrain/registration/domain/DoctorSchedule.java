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
import java.time.LocalTime;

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

    @Column(name = "shift_type", nullable = false, length = 20)
    private String shiftType = "AM";

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime = LocalTime.of(8, 0);

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime = LocalTime.of(12, 0);

    @Column(name = "total_quota", nullable = false)
    private Integer totalQuota;

    @Column(name = "left_quota", nullable = false)
    private Integer leftQuota;

    @Column(name = "max_visit_count", nullable = false)
    private Integer maxVisitCount;

    @Column(name = "left_visit_count", nullable = false)
    private Integer leftVisitCount;

    @Column(nullable = false, length = 20)
    private String status = "OPEN";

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
        LocalTime start = parseStartTime(timeSlot);
        LocalTime end = parseEndTime(timeSlot, start);
        update(scheduleDate, timeSlot, shiftTypeFor(start), start, end, totalQuota, leftQuota);
    }

    public void update(LocalDate scheduleDate,
                       String timeSlot,
                       String shiftType,
                       LocalTime startTime,
                       LocalTime endTime,
                       Integer maxVisitCount,
                       Integer leftVisitCount) {
        if (maxVisitCount == null || maxVisitCount <= 0) {
            throw new BusinessException(400, "maxVisitCount must be greater than 0");
        }
        if (startTime == null || endTime == null || !endTime.isAfter(startTime)) {
            throw new BusinessException(400, "endTime must be after startTime");
        }
        int normalizedLeft = leftVisitCount == null ? maxVisitCount : leftVisitCount;
        if (normalizedLeft < 0 || normalizedLeft > maxVisitCount) {
            throw new BusinessException(400, "leftVisitCount must be between 0 and maxVisitCount");
        }
        this.scheduleDate = scheduleDate;
        this.startTime = startTime;
        this.endTime = endTime;
        this.shiftType = normalizeShiftType(shiftType, startTime);
        this.timeSlot = normalizeTimeSlot(timeSlot, startTime, endTime);
        this.maxVisitCount = maxVisitCount;
        this.leftVisitCount = normalizedLeft;
        this.totalQuota = maxVisitCount;
        this.leftQuota = normalizedLeft;
        refreshStatus();
        this.updatedAt = LocalDateTime.now();
    }

    public void setDoctor(Doctor doctor) {
        this.doctor = doctor;
        this.updatedAt = LocalDateTime.now();
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled;
        refreshStatus();
        this.updatedAt = LocalDateTime.now();
    }

    public void occupyQuota() {
        if (!Boolean.TRUE.equals(enabled)) {
            throw new BusinessException(400, "该排班已停用，不能挂号");
        }
        if (leftVisitCount == null || leftVisitCount <= 0) {
            throw new BusinessException(400, "该排班剩余号源不足");
        }
        this.leftVisitCount = leftVisitCount - 1;
        this.leftQuota = this.leftVisitCount;
        refreshStatus();
        this.updatedAt = LocalDateTime.now();
    }

    public void releaseQuota() {
        int currentLeft = leftVisitCount == null ? 0 : leftVisitCount;
        int currentMax = maxVisitCount == null ? 0 : maxVisitCount;
        this.leftVisitCount = Math.min(currentLeft + 1, currentMax);
        this.leftQuota = this.leftVisitCount;
        refreshStatus();
        this.updatedAt = LocalDateTime.now();
    }

    private void refreshStatus() {
        if (!Boolean.TRUE.equals(enabled)) {
            this.status = "STOPPED";
        } else if (leftVisitCount != null && leftVisitCount <= 0) {
            this.status = "FULL";
        } else {
            this.status = "OPEN";
        }
    }

    private static LocalTime parseStartTime(String timeSlot) {
        String value = normalizeRawTimeSlot(timeSlot);
        if ("上午".equals(value)) {
            return LocalTime.of(8, 0);
        }
        if ("下午".equals(value)) {
            return LocalTime.of(14, 0);
        }
        String start = value.contains("-") ? value.split("-", 2)[0].trim()
                : value.contains("~") ? value.split("~", 2)[0].trim()
                : value;
        return LocalTime.parse(start);
    }

    private static LocalTime parseEndTime(String timeSlot, LocalTime startTime) {
        String value = normalizeRawTimeSlot(timeSlot);
        if ("上午".equals(value)) {
            return LocalTime.of(12, 0);
        }
        if ("下午".equals(value)) {
            return LocalTime.of(17, 0);
        }
        if (value.contains("-")) {
            return LocalTime.parse(value.split("-", 2)[1].trim());
        }
        if (value.contains("~")) {
            return LocalTime.parse(value.split("~", 2)[1].trim());
        }
        return startTime.plusMinutes(30);
    }

    private static String normalizeRawTimeSlot(String timeSlot) {
        if (timeSlot == null || timeSlot.isBlank()) {
            throw new BusinessException(400, "timeSlot is required");
        }
        return timeSlot.trim();
    }

    private static String normalizeTimeSlot(String timeSlot, LocalTime startTime, LocalTime endTime) {
        String value = timeSlot == null ? null : timeSlot.trim();
        if (value == null || value.isBlank() || "上午".equals(value) || "下午".equals(value)) {
            return startTime + "-" + endTime;
        }
        return value;
    }

    private static String shiftTypeFor(LocalTime startTime) {
        return startTime.isBefore(LocalTime.NOON) ? "AM" : "PM";
    }

    private static String normalizeShiftType(String shiftType, LocalTime startTime) {
        String normalized = shiftType == null || shiftType.isBlank() ? shiftTypeFor(startTime) : shiftType.trim().toUpperCase();
        if (!"AM".equals(normalized) && !"PM".equals(normalized)) {
            throw new BusinessException(400, "shiftType must be AM or PM");
        }
        return normalized;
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

    public String getShiftType() {
        return shiftType;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public Integer getTotalQuota() {
        return totalQuota;
    }

    public Integer getLeftQuota() {
        return leftQuota;
    }

    public Integer getMaxVisitCount() {
        return maxVisitCount;
    }

    public Integer getLeftVisitCount() {
        return leftVisitCount;
    }

    public String getStatus() {
        return status;
    }

    public Boolean getEnabled() {
        return enabled;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
