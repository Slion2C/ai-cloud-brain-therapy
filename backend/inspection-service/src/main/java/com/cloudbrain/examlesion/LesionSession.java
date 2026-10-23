package com.cloudbrain.examlesion;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity @Table(name="exam_lesion_session")
public class LesionSession {
    @Id public Long orderId;
    @Column(nullable=false) public Long doctorId;
    @Column(nullable=false,length=24) public String status="IMPORTED";
    @Column(nullable=false,length=80) public String phase="资料已导入";
    @Column(nullable=false) public int revision;
    @Column(nullable=false,columnDefinition="LONGTEXT") public String importJson="{}";
    @Column(length=64) public String seriesId;
    @Column(nullable=false) public boolean pixelsReviewed;
    @Column(nullable=false) public boolean patientConfirmed;
    @Column(nullable=false,columnDefinition="LONGTEXT") public String lesionsJson="[]";
    @Column(columnDefinition="LONGTEXT") public String retrievalJson;
    @Column(nullable=false,columnDefinition="LONGTEXT") public String auditJson="[]";
    public Long analysisTaskId;
    @Column(length=1000) public String errorMessage;
    @Column(nullable=false) public LocalDateTime updatedAt=LocalDateTime.now();
    @Version public long rowVersion;
    public void state(String status,String phase){this.status=status;this.phase=phase;this.updatedAt=LocalDateTime.now();this.errorMessage=null;}
}
