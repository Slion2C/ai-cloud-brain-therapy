package com.cloudbrain.training;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** A generated study report; stats_json is the server-computed summary the text was written from. */
@Entity
@Table(name = "training_ai_report")
public class TrainingAiReport {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable=false) private Long studentId;
    @Column(nullable=false, columnDefinition="LONGTEXT") private String contentJson;
    @Column(nullable=false, columnDefinition="LONGTEXT") private String statsJson;
    @Column(nullable=false) private int submittedCount;
    @Column(nullable=false) private LocalDateTime createdAt=LocalDateTime.now();
    protected TrainingAiReport() {}
    public TrainingAiReport(Long studentId,String contentJson,String statsJson,int submittedCount) {
        this.studentId=studentId; this.contentJson=contentJson; this.statsJson=statsJson; this.submittedCount=submittedCount;
    }
    public Long getId(){return id;}
    public Long getStudentId(){return studentId;}
    public String getContentJson(){return contentJson;}
    public String getStatsJson(){return statsJson;}
    public int getSubmittedCount(){return submittedCount;}
    public LocalDateTime getCreatedAt(){return createdAt;}
}
