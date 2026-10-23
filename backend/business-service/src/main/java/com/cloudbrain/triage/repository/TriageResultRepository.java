package com.cloudbrain.triage.repository;

import com.cloudbrain.triage.domain.TriageResult;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TriageResultRepository extends JpaRepository<TriageResult, Long> {

    Optional<TriageResult> findTopByPatientIdAndStatusOrderByCreatedAtDesc(Long patientId, String status);

    List<TriageResult> findByPatientIdOrderByCreatedAtDesc(Long patientId);
}