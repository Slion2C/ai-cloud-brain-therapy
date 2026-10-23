package com.cloudbrain.labworkflow;
import jakarta.persistence.*;
import java.time.LocalDateTime;
@Entity @Table(name="lab_import_batch")
public class LabImportBatch {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    Long orderId,patientId,doctorId,confirmedBy,sourceVersion;
    String originalName,fileHash,contentHash,sourceKey,acceptedKey,status="PREVIEW";
    @Lob @Column(columnDefinition="LONGBLOB") byte[] originalFile;
    @Column(columnDefinition="LONGTEXT") String parsedJson,auditJson="[]";
    LocalDateTime createdAt=LocalDateTime.now(),confirmedAt;
    @Version long rowVersion;
}
