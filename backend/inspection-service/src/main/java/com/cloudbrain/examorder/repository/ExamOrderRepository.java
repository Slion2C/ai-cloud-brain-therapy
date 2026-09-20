package com.cloudbrain.examorder.repository;

import com.cloudbrain.examorder.domain.ExamOrder;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ExamOrderRepository extends JpaRepository<ExamOrder, Long> {

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select o from ExamOrder o where o.id = :id")
    Optional<ExamOrder> lock(@org.springframework.data.repository.query.Param("id") Long id);

    Optional<ExamOrder> findByOrderNo(String orderNo);

    @EntityGraph(attributePaths = {"patient", "doctor", "department", "registration", "examItem"})
    Optional<ExamOrder> findWithDetailById(Long id);

    List<ExamOrder> findByPatientIdOrderByCreatedAtDesc(Long patientId);

    @EntityGraph(attributePaths = {"patient", "doctor", "department", "registration", "examItem"})
    List<ExamOrder> findByDoctorIdOrderByCreatedAtDesc(Long doctorId);

    @EntityGraph(attributePaths = {"patient", "doctor", "department", "registration", "examItem"})
    List<ExamOrder> findAllByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = {"patient", "doctor", "department", "registration", "examItem"})
    List<ExamOrder> findByStatusInOrderByCreatedAtDesc(List<String> statuses);

    @EntityGraph(attributePaths = {"patient", "doctor", "department", "registration", "examItem"})
    List<ExamOrder> findByStatusOrderByCreatedAtDesc(String status);

    boolean existsByRegistrationIdAndExamItemIdAndStatusNot(Long registrationId, Long examItemId, String status);
}
