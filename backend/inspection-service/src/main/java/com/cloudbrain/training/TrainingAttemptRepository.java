package com.cloudbrain.training;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface TrainingAttemptRepository extends JpaRepository<TrainingAttempt, Long> {
    Optional<TrainingAttempt> findByCaseIdAndStudentId(Long caseId, Long studentId);
    List<TrainingAttempt> findByCaseId(Long caseId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from TrainingAttempt a where a.caseId=:caseId and a.studentId=:studentId")
    Optional<TrainingAttempt> lock(@Param("caseId") Long caseId, @Param("studentId") Long studentId);
    List<TrainingAttempt> findByStudentId(Long studentId);
}
