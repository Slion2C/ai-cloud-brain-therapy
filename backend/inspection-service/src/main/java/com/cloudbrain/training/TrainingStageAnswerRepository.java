package com.cloudbrain.training;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface TrainingStageAnswerRepository extends JpaRepository<TrainingStageAnswer, Long> {
    List<TrainingStageAnswer> findByAttemptIdOrderByStageNoAsc(Long attemptId);
    Optional<TrainingStageAnswer> findByAttemptIdAndStageNo(Long attemptId, int stageNo);
}
