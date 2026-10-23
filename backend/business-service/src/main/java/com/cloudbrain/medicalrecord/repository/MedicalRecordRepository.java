package com.cloudbrain.medicalrecord.repository;

import com.cloudbrain.medicalrecord.domain.MedicalRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MedicalRecordRepository extends JpaRepository<MedicalRecord, Long> {

    boolean existsByPatientId(Long patientId);

    List<MedicalRecord> findByPatientIdOrderByVisitTimeDesc(Long patientId);

    List<MedicalRecord> findTop2ByPatientIdOrderByVisitTimeDesc(Long patientId);

    List<MedicalRecord> findByPatientIdAndDoctorIdOrderByVisitTimeDesc(Long patientId, Long doctorId);

    Optional<MedicalRecord> findByRegistrationId(Long registrationId);
}
