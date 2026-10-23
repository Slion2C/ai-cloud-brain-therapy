package com.cloudbrain.training;

import jakarta.persistence.*;

/** One stage of a STAGED case: what the student sees and the teacher's answer, both as JSON. */
@Entity
@Table(name = "training_case_stage")
public class TrainingCaseStage {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable=false) private Long caseId;
    @Column(nullable=false) private int stageNo;
    @Column(nullable=false, length=16) private String stageType;
    @Column(nullable=false, columnDefinition="LONGTEXT") private String contentJson;
    @Column(nullable=false, columnDefinition="LONGTEXT") private String keyJson;
    protected TrainingCaseStage() {}
    public TrainingCaseStage(Long caseId,int stageNo,String stageType,String content,String key) {
        this.caseId=caseId; this.stageNo=stageNo; this.stageType=stageType; this.contentJson=content; this.keyJson=key;
    }
    public void edit(String content,String key) { if(content!=null) this.contentJson=content; if(key!=null) this.keyJson=key; }
    public void purge() { this.contentJson="{}"; this.keyJson="{}"; }
    public Long getId(){return id;}
    public Long getCaseId(){return caseId;}
    public int getStageNo(){return stageNo;}
    public String getStageType(){return stageType;}
    public String getContentJson(){return contentJson;}
    public String getKeyJson(){return keyJson;}
}
