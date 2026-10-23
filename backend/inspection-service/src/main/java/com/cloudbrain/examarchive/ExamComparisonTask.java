package com.cloudbrain.examarchive;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity @Table(name="exam_comparison_task")
public class ExamComparisonTask {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    @Column(nullable=false) Long previousOrderId;
    @Column(nullable=false) Long currentOrderId;
    @Column(nullable=false) Long doctorId;
    @Column(nullable=false,length=32) String profile;
    @Column(nullable=false,length=24) String status="PENDING";
    @Column(nullable=false,length=100) String phase="等待处理";
    @Column(nullable=false) int revision;
    @Column(nullable=false,length=64) String fingerprint;
    @Column(nullable=false,columnDefinition="LONGTEXT") String inputJson;
    @Column(nullable=false,columnDefinition="LONGTEXT") String contextJson;
    @Column(columnDefinition="LONGTEXT") String resultJson;
    @Column(columnDefinition="LONGTEXT") String confirmedJson;
    @Column(nullable=false,columnDefinition="LONGTEXT") String auditJson="[]";
    @Column(length=1000) String errorMessage;
    Long confirmedBy;
    LocalDateTime confirmedAt;
    Long appliedBy;
    LocalDateTime appliedAt;
    @Column(nullable=false) LocalDateTime createdAt=LocalDateTime.now();
    @Version long rowVersion;
    protected ExamComparisonTask(){}
    void fail(String error){status="FAILED";phase="处理失败";errorMessage=error.length()>1000?error.substring(0,1000):error;}
}
