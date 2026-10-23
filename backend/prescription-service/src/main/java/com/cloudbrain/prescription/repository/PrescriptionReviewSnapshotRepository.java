package com.cloudbrain.prescription.repository;

import com.cloudbrain.prescription.domain.PrescriptionReviewSnapshot;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PrescriptionReviewSnapshotRepository extends JpaRepository<PrescriptionReviewSnapshot, Long> {

    @EntityGraph(attributePaths = {"prescription", "prescription.items", "prescription.patient", "prescription.doctor", "prescription.department", "prescription.registration"})
    Optional<PrescriptionReviewSnapshot> findByPrescriptionIdAndStage(Long prescriptionId, String stage);

    @EntityGraph(attributePaths = {"prescription", "prescription.items", "prescription.patient", "prescription.doctor", "prescription.department", "prescription.registration"})
    Optional<PrescriptionReviewSnapshot> findWithPrescriptionById(Long id);
}
