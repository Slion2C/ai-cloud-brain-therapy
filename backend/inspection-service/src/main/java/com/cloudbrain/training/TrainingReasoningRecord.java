package com.cloudbrain.training;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name="training_reasoning_record")
public class TrainingReasoningRecord {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    @Column(nullable=false) Long attemptId;
    @Column(nullable=false) int stageNo;
    @Column(nullable=false,length=64) String sourceHash;
    @Column(nullable=false,columnDefinition="LONGTEXT") String sourcesJson;
    @Column(nullable=false,columnDefinition="LONGTEXT") String documentJson;
    @Column(nullable=false) boolean confirmed;
    @Column(name="ai_generated",nullable=false) boolean generated;
    LocalDateTime frozenAt;
    @Column(nullable=false) LocalDateTime updatedAt;
    protected TrainingReasoningRecord() {}
    TrainingReasoningRecord(Long attemptId,int stageNo) { this.attemptId=attemptId;this.stageNo=stageNo; }
    void save(String hash,String sources,String document,boolean confirmed) {
        this.sourceHash=hash;this.sourcesJson=sources;this.documentJson=document;this.confirmed=confirmed;this.updatedAt=LocalDateTime.now();
    }
}
