package com.cloudbrain.training;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "training_stage_answer")
public class TrainingStageAnswer {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable=false) private Long attemptId;
    @Column(nullable=false) private int stageNo;
    @Column(nullable=false, columnDefinition="LONGTEXT") private String answerJson;
    @Column(columnDefinition="LONGTEXT") private String scoreJson;
    @Column(nullable=false) private LocalDateTime savedAt=LocalDateTime.now();
    private LocalDateTime submittedAt;
    protected TrainingStageAnswer() {}
    public TrainingStageAnswer(Long attemptId,int stageNo) { this.attemptId=attemptId; this.stageNo=stageNo; this.answerJson="{}"; }
    public boolean submitted() { return submittedAt!=null; }
    public void save(String answer) { this.answerJson=answer; this.savedAt=LocalDateTime.now(); }
    public void submit(String score) { this.scoreJson=score; this.submittedAt=LocalDateTime.now(); }
    public Long getId(){return id;}
    public Long getAttemptId(){return attemptId;}
    public int getStageNo(){return stageNo;}
    public String getAnswerJson(){return answerJson;}
    public String getScoreJson(){return scoreJson;}
    public LocalDateTime getSavedAt(){return savedAt;}
    public LocalDateTime getSubmittedAt(){return submittedAt;}
}
