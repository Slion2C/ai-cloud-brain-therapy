package com.cloudbrain.laborder.repository;

import com.cloudbrain.laborder.domain.LabOrder;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LabOrderRepository extends JpaRepository<LabOrder, Long> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select o from LabOrder o where o.id=:id")
    Optional<LabOrder> lock(@org.springframework.data.repository.query.Param("id") Long id);

    @org.springframework.data.jpa.repository.Query(value="select o from LabOrder o left join fetch o.patient left join fetch o.doctor left join fetch o.department left join fetch o.registration left join fetch o.labItem where (:status='ALL' or o.status=:status) and (o.patient.name like concat('%',:q,'%') or o.orderNo like concat('%',:q,'%') or o.labItem.name like concat('%',:q,'%')) order by o.createdAt desc,o.id desc", countQuery="select count(o) from LabOrder o where (:status='ALL' or o.status=:status) and (o.patient.name like concat('%',:q,'%') or o.orderNo like concat('%',:q,'%') or o.labItem.name like concat('%',:q,'%'))")
    org.springframework.data.domain.Page<LabOrder> workbench(@org.springframework.data.repository.query.Param("status") String status,@org.springframework.data.repository.query.Param("q") String q,org.springframework.data.domain.Pageable pageable);
    @org.springframework.data.jpa.repository.Query("select o.status,count(o) from LabOrder o where (o.patient.name like concat('%',:q,'%') or o.orderNo like concat('%',:q,'%') or o.labItem.name like concat('%',:q,'%')) group by o.status")
    List<Object[]> counts(@org.springframework.data.repository.query.Param("q") String q);

    Optional<LabOrder> findByOrderNo(String orderNo);

    @org.springframework.data.jpa.repository.Query("select o from LabOrder o left join fetch o.patient left join fetch o.doctor left join fetch o.department left join fetch o.registration left join fetch o.labItem where o.id=:id")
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
