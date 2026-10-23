package com.cloudbrain.training;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "training_answer")
public class TrainingAnswer {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable=false) private Long attemptId;
    @Column(nullable=false) private int findingIndex;
    @Column(nullable=false, length=8) private String decision;
    @Column(nullable=false, columnDefinition="LONGTEXT") private String reasonsJson;
    @Column(length=200) private String note;
    @Column(nullable=false) private LocalDateTime answeredAt=LocalDateTime.now();
    protected TrainingAnswer() {}
    public TrainingAnswer(Long attemptId,int findingIndex) { this.attemptId=attemptId; this.findingIndex=findingIndex; }
    public void answer(String decision,String reasons,String note) { this.decision=decision; this.reasonsJson=reasons; this.note=note; this.answeredAt=LocalDateTime.now(); }
    public Long getId(){return id;}
    public Long getAttemptId(){return attemptId;}
    public int getFindingIndex(){return findingIndex;}
    public String getDecision(){return decision;}
    public String getReasonsJson(){return reasonsJson;}
    public String getNote(){return note;}
    public LocalDateTime getAnsweredAt(){return answeredAt;}
}
