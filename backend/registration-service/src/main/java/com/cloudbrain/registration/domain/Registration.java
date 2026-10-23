package com.cloudbrain.registration.domain;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.doctor.domain.Doctor;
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
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "registration")
public class Registration {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 40)
    private String registrationNo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "department_id", nullable = false)
    private Department department;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "doctor_id", nullable = false)
    private Doctor doctor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "schedule_id")
    private DoctorSchedule schedule;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "slot_id")
    private DoctorScheduleSlot slot;

    @Column(nullable = false)
    private LocalDate visitDate;

    @Column(nullable = false, length = 20)
    private String timeSlot;

    @Column(length = 1000)
    private String symptomDescription;

    /** Confirmed AI triage the patient booked from (ai-service triage_result.id); null when booked directly. */
    @Column(name = "triage_result_id")
    private Long triageResultId;

    @Column(nullable = false, length = 20)
    private String queueNo;

    @Column(nullable = false)
    private Integer queueAheadCount;

    @Column(nullable = false)
    private Integer estimatedWaitMinutes;

    @Column(nullable = false)
    private LocalDateTime estimatedStartTime;

    @Column(nullable = false, length = 20)
    private String status = "PENDING";

    @Column(nullable = false, length = 30)
    private String paymentMethod;

    @Column(nullable = false, length = 20)
    private String paymentStatus = "PAID";

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal feeAmount = new BigDecimal("20.00");

    @Column(nullable = false, length = 100)
    private String floor;

    @Column(nullable = false, length = 100)
    private String room;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Version
    @Column(name = "row_version", nullable = false)
    private Long rowVersion = 0L;

    private LocalDateTime updatedAt;
    private LocalDateTime cancelledAt;
    private LocalDateTime calledAt;
    private LocalDateTime completedAt;

    protected Registration() {
    }

    public Registration(String registrationNo,
                        Patient patient,
                        Department department,
                        Doctor doctor,
                        DoctorSchedule schedule,
                        DoctorScheduleSlot slot,
                        LocalDate visitDate,
                        String timeSlot,
                        String symptomDescription,
                        String queueNo,
                        Integer queueAheadCount,
                        Integer estimatedWaitMinutes,
                        LocalDateTime estimatedStartTime,
                        String paymentMethod,
                        String floor,
                        String room) {
        this.registrationNo = registrationNo;
        this.patient = patient;
        this.department = department;
        this.doctor = doctor;
        this.schedule = schedule;
        this.slot = slot;
        this.visitDate = visitDate;
        this.timeSlot = timeSlot;
        this.symptomDescription = symptomDescription;
        this.queueNo = queueNo;
        this.queueAheadCount = queueAheadCount;
        this.estimatedWaitMinutes = estimatedWaitMinutes;
        this.estimatedStartTime = estimatedStartTime;
        this.paymentMethod = paymentMethod;
        this.floor = floor;
        this.room = room;
    }

    public void cancel() {
        if ("CANCELLED".equals(this.status)) {
            throw new BusinessException(409, "挂号已取消，不能重复操作");
        }
        if (!"PENDING".equals(this.status)) {
            throw new BusinessException(409, "当前状态不能取消挂号");
        }
        this.status = "CANCELLED";
        this.cancelledAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    public void markNoShow() {
        if (!"PENDING".equals(this.status) && !"CHECKED_IN".equals(this.status)) {
            throw new BusinessException(409, "当前状态不能标记为爽约");
        }
        this.status = "NO_SHOW";
        this.updatedAt = LocalDateTime.now();
    }

    public void skip() {
        if (!"PENDING".equals(this.status) && !"CHECKED_IN".equals(this.status)) {
            throw new BusinessException(409, "当前状态不能跳过候诊");
        }
        this.status = "SKIPPED";
        this.updatedAt = LocalDateTime.now();
    }

    public void startVisit() {
        if (!"PENDING".equals(this.status) && !"CHECKED_IN".equals(this.status)) {
            if ("IN_PROGRESS".equals(this.status)) return;
            throw new BusinessException(409, "当前状态不能开始就诊");
        }
        LocalDateTime now = LocalDateTime.now();
        this.status = "IN_PROGRESS";
        if (this.calledAt == null) {
            this.calledAt = now;
        }
        this.updatedAt = now;
    }

    public void checkIn() {
        if (!"PENDING".equals(this.status)) {
            if ("CHECKED_IN".equals(this.status)) return;
            throw new BusinessException(409, "当前状态不能签到");
        }
        this.status = "CHECKED_IN";
        this.updatedAt = LocalDateTime.now();
    }

    public void reschedule(DoctorSchedule schedule, DoctorScheduleSlot slot, LocalDate visitDate,
                           String timeSlot, Integer queueAheadCount, Integer estimatedWaitMinutes,
                           LocalDateTime estimatedStartTime, String floor, String room) {
        if (!"PENDING".equals(this.status)) {
            throw new BusinessException(409, "当前预约状态不能改期");
        }
        this.schedule = schedule;
        this.slot = slot;
        this.visitDate = visitDate;
        this.timeSlot = timeSlot;
        this.queueAheadCount = queueAheadCount;
        this.estimatedWaitMinutes = estimatedWaitMinutes;
        this.estimatedStartTime = estimatedStartTime;
        this.floor = floor;
        this.room = room;
        this.queueNo = this.queueNo == null ? "A001" : this.queueNo;
        this.updatedAt = LocalDateTime.now();
    }

    public void completeVisit() {
        if ("COMPLETED".equals(this.status)) {
            throw new BusinessException(409, "就诊已完成，不能重复操作");
        }
        if (!"IN_PROGRESS".equals(this.status) && !"PENDING".equals(this.status) && !"CHECKED_IN".equals(this.status)) {
            throw new BusinessException(409, "当前状态不能完成就诊");
        }
        LocalDateTime now = LocalDateTime.now();
        this.status = "COMPLETED";
        if (this.calledAt == null) {
            this.calledAt = now;
        }
        this.completedAt = now;
        this.updatedAt = now;
    }

    public Long getId() { return id; }
    public String getRegistrationNo() { return registrationNo; }
    public Patient getPatient() { return patient; }
    public Department getDepartment() { return department; }
    public Doctor getDoctor() { return doctor; }
    public DoctorSchedule getSchedule() { return schedule; }
    public DoctorScheduleSlot getSlot() { return slot; }
    public LocalDate getVisitDate() { return visitDate; }
    public String getTimeSlot() { return timeSlot; }
    public String getSymptomDescription() { return symptomDescription; }
    public void setSymptomDescription(String symptomDescription) { this.symptomDescription = symptomDescription; }
    public Long getTriageResultId() { return triageResultId; }
    public void linkTriage(Long triageResultId) { this.triageResultId = triageResultId; }
    public String getQueueNo() { return queueNo; }
    public Integer getQueueAheadCount() { return queueAheadCount; }
    public Integer getEstimatedWaitMinutes() { return estimatedWaitMinutes; }
    public LocalDateTime getEstimatedStartTime() { return estimatedStartTime; }
    public String getStatus() { return status; }
    public String getPaymentMethod() { return paymentMethod; }
    public String getPaymentStatus() { return paymentStatus; }
    public BigDecimal getFeeAmount() { return feeAmount; }
    public String getFloor() { return floor; }
    public String getRoom() { return room; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getCancelledAt() { return cancelledAt; }
    public LocalDateTime getCalledAt() { return calledAt; }
    public LocalDateTime getCompletedAt() { return completedAt; }
}
