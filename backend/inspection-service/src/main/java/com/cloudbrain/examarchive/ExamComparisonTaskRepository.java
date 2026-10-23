package com.cloudbrain.examarchive;

import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface ExamComparisonTaskRepository extends JpaRepository<ExamComparisonTask,Long>{
    List<ExamComparisonTask> findByCurrentOrderIdOrderByIdDesc(Long id);
    List<ExamComparisonTask> findByStatusIn(List<String> status);
    @Query("select t from ExamComparisonTask t where t.previousOrderId=:id or t.currentOrderId=:id")
    List<ExamComparisonTask> involving(@Param("id") Long id);
    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from ExamComparisonTask t where t.id=:id")
    Optional<ExamComparisonTask> lock(@Param("id") Long id);
}
