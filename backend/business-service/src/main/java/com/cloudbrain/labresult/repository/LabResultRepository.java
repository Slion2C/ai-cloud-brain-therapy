package com.cloudbrain.labresult.repository;

import com.cloudbrain.labresult.domain.LabResult;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LabResultRepository extends JpaRepository<LabResult, Long> {

    @EntityGraph(attributePaths = {"patient", "doctor", "department", "registration", "labOrder"})
    List<LabResult> findByPatientIdOrderByCreatedAtDesc(Long patientId);

    @EntityGraph(attributePaths = {"patient", "doctor", "department", "registration", "labOrder"})
    Optional<LabResult> findWithDetailById(Long id);

    @EntityGraph(attributePaths = {"patient", "doctor", "department", "registration", "labOrder"})
    Optional<LabResult> findByLabOrderId(Long labOrderId);
}
