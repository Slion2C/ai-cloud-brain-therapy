package com.cloudbrain.medicalrecord.repository;

import com.cloudbrain.medicalrecord.domain.MedicalRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.time.LocalDateTime;

public interface MedicalRecordRepository extends JpaRepository<MedicalRecord, Long> {

    boolean existsByPatientId(Long patientId);

    List<MedicalRecord> findByPatientIdOrderByVisitTimeDesc(Long patientId);

    List<MedicalRecord> findTop2ByPatientIdOrderByVisitTimeDesc(Long patientId);

    List<MedicalRecord> findByPatientIdAndDoctorIdOrderByVisitTimeDesc(Long patientId, Long doctorId);

    /**
     * Patient history shown to the doctor currently responsible for a recent
     * visit.  The selected registration is authorized in the service before
     * this broader patient-history query is used.
     */
    List<MedicalRecord> findByPatientIdAndVisitTimeGreaterThanEqualOrderByVisitTimeDesc(
            Long patientId, LocalDateTime from);

    Optional<MedicalRecord> findByRegistrationId(Long registrationId);
}
