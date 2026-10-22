package com.cloudbrain.training;

import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface TrainingCaseRepository extends JpaRepository<TrainingCase, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from TrainingCase c where c.id=:id")
    Optional<TrainingCase> lock(@Param("id") Long id);
    List<TrainingCase> findByStatusOrderBySortOrderAscIdAsc(String status);
    List<TrainingCase> findAllByOrderBySortOrderAscIdAsc();
    /** List header only. Avoids loading stage text and privacy scans. */
    @Query("select c.id as id, c.caseCode as caseCode, c.title as title from TrainingCase c where c.status = 'DRAFT' and c.createdBy = :ownerId order by c.id desc")
    List<TrainingDraftSummary> findDraftSummaries(@Param("ownerId") Long ownerId);
    boolean existsByCaseCode(String caseCode);
}
