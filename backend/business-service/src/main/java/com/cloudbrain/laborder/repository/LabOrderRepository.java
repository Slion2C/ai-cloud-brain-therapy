package com.cloudbrain.laborder.repository;

import com.cloudbrain.laborder.domain.LabOrder;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LabOrderRepository extends JpaRepository<LabOrder, Long> {

    Optional<LabOrder> findByOrderNo(String orderNo);

    @EntityGraph(attributePaths = {"patient", "doctor", "department", "registration", "labItem"})
    Optional<LabOrder> findWithDetailById(Long id);

    List<LabOrder> findByPatientIdOrderByCreatedAtDesc(Long patientId);

    @EntityGraph(attributePaths = {"patient", "doctor", "department", "registration", "labItem"})
    List<LabOrder> findByDoctorIdOrderByCreatedAtDesc(Long doctorId);

    @EntityGraph(attributePaths = {"patient", "doctor", "department", "registration", "labItem"})
    List<LabOrder> findAllByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = {"patient", "doctor", "department", "registration", "labItem"})
    List<LabOrder> findByStatusInOrderByCreatedAtDesc(List<String> statuses);

    @EntityGraph(attributePaths = {"patient", "doctor", "department", "registration", "labItem"})
    List<LabOrder> findByStatusOrderByCreatedAtDesc(String status);

    boolean existsByRegistrationIdAndLabItemIdAndStatusNot(Long registrationId, Long labItemId, String status);
}
