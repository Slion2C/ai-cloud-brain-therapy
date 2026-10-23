package com.cloudbrain.training;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Snapshot of a confirmed exam AI task. Never linked back to the live order after publishing. */
@Entity
@Table(name = "training_case")
public class TrainingCase {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Version private long rowVersion;
    @Column(nullable=false, length=32, unique=true) private String caseCode;
    @Column(nullable=false, length=128) private String title;
    @Column(nullable=false, length=32) private String profile;
    @Column(nullable=false, length=16) private String category;
    @Column(length=32) private String scenarioId;
    private Long sourceOrderId;
    private Long sourceTaskId;
    @Column(nullable=false) private int sourceVersion;
    @Column(nullable=false, columnDefinition="LONGTEXT") private String sourcesJson;
    @Column(nullable=false, columnDefinition="LONGTEXT") private String aiFindingsJson;
    @Column(nullable=false, columnDefinition="LONGTEXT") private String aiQualityJson;
    @Column(nullable=false, columnDefinition="LONGTEXT") private String teacherFindingsJson;
    @Column(nullable=false, columnDefinition="LONGTEXT") private String answerKeyJson="[]";
    @Column(columnDefinition="TEXT") private String disagreementNote;
    @Column(nullable=false, length=500) private String provenance;
    @Column(length=500) private String derivationNote;
    @Column(nullable=false, length=16) private String status="DRAFT";
    @Column(nullable=false) private int sortOrder;
    @Column(nullable=false) private Long createdBy;
    private Long publishedBy;
    private LocalDateTime publishedAt;
    @Column(nullable=false, length=16) private String caseType="EXAM_FINDINGS";
    @Column(length=32) private String provenanceType;
    @Column(columnDefinition="LONGTEXT") private String mediaJson;
    @Column(columnDefinition="LONGTEXT") private String privacyJson;
    private Long privacyConfirmedBy;
    private LocalDateTime privacyConfirmedAt;
    /** Manual check required when a copied raster image has no machine-readable text layer. */
    private Long mediaReviewConfirmedBy;
    private LocalDateTime mediaReviewConfirmedAt;
    /** Internal capture association; excluded from all student views. */
    private Long captureJobId;
    @Column(columnDefinition="LONGTEXT") private String deidentifyReportJson;
    @Column(length=32) private String topic;
    @Column(columnDefinition="TINYINT") private Integer difficulty;
    @Column(length=500) private String difficultyNote;
    @Column(columnDefinition="TINYINT") private Integer difficultyAi;
    @Column(columnDefinition="TEXT") private String difficultyAiReason;
    private LocalDateTime difficultyAiAt;
    @Column(length=16) private String track;
    @Column(length=32) private String groupCode;
    @Column(nullable=false, length=16) private String origin="TEACHER";
    @Column(nullable=false) private int contentRevision=1;
    /** Internal source linkage used only to resolve patient consent; never serialized in student DTOs. */
    private Long consentPatientId;
    private Long consentRegistrationId;
    private Long consentSourceOrderId;
    private Long consentSourceTaskId;
    @Column(nullable=false) private LocalDateTime createdAt=LocalDateTime.now();
    @Column(nullable=false) private LocalDateTime updatedAt=LocalDateTime.now();
    protected TrainingCase() {}
    public TrainingCase(String caseCode,String title,String profile,String category,String scenarioId,Long orderId,Long taskId,int version,
                        String sources,String aiFindings,String aiQuality,String teacherFindings,String provenance,String derivationNote,int sortOrder,Long createdBy) {
        this.caseCode=caseCode; this.title=title; this.profile=profile; this.category=category; this.scenarioId=scenarioId;
        this.sourceOrderId=orderId; this.sourceTaskId=taskId; this.sourceVersion=version; this.sourcesJson=sources; this.aiFindingsJson=aiFindings;
        this.aiQualityJson=aiQuality; this.teacherFindingsJson=teacherFindings; this.provenance=provenance; this.derivationNote=derivationNote;
        this.sortOrder=sortOrder; this.createdBy=createdBy;
    }
    /** Null leaves a field unchanged; blank clears an optional field. */
    public void edit(String title,String category,String scenarioId,String provenance,String derivationNote,Integer sortOrder,String answerKey,String note) {
        if(title!=null) this.title=title;
        if(category!=null) this.category=category;
        if(scenarioId!=null) this.scenarioId=scenarioId.isBlank()?null:scenarioId;
        if(provenance!=null) this.provenance=provenance;
        if(derivationNote!=null) this.derivationNote=derivationNote.isBlank()?null:derivationNote;
        if(sortOrder!=null) this.sortOrder=sortOrder;
        if(answerKey!=null) this.answerKeyJson=answerKey;
        if(note!=null) this.disagreementNote=note.isBlank()?null:note;
        this.updatedAt=LocalDateTime.now();
    }
    /** Marks a case built from a whole visit. No patient, visit or order id is kept. */
    public void staged(String provenanceType,String mediaJson,String privacyJson) {
        this.caseType="STAGED"; this.provenanceType=provenanceType; this.mediaJson=mediaJson; this.privacyJson=privacyJson; this.updatedAt=LocalDateTime.now();
    }
    /** Lab-reading case: one LAB stage frozen from a visit's lab results. No findings, no media. */
    public void labReading(String provenanceType,String privacyJson) {
        this.caseType="LAB_READING"; this.provenanceType=provenanceType; this.privacyJson=privacyJson; this.updatedAt=LocalDateTime.now();
    }
    /** Exam-findings cases keep the same salted privacy tokens as staged cases. */
    public void examFindings(String provenanceType,String mediaJson,String privacyJson) {
        this.caseType="EXAM_FINDINGS"; this.provenanceType=provenanceType; this.mediaJson=mediaJson; this.privacyJson=privacyJson; this.updatedAt=LocalDateTime.now();
    }
    /** Student-side column and group; the caller has already checked that the group belongs to the track. */
    public void placement(String track,String groupCode) { this.track=track; this.groupCode=groupCode; this.updatedAt=LocalDateTime.now(); }
    /** LIBRARY for the base question bank, TEACHER for cases a teacher publishes on their own. */
    public void origin(String origin) { this.origin=origin; this.updatedAt=LocalDateTime.now(); }
    public void provenanceType(String type) { this.provenanceType=type; this.updatedAt=LocalDateTime.now(); }
    public void findings(String aiFindings,String teacherFindings) { this.aiFindingsJson=aiFindings; this.teacherFindingsJson=teacherFindings; this.updatedAt=LocalDateTime.now(); }
    public void answerKey(String key) { this.answerKeyJson=key; this.updatedAt=LocalDateTime.now(); }
    /** Null clears the confirmation, e.g. after student-visible text was edited. */
    public void confirmPrivacy(Long by) { this.privacyConfirmedBy=by; this.privacyConfirmedAt=by==null?null:LocalDateTime.now(); this.updatedAt=LocalDateTime.now(); }
    public void confirmMediaReview(Long by) { this.mediaReviewConfirmedBy=by; this.mediaReviewConfirmedAt=by==null?null:LocalDateTime.now(); this.updatedAt=LocalDateTime.now(); }
    public void reviewedMedia(String mediaJson) { this.mediaJson=mediaJson; this.updatedAt=LocalDateTime.now(); }
    public void captured(Long jobId,String report) { this.captureJobId=jobId; this.deidentifyReportJson=report; this.updatedAt=LocalDateTime.now(); }
    public void consentTarget(Long patientId, Long registrationId, Long sourceOrderId, Long sourceTaskId) {
        this.consentPatientId = patientId;
        this.consentRegistrationId = registrationId;
        this.consentSourceOrderId = sourceOrderId;
        this.consentSourceTaskId = sourceTaskId;
        this.updatedAt = LocalDateTime.now();
    }
    public void contentChanged() {
        this.contentRevision = Math.max(1, this.contentRevision + 1);
        confirmPrivacy(null);
        confirmMediaReview(null);
        this.updatedAt=LocalDateTime.now();
    }
    /**
     * Bumps the consent revision for challenge placement/settings without
     * invalidating a completed privacy or media inspection. Those settings are
     * student-visible for scoring, but do not change the clinical text or files
     * the teacher already checked.
     */
    public void configurationChanged() {
        this.contentRevision = Math.max(1, this.contentRevision + 1);
        this.updatedAt = LocalDateTime.now();
    }
    public void purgeStudentContent() {
        this.title = "已撤回的教学案例";
        this.provenance = "患者授权已失效";
        this.derivationNote = null;
        this.sourcesJson = "[]";
        this.aiFindingsJson = "[]";
        this.aiQualityJson = "{}";
        this.teacherFindingsJson = "[]";
        this.answerKeyJson = "[]";
        this.disagreementNote = null;
        this.mediaJson = null;
        this.privacyJson = null;
        this.deidentifyReportJson = null;
        confirmPrivacy(null); confirmMediaReview(null);
        this.consentRegistrationId = null;
        this.consentSourceOrderId = null;
        this.consentSourceTaskId = null;
        this.consentPatientId = null;
        this.sourceOrderId = null;
        this.sourceTaskId = null;
        this.difficultyAiReason = null;
        this.updatedAt = LocalDateTime.now();
    }
    /** Null leaves a field unchanged; blank note clears it. */
    public void challenge(String topic,Integer difficulty,String note) {
        if(topic!=null) this.topic=topic;
        if(difficulty!=null) this.difficulty=difficulty;
        if(note!=null) this.difficultyNote=note.isBlank()?null:note;
        this.updatedAt=LocalDateTime.now();
    }
    /** AI suggestion only; never changes the teacher-confirmed difficulty. */
    public void aiDifficulty(int stars,String reasonsJson) { this.difficultyAi=stars; this.difficultyAiReason=reasonsJson; this.difficultyAiAt=LocalDateTime.now(); }
    public boolean isStaged() { return "STAGED".equals(caseType); }
    public boolean isLabReading() { return "LAB_READING".equals(caseType); }
    /** Answered through training_case_stage rows (staged and lab-reading cases). */
    public boolean hasStages() { return isStaged() || isLabReading(); }
    public void publish(Long by) { this.status="PUBLISHED"; this.publishedBy=by; this.publishedAt=LocalDateTime.now(); this.updatedAt=publishedAt; }
    public void state(String status) { this.status=status; this.updatedAt=LocalDateTime.now(); }
    public Long getId(){return id;}
    public Long getCreatedBy(){return createdBy;}
    public String getCaseCode(){return caseCode;}
    public String getTitle(){return title;}
    public String getProfile(){return profile;}
    public String getCategory(){return category;}
    public String getScenarioId(){return scenarioId;}
    public Long getSourceOrderId(){return sourceOrderId;}
    public Long getSourceTaskId(){return sourceTaskId;}
    public int getSourceVersion(){return sourceVersion;}
    public String getSourcesJson(){return sourcesJson;}
    public String getAiFindingsJson(){return aiFindingsJson;}
    public String getAiQualityJson(){return aiQualityJson;}
    public String getTeacherFindingsJson(){return teacherFindingsJson;}
    public String getAnswerKeyJson(){return answerKeyJson;}
    public String getDisagreementNote(){return disagreementNote;}
    public String getProvenance(){return provenance;}
    public String getDerivationNote(){return derivationNote;}
    public String getStatus(){return status;}
    public int getSortOrder(){return sortOrder;}
    public LocalDateTime getPublishedAt(){return publishedAt;}
    public LocalDateTime getUpdatedAt(){return updatedAt;}
    public String getCaseType(){return caseType;}
    public String getProvenanceType(){return provenanceType;}
    public String getMediaJson(){return mediaJson;}
    public String getPrivacyJson(){return privacyJson;}
    public Long getPrivacyConfirmedBy(){return privacyConfirmedBy;}
    public LocalDateTime getPrivacyConfirmedAt(){return privacyConfirmedAt;}
    public Long getMediaReviewConfirmedBy(){return mediaReviewConfirmedBy;}
    public LocalDateTime getMediaReviewConfirmedAt(){return mediaReviewConfirmedAt;}
    public Long getCaptureJobId(){return captureJobId;}
    public boolean isCapturedVisit(){return captureJobId!=null;}
    public String getDeidentifyReportJson(){return deidentifyReportJson;}
    public String getTopic(){return topic;}
    public Integer getDifficulty(){return difficulty;}
    public String getDifficultyNote(){return difficultyNote;}
    public Integer getDifficultyAi(){return difficultyAi;}
    public String getDifficultyAiReason(){return difficultyAiReason;}
    public LocalDateTime getDifficultyAiAt(){return difficultyAiAt;}
    public String getTrack(){return track;}
    public String getGroupCode(){return groupCode;}
    public String getOrigin(){return origin;}
    public int getContentRevision(){return contentRevision;}
    public Long getConsentPatientId(){return consentPatientId;}
    public Long getConsentRegistrationId(){return consentRegistrationId;}
    public Long getConsentSourceOrderId(){return consentSourceOrderId;}
    public Long getConsentSourceTaskId(){return consentSourceTaskId;}
}
