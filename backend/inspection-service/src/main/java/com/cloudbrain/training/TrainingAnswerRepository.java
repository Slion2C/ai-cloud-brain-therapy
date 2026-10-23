package com.cloudbrain.training;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface TrainingAnswerRepository extends JpaRepository<TrainingAnswer, Long> {
    List<TrainingAnswer> findByAttemptIdOrderByFindingIndexAsc(Long attemptId);
    Optional<TrainingAnswer> findByAttemptIdAndFindingIndex(Long attemptId, int findingIndex);
}
