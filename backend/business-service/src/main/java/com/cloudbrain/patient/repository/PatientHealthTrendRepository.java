package com.cloudbrain.patient.repository;

import com.cloudbrain.patient.domain.PatientHealthTrend;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PatientHealthTrendRepository extends JpaRepository<PatientHealthTrend, Long> {

    List<PatientHealthTrend> findTop7ByPatientIdOrderByRecordDateDesc(Long patientId);

    boolean existsByPatientId(Long patientId);

    boolean existsByPatientIdAndRecordDate(Long patientId, java.time.LocalDate recordDate);
}
