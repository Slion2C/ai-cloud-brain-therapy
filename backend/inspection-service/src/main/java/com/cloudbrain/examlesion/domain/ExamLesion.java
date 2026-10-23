package com.cloudbrain.examlesion.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "exam_lesion")
public class ExamLesion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "exam_result_id", nullable = false)
    private Long examResultId;

    @Column(name = "exam_order_id", nullable = false)
    private Long examOrderId;

    @Column(name = "lesion_id", nullable = false, length = 64)
    private String lesionId;

    @Column(nullable = false, length = 64)
    private String organ;

    @Column(nullable = false, length = 32)
    private String side;

    @Column(name = "position_label", nullable = false, length = 160)
    private String positionLabel;

    @Column(nullable = false)
    private Double x;

    @Column(nullable = false)
    private Double y;

    @Column(nullable = false)
    private Double z;

    @Column(name = "measurement_text", length = 500)
    private String measurementText;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "doctor_note", columnDefinition = "TEXT")
    private String doctorNote;

    @Column(nullable = false, length = 32)
    private String source;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(name = "source_task_id")
    private Long sourceTaskId;

    @Column(name = "source_version")
    private Integer sourceVersion;

    @Column(name = "doctor_id")
    private Long doctorId;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    protected ExamLesion() {
    }

    public ExamLesion(Long examResultId, Long examOrderId, String lesionId, String organ, String side,
                      String positionLabel, Double x, Double y, Double z, String measurementText,
                      String description, String doctorNote, String source, String status,
                      Long sourceTaskId, Integer sourceVersion, Long doctorId) {
        this.examResultId = examResultId;
        this.examOrderId = examOrderId;
        this.lesionId = lesionId;
        this.organ = organ;
        this.side = side;
        this.positionLabel = positionLabel;
        this.x = x;
        this.y = y;
        this.z = z;
        this.measurementText = measurementText;
        this.description = description;
        this.doctorNote = doctorNote;
        this.source = source;
        this.status = status;
        this.sourceTaskId = sourceTaskId;
        this.sourceVersion = sourceVersion;
        this.doctorId = doctorId;
    }

    public Long getId() { return id; }
    public Long getExamResultId() { return examResultId; }
    public Long getExamOrderId() { return examOrderId; }
    public String getLesionId() { return lesionId; }
    public String getOrgan() { return organ; }
    public String getSide() { return side; }
    public String getPositionLabel() { return positionLabel; }
    public Double getX() { return x; }
    public Double getY() { return y; }
    public Double getZ() { return z; }
    public String getMeasurementText() { return measurementText; }
    public String getDescription() { return description; }
    public String getDoctorNote() { return doctorNote; }
    public String getSource() { return source; }
    public String getStatus() { return status; }
    public Long getSourceTaskId() { return sourceTaskId; }
    public Integer getSourceVersion() { return sourceVersion; }
    public Long getDoctorId() { return doctorId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
