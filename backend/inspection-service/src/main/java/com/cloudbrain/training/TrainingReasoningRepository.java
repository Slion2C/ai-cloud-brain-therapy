package com.cloudbrain.training;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TrainingReasoningRepository extends JpaRepository<TrainingReasoningRecord,Long> {
    Optional<TrainingReasoningRecord> findByAttemptIdAndStageNo(Long attemptId,int stageNo);
}
