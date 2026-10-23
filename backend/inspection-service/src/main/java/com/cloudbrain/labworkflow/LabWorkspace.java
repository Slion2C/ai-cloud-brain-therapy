package com.cloudbrain.labworkflow;
import jakarta.persistence.*;
import java.time.LocalDateTime;
@Entity @Table(name="lab_workspace")
public class LabWorkspace {
    @Id Long orderId;
    @Column(columnDefinition="LONGTEXT",nullable=false) String dataJson;
    @Column(columnDefinition="LONGTEXT") String confirmationHistory;
    int revision;
    boolean confirmed;
    Long confirmedBy;
    LocalDateTime updatedAt=LocalDateTime.now();
    @Version long rowVersion;
    protected LabWorkspace(){}
    LabWorkspace(Long id,String data){orderId=id;dataJson=data;}
}
