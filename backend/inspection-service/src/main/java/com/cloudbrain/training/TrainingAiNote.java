package com.cloudbrain.training;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Cached AI explanation (EXPLAIN) or one follow-up answer (FOLLOW_UP) of a submitted stage; stage_no 0 for single-stage cases. */
@Entity
@Table(name = "training_ai_note")
public class TrainingAiNote {
    public static final String EXPLAIN="EXPLAIN", FOLLOW_UP="FOLLOW_UP";
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable=false) private Long attemptId;
    @Column(nullable=false) private Long studentId;
    @Column(nullable=false) private Long caseId;
    @Column(nullable=false) private int stageNo;
    @Column(nullable=false, length=16) private String kind;
    @Column(length=400) private String question;
    @Column(nullable=false, columnDefinition="LONGTEXT") private String contentJson;
    @Column(nullable=false) private LocalDateTime createdAt=LocalDateTime.now();
    protected TrainingAiNote() {}
    public TrainingAiNote(Long attemptId,Long studentId,Long caseId,int stageNo,String kind,String question,String contentJson) {
        this.attemptId=attemptId; this.studentId=studentId; this.caseId=caseId; this.stageNo=stageNo;
        this.kind=kind; this.question=question; this.contentJson=contentJson;
    }
    public Long getId(){return id;}
    public Long getAttemptId(){return attemptId;}
    public Long getStudentId(){return studentId;}
    public Long getCaseId(){return caseId;}
    public int getStageNo(){return stageNo;}
    public String getKind(){return kind;}
    public String getQuestion(){return question;}
    public String getContentJson(){return contentJson;}
    public LocalDateTime getCreatedAt(){return createdAt;}
}
