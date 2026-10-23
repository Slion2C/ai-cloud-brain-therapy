package com.cloudbrain.healthadvice.service;

import com.cloudbrain.examresult.repository.ExamResultRepository;
import com.cloudbrain.medicalrecord.repository.MedicalRecordRepository;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.prescription.repository.PrescriptionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HealthAdviceContextService {

    private final MedicalRecordRepository medicalRecordRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final ExamResultRepository examResultRepository;

    public HealthAdviceContextService(MedicalRecordRepository medicalRecordRepository,
                                      PrescriptionRepository prescriptionRepository,
                                      ExamResultRepository examResultRepository) {
        this.medicalRecordRepository = medicalRecordRepository;
        this.prescriptionRepository = prescriptionRepository;
        this.examResultRepository = examResultRepository;
    }

    @Transactional(readOnly = true)
    public HealthAdviceContext load(Patient patient) {
        return new HealthAdviceContext(
                medicalRecordRepository.findByPatientIdOrderByVisitTimeDesc(patient.getId()).stream().findFirst(),
                prescriptionRepository.findByPatientIdOrderByCreatedAtDesc(patient.getId()).stream().findFirst(),
                examResultRepository.findByPatientIdOrderByExamTimeDesc(patient.getId()).stream().findFirst()
        );
    }
}
