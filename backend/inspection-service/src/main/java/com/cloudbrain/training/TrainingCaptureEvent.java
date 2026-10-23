package com.cloudbrain.training;
import jakarta.persistence.*;
import java.time.LocalDateTime;
@Entity @Table(name="training_case_capture_event",indexes=@Index(name="idx_capture_event_job",columnList="job_id,event_type"))
public class TrainingCaptureEvent {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="job_id",nullable=false) private Long jobId;
    @Column(name="event_type",nullable=false,length=32) private String eventType;
    @Column(nullable=false,length=24) private String status;
    @Column(name="source_count",nullable=false) private int sourceCount;
    @Column(name="version_hash",length=64) private String versionHash;
    @Column(columnDefinition="TEXT") private String summary;
    @Column(nullable=false) private LocalDateTime createdAt=LocalDateTime.now();
    protected TrainingCaptureEvent() {}
    public TrainingCaptureEvent(Long jobId,String eventType,String status,int sourceCount,String versionHash,String summary){this.jobId=jobId;this.eventType=eventType;this.status=status;this.sourceCount=sourceCount;this.versionHash=versionHash;this.summary=summary;}
    public Long getId(){return id;} public Long getJobId(){return jobId;} public String getEventType(){return eventType;} public String getStatus(){return status;} public int getSourceCount(){return sourceCount;} public String getVersionHash(){return versionHash;} public String getSummary(){return summary;} public LocalDateTime getCreatedAt(){return createdAt;}
}
