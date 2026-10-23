package com.cloudbrain.bodymarker.domain;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name="body_marker_audit")
public class BodyMarkerAudit {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    private Long markerId;
    private String action;
    private String actorType;
    private Long actorId;
    @Column(columnDefinition="json", nullable=false) private String snapshotJson;
    private LocalDateTime createdAt;
    protected BodyMarkerAudit() {}
    public BodyMarkerAudit(Long markerId,String action,String actorType,Long actorId,String snapshotJson) {
        this.markerId=markerId;this.action=action;this.actorType=actorType;this.actorId=actorId;
        this.snapshotJson=snapshotJson;this.createdAt=LocalDateTime.now();
    }
    public Long getId(){return id;} public Long getMarkerId(){return markerId;}
    public String getAction(){return action;} public String getActorType(){return actorType;}
    public Long getActorId(){return actorId;} public String getSnapshotJson(){return snapshotJson;}
    public LocalDateTime getCreatedAt(){return createdAt;}
}
