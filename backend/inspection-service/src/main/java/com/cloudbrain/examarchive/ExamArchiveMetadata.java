package com.cloudbrain.examarchive;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity @Table(name="exam_archive_metadata")
public class ExamArchiveMetadata {
    @Id Long orderId;
    @Column(nullable=false,columnDefinition="LONGTEXT") String dataJson;
    @Column(nullable=false) long revision;
    @Column(nullable=false) Long confirmedBy;
    @Column(nullable=false) LocalDateTime updatedAt;
    @Version long rowVersion;
    protected ExamArchiveMetadata(){}
    ExamArchiveMetadata(Long orderId){this.orderId=orderId;}
}
