package com.cloudbrain.training;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Append-only. created_at is server time; client_time is for reference only. */
@Entity
@Table(name = "training_event")
public class TrainingEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    private Long attemptId;
    @Column(nullable=false) private Long caseId;
    @Column(nullable=false) private Long studentId;
    @Column(nullable=false, length=24) private String eventType;
    private Integer findingIndex;
    @Column(columnDefinition="LONGTEXT") private String payloadJson;
    private LocalDateTime clientTime;
    @Column(nullable=false) private LocalDateTime createdAt=LocalDateTime.now();
    protected TrainingEvent() {}
    public TrainingEvent(Long attemptId,Long caseId,Long studentId,String type,Integer findingIndex,String payload,LocalDateTime clientTime) {
        this.attemptId=attemptId; this.caseId=caseId; this.studentId=studentId; this.eventType=type;
        this.findingIndex=findingIndex; this.payloadJson=payload; this.clientTime=clientTime;
    }
    public Long getId(){return id;}
    public Long getAttemptId(){return attemptId;}
    public Long getCaseId(){return caseId;}
    public Long getStudentId(){return studentId;}
    public String getEventType(){return eventType;}
    public Integer getFindingIndex(){return findingIndex;}
    public String getPayloadJson(){return payloadJson;}
    public LocalDateTime getCreatedAt(){return createdAt;}
}
