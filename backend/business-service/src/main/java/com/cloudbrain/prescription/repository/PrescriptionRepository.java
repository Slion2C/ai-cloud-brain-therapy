package com.cloudbrain.prescription.repository;

import com.cloudbrain.prescription.domain.Prescription;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PrescriptionRepository extends JpaRepository<Prescription, Long> {

    boolean existsByPatientId(Long patientId);

    @EntityGraph(attributePaths = {"items", "doctor", "department"})
    List<Prescription> findByPatientIdOrderByCreatedAtDesc(Long patientId);

    @EntityGraph(attributePaths = {"items", "doctor", "department", "patient"})
    Optional<Prescription> findWithItemsById(Long id);

    @EntityGraph(attributePaths = {"items", "doctor", "department"})
    List<Prescription> findTop2ByPatientIdOrderByCreatedAtDesc(Long patientId);

    @EntityGraph(attributePaths = {"items", "doctor", "department", "patient"})
    Optional<Prescription> findByIdAndDoctorId(Long id, Long doctorId);

    @EntityGraph(attributePaths = {"items", "doctor", "department", "patient"})
    Optional<Prescription> findTopByRegistrationIdOrderByCreatedAtDesc(Long registrationId);

    boolean existsByRegistrationId(Long registrationId);

    @EntityGraph(attributePaths = {"items", "doctor", "department", "patient", "registration"})
    List<Prescription> findByStatusOrderByCreatedAtDesc(String status);

    @EntityGraph(attributePaths = {"items", "doctor", "department", "patient", "registration"})
    List<Prescription> findByStatusAndPrescriptionNoContainingIgnoreCaseOrderByCreatedAtDesc(String status, String prescriptionNo);

    @EntityGraph(attributePaths = {"items", "doctor", "department", "patient", "registration"})
    List<Prescription> findByStatusAndPatientNameContainingIgnoreCaseOrderByCreatedAtDesc(String status, String patientName);

    @EntityGraph(attributePaths = {"items", "doctor", "department", "patient", "registration"})
    List<Prescription> findByStatusAndRegistrationRegistrationNoContainingIgnoreCaseOrderByCreatedAtDesc(String status, String registrationNo);
}
