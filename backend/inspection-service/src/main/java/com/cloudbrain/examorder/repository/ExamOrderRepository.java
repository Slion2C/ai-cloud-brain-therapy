package com.cloudbrain.examorder.repository;

import com.cloudbrain.examorder.domain.ExamOrder;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ExamOrderRepository extends JpaRepository<ExamOrder, Long> {
    @EntityGraph(attributePaths={"patient","examItem"})
    @org.springframework.data.jpa.repository.Query("select o from ExamOrder o where o.patient.id=:patientId and o.status='COMPLETED' "
        +"and (:profile='' or o.examItem.examProfileCode=:profile) and o.completedAt>=:since "
        +"and (:relatedOnly=false or exists (select r.id from ExamOrder r where r.patient.id=o.patient.id and r.id<>o.id "
        +"and r.status='COMPLETED' and r.completedAt>=:since and r.examItem.examProfileCode=o.examItem.examProfileCode)) order by o.completedAt desc")
    org.springframework.data.domain.Page<ExamOrder> archive(@org.springframework.data.repository.query.Param("patientId") Long patientId,
        @org.springframework.data.repository.query.Param("profile") String profile,
        @org.springframework.data.repository.query.Param("since") java.time.LocalDateTime since,
        @org.springframework.data.repository.query.Param("relatedOnly") boolean relatedOnly,org.springframework.data.domain.Pageable pageable);
    long countByPatientIdAndStatus(Long patientId,String status);
    Optional<ExamOrder> findFirstByPatientIdAndStatusOrderByCompletedAtDesc(Long patientId,String status);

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
