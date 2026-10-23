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
    boolean existsByCaseCode(String caseCode);
}
