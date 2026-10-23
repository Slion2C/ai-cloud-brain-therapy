package com.cloudbrain.training;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

@Entity
@Table(name = "training_attempt")
public class TrainingAttempt {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable=false) private Long caseId;
    @Column(nullable=false) private Long studentId;
    @Column(nullable=false, length=16) private String status="IN_PROGRESS";
    @Column(nullable=false) private LocalDateTime startedAt=LocalDateTime.now();
    private LocalDateTime submittedAt;
    @Column(nullable=false) private int currentStage=1;
    @Column(precision=5, scale=4) private BigDecimal scoreRate;
    protected TrainingAttempt() {}
    /** Staged cases only: the next stage the student may open. Never moves backwards. */
    public void advance(int stage) { if(stage>currentStage) this.currentStage=stage; }
    public int getCurrentStage(){return currentStage;}
    public TrainingAttempt(Long caseId,Long studentId) { this.caseId=caseId; this.studentId=studentId; }
    public boolean submitted() { return "SUBMITTED".equals(status); }
    public void submit() { this.status="SUBMITTED"; this.submittedAt=LocalDateTime.now(); }
    /** rate is clamped to 0..1 and stored with 4 decimals; it is fixed once submitted. */
    public void submit(double rate) { submit(); this.scoreRate=BigDecimal.valueOf(Math.max(0,Math.min(1,rate))).setScale(4,RoundingMode.HALF_UP); }
    public BigDecimal getScoreRate(){return scoreRate;}
    public Long getId(){return id;}
    public Long getCaseId(){return caseId;}
    public Long getStudentId(){return studentId;}
    public String getStatus(){return status;}
    public LocalDateTime getStartedAt(){return startedAt;}
    public LocalDateTime getSubmittedAt(){return submittedAt;}
}
