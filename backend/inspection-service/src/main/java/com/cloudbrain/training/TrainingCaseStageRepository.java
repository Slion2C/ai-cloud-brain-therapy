package com.cloudbrain.training;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface TrainingCaseStageRepository extends JpaRepository<TrainingCaseStage, Long> {
    List<TrainingCaseStage> findByCaseIdOrderByStageNoAsc(Long caseId);
    Optional<TrainingCaseStage> findByCaseIdAndStageNo(Long caseId, int stageNo);
}
