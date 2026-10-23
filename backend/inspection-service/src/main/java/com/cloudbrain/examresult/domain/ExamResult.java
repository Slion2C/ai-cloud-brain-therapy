package com.cloudbrain.examresult.domain;

import com.cloudbrain.department.domain.Department;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.registration.domain.Registration;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "exam_result")
public class ExamResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "doctor_id")
    private Doctor doctor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "department_id")
    private Department department;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "registration_id")
    private Registration registration;

    private String examNo;
    private String examItem;
    private String examType;
    private LocalDateTime examTime;
    private String summary;
    private String abnormalFlags;
    private String doctorInterpretation;
    private String aiInterpretation;
    private Long acceptedAiDraftId;
    private Long acceptedComparisonId;
    public Long getAcceptedComparisonId(){return acceptedComparisonId;}
    public void acceptComparison(Long id){acceptedComparisonId=id;}
    public void acceptDraft(Long id) { acceptedAiDraftId=id; }
    public Long getAcceptedAiDraftId() { return acceptedAiDraftId; }
    private String source;
    private LocalDateTime createdAt;

    protected ExamResult() {
    }

    public ExamResult(Patient patient,
                      Doctor doctor,
                      Department department,
                      Registration registration,
                      String examNo,
                      String examItem,
                      String examType,
                      LocalDateTime examTime,
                      String summary,
                      String abnormalFlags,
                      String doctorInterpretation,
                      String aiInterpretation,
                      String source) {
        this.patient = patient;
        this.doctor = doctor;
        this.department = department;
        this.registration = registration;
        this.examNo = examNo;
        this.examItem = examItem;
        this.examType = examType;
        this.examTime = examTime;
        this.summary = summary;
        this.abnormalFlags = abnormalFlags;
        this.doctorInterpretation = doctorInterpretation;
        this.aiInterpretation = aiInterpretation;
        this.source = source;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Patient getPatient() { return patient; }
    public Doctor getDoctor() { return doctor; }
    public Department getDepartment() { return department; }
    public Registration getRegistration() { return registration; }
    public String getExamNo() { return examNo; }
    public String getExamItem() { return examItem; }
    public String getExamType() { return examType; }
    public LocalDateTime getExamTime() { return examTime; }
    public String getSummary() { return summary; }
    public String getAbnormalFlags() { return abnormalFlags; }
    public String getDoctorInterpretation() { return doctorInterpretation; }
    public String getAiInterpretation() { return aiInterpretation; }
    public String getSource() { return source; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
