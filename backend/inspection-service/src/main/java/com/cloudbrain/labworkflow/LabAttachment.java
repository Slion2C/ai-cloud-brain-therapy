package com.cloudbrain.labworkflow;
import jakarta.persistence.*;
import java.time.LocalDateTime;
@Entity @Table(name="lab_attachment")
public class LabAttachment {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    Long orderId,patientId,doctorId;
    String originalName,mimeType,bucketName,objectKey,stagingKey;
    long sizeBytes;
    String status="PENDING";
    LocalDateTime createdAt=LocalDateTime.now();
    protected LabAttachment(){}
}
