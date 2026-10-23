package com.cloudbrain.training;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Set;

@Entity
@Table(name = "training_case_capture_job", indexes = {
        @Index(name = "idx_capture_doctor_status", columnList = "doctor_account_id,status,created_at"),
        @Index(name = "idx_capture_registration_status", columnList = "registration_id,status")
})
public class TrainingCaptureJob {
    public static final String QUEUED="QUEUED", COLLECTING="COLLECTING", REDACTING="REDACTING", AI_PROCESSING="AI_PROCESSING", READY_FOR_REVIEW="READY_FOR_REVIEW", FAILED="FAILED";
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name="registration_id", nullable=false) private Long registrationId;
    /** Internal patient linkage used to resolve consent; never serialized in API views. */
    @Column(name="patient_id") private Long patientId;
    @Column(name="doctor_account_id", nullable=false) private Long doctorAccountId;
    @Column(nullable=false,length=24) private String status=QUEUED;
    @Column(name="current_stage",length=64) private String currentStage;
    @Column(nullable=false) private int progress;
    @Column(name="failure_reason",length=1000) private String failureReason;
    @Column(name="case_id") private Long caseId;
    @Column(name="source_version_hash",length=64) private String sourceVersionHash;
    @Column(name="timeline_json",columnDefinition="LONGTEXT") private String timelineJson="[]";
    @Column(name="worker_token",length=64) private String workerToken;
    @Column(name="lease_expires_at") private LocalDateTime leaseExpiresAt;
    @Column(nullable=false) private LocalDateTime createdAt=LocalDateTime.now();
    @Column(nullable=false) private LocalDateTime updatedAt=LocalDateTime.now();
    protected TrainingCaptureJob() {}
    public TrainingCaptureJob(Long registrationId, Long doctorAccountId) { this.registrationId=registrationId; this.doctorAccountId=doctorAccountId; this.currentStage="等待处理"; }
    public void linkPatient(Long patientId) { this.patientId=patientId; this.updatedAt=LocalDateTime.now(); }
    public void progress(String status,String stage,int progress){this.status=status;this.currentStage=stage;this.progress=Math.max(0,Math.min(100,progress));this.updatedAt=LocalDateTime.now();}
    public void fail(String reason){this.status=FAILED;this.failureReason=reason==null?"采集任务失败":reason;this.leaseExpiresAt=null;this.updatedAt=LocalDateTime.now();}
    public void queue(){this.status=QUEUED;this.currentStage="等待重试";this.progress=0;this.failureReason=null;this.caseId=null;this.sourceVersionHash=null;this.timelineJson="[]";this.workerToken=null;this.leaseExpiresAt=null;this.updatedAt=LocalDateTime.now();}
    public void ready(Long caseId,String hash,String timeline){this.caseId=caseId;this.sourceVersionHash=hash;this.timelineJson=timeline==null?"[]":timeline;this.status=READY_FOR_REVIEW;this.currentStage="等待医生复核";this.progress=100;this.leaseExpiresAt=null;this.updatedAt=LocalDateTime.now();}
    public boolean ownedBy(String workerToken) { return Objects.equals(this.workerToken, workerToken) && Set.of(COLLECTING, REDACTING, AI_PROCESSING).contains(status) && leaseExpiresAt != null && leaseExpiresAt.isAfter(LocalDateTime.now()); }
    public String getWorkerToken(){return workerToken;} public LocalDateTime getLeaseExpiresAt(){return leaseExpiresAt;}
    public Long getId(){return id;} public Long getRegistrationId(){return registrationId;} public Long getPatientId(){return patientId;} public Long getDoctorAccountId(){return doctorAccountId;} public String getStatus(){return status;} public String getCurrentStage(){return currentStage;} public int getProgress(){return progress;} public String getFailureReason(){return failureReason;} public Long getCaseId(){return caseId;} public String getSourceVersionHash(){return sourceVersionHash;} public String getTimelineJson(){return timelineJson;} public LocalDateTime getCreatedAt(){return createdAt;} public LocalDateTime getUpdatedAt(){return updatedAt;}
}
