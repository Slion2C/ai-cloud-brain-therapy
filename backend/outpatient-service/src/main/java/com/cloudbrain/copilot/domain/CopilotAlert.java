package com.cloudbrain.copilot.domain;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity @Table(name="copilot_alert")
public class CopilotAlert {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="public_id",nullable=false,unique=true,length=100) private String publicId;
    @Column(name="session_id",nullable=false) private Long sessionId;
    @Column(nullable=false,length=20) private String severity;
    @Column(nullable=false,length=100) private String kind;
    @Column(nullable=false,columnDefinition="TEXT") private String message;
    @Column(name="source_refs_json",columnDefinition="TEXT") private String sourceRefsJson;
    @Column(nullable=false) private Boolean acknowledged=false;
    @Column(name="acknowledged_by") private Long acknowledgedBy;
    @Column(name="acknowledged_at") private LocalDateTime acknowledgedAt;
    @Column(name="created_at",nullable=false) private LocalDateTime createdAt=LocalDateTime.now();
    protected CopilotAlert() {}
    public CopilotAlert(String publicId,Long sessionId,String severity,String kind,String message,String refs){this.publicId=publicId;this.sessionId=sessionId;this.severity=severity;this.kind=kind;this.message=message;this.sourceRefsJson=refs;}
    public String getPublicId(){return publicId;} public Long getSessionId(){return sessionId;} public String getSeverity(){return severity;} public String getKind(){return kind;} public String getMessage(){return message;} public String getSourceRefsJson(){return sourceRefsJson;} public Boolean getAcknowledged(){return acknowledged;}
    public void acknowledge(Long doctorId){acknowledged=true;acknowledgedBy=doctorId;acknowledgedAt=LocalDateTime.now();}
}
