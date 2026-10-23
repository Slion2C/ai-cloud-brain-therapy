package com.cloudbrain.training;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name="training_learning_revision")
public class TrainingLearningRevision {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    @Column(nullable=false) Long attemptId;
    @Column(nullable=false,length=36) String draftToken;
    Integer versionNo;
    @Column(nullable=false,columnDefinition="LONGTEXT") String summary="";
    @Column(nullable=false,length=1000) String changeReason="";
    @Column(nullable=false,columnDefinition="LONGTEXT") String reasoningJson;
    @Column(nullable=false) boolean reasoningConfirmed;
    @Column(nullable=false) boolean reasoningGenerated;
    @Column(nullable=false,length=64) String sourceHash;
    @Column(length=64) String reviewHash;
    @Column(columnDefinition="LONGTEXT") String reviewJson;
    @Column(nullable=false) LocalDateTime createdAt=LocalDateTime.now();
    @Column(nullable=false) LocalDateTime updatedAt=LocalDateTime.now();
    LocalDateTime submittedAt;
    protected TrainingLearningRevision() {}
    TrainingLearningRevision(Long attemptId,String token) { this.attemptId=attemptId;this.draftToken=token; }
}
