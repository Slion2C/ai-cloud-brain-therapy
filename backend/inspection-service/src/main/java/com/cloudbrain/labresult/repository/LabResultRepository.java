package com.cloudbrain.labresult.repository;

import com.cloudbrain.labresult.domain.LabResult;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LabResultRepository extends JpaRepository<LabResult, Long> {
    long countByPatientId(Long patientId);
    @EntityGraph(attributePaths={"patient","doctor","department","registration","labOrder","labOrder.labItem"})
    @org.springframework.data.jpa.repository.Query("select r from LabResult r left join r.labOrder o where r.patient.id=:patient and r.createdAt>=:since and (:profile='' or o.labItem.labProfileCode=:profile) and (:related=false or exists (select x.id from LabResult x where x.patient.id=r.patient.id and x.id<>r.id and x.createdAt>=:since and x.labOrder.labItem.id=o.labItem.id)) order by r.createdAt desc,r.id desc")
    org.springframework.data.domain.Page<LabResult> archive(@org.springframework.data.repository.query.Param("patient") Long patient,@org.springframework.data.repository.query.Param("profile") String profile,@org.springframework.data.repository.query.Param("since") java.time.LocalDateTime since,@org.springframework.data.repository.query.Param("related") boolean related,org.springframework.data.domain.Pageable pageable);

    @EntityGraph(attributePaths = {"patient", "doctor", "department", "registration", "labOrder"})
    List<LabResult> findByPatientIdOrderByCreatedAtDesc(Long patientId);

    @EntityGraph(attributePaths = {"patient", "doctor", "department", "registration", "labOrder"})
    Optional<LabResult> findWithDetailById(Long id);

    @EntityGraph(attributePaths = {"patient", "doctor", "department", "registration", "labOrder"})
    Optional<LabResult> findByLabOrderId(Long labOrderId);
}
