package com.cloudbrain.labworkflow;
import jakarta.persistence.*;
import java.time.LocalDateTime;
@Entity @Table(name="lab_ai_task")
public class LabTask {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    Long orderId,previousOrderId,doctorId;
    String kind,status="PENDING",phase="等待处理",fingerprint;
    int revision;
    @Column(columnDefinition="LONGTEXT") String inputJson,resultJson,confirmedJson,auditJson="[]";
    String errorMessage;
    LocalDateTime createdAt=LocalDateTime.now();
    @Version long rowVersion;
    protected LabTask(){}
}
