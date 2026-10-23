package com.cloudbrain.examai;

import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.*;

public interface ExamAiTaskRepository extends JpaRepository<ExamAiTask, Long> {
    @Query("select t.orderId from ExamAiTask t where t.id=:id")
    Long orderId(@Param("id") Long id);
    List<ExamAiTask> findByOrderIdOrderByIdDesc(Long orderId);
    List<ExamAiTask> findByParentId(Long parentId);
    List<ExamAiTask> findByStatusIn(List<String> statuses);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from ExamAiTask t where t.id=:id")
    Optional<ExamAiTask> lock(@Param("id") Long id);
}
