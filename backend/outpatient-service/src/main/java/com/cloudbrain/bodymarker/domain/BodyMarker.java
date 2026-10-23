package com.cloudbrain.bodymarker.domain;

import com.cloudbrain.registration.domain.Registration;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "body_marker")
public class BodyMarker {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "registration_id", nullable = false)
    private Registration registration;
    @Column(nullable = false, length = 16) private String source;
    @Column(name = "marker_type", nullable = false, length = 16) private String markerType;
    @Column(nullable = false, length = 24) private String status;
    @Column(nullable = false, length = 80) private String anatomyId;
    @Column(nullable = false, length = 120) private String anatomyLabel;
    @Column(nullable = false, length = 16) private String side;
    @Column(nullable = false, length = 16) private String surface;
    @Column(nullable = false, length = 16) private String layer;
    @Column(nullable = false, length = 2000) private String description;
    @Column(length = 32) private String severity;
    @Column(length = 120) private String onset;
    @Column(length = 2000) private String doctorNote;
    @Column(length = 1000) private String returnReason;
    private Long createdBy;
    private Long reviewedBy;
    @Column(nullable = false, length = 64) private String modelVersion;
    @Column(nullable = false) private LocalDateTime createdAt;
    @Column(nullable = false) private LocalDateTime updatedAt;
    private LocalDateTime reviewedAt;

    public void deleteDraft() { this.status="DELETED"; this.updatedAt=LocalDateTime.now(); }
    protected BodyMarker() {}
    public BodyMarker(Registration registration, String source, String markerType, String status, String anatomyId,
                      String anatomyLabel, String side, String surface, String layer, String description,
                      String severity, String onset, String doctorNote, String createdBy, String modelVersion) {
        this.registration=registration; this.source=source; this.markerType=markerType; this.status=status;
        this.anatomyId=anatomyId; this.anatomyLabel=anatomyLabel; this.side=side; this.surface=surface; this.layer=layer;
        this.description=description; this.severity=severity; this.onset=onset; this.doctorNote=doctorNote;
        this.createdBy = createdBy == null ? null : Long.valueOf(createdBy); this.modelVersion=modelVersion;
        this.createdAt=LocalDateTime.now(); this.updatedAt=this.createdAt;
    }
    public Long getId(){return id;} public Registration getRegistration(){return registration;} public String getSource(){return source;}
    public String getMarkerType(){return markerType;} public String getStatus(){return status;} public String getAnatomyId(){return anatomyId;}
    public String getAnatomyLabel(){return anatomyLabel;} public String getSide(){return side;} public String getSurface(){return surface;}
    public String getLayer(){return layer;} public String getDescription(){return description;} public String getSeverity(){return severity;}
    public String getOnset(){return onset;} public String getDoctorNote(){return doctorNote;} public String getReturnReason(){return returnReason;}
    public Long getCreatedBy(){return createdBy;} public Long getReviewedBy(){return reviewedBy;} public String getModelVersion(){return modelVersion;}
    public LocalDateTime getCreatedAt(){return createdAt;} public LocalDateTime getUpdatedAt(){return updatedAt;} public LocalDateTime getReviewedAt(){return reviewedAt;}
    public void update(String anatomyId,String anatomyLabel,String side,String surface,String layer,String description,String severity,String onset,String doctorNote){
        this.anatomyId=anatomyId;this.anatomyLabel=anatomyLabel;this.side=side;this.surface=surface;this.layer=layer;this.description=description;this.severity=severity;this.onset=onset;this.doctorNote=doctorNote;this.updatedAt=LocalDateTime.now();
    }
    public void review(String action, Long reviewer, String reason){
        this.reviewedBy=reviewer; this.reviewedAt=LocalDateTime.now(); this.updatedAt=this.reviewedAt;
        this.status="CONFIRM".equals(action)?"CONFIRMED":"RETURNED"; this.returnReason=reason;
    }
}
