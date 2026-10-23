package com.cloudbrain.training;

import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TrainingLearningRevisionRepository extends JpaRepository<TrainingLearningRevision,Long> {
    List<TrainingLearningRevision> findByAttemptIdOrderByIdAsc(Long attemptId);
    Optional<TrainingLearningRevision> findByAttemptIdAndDraftToken(Long attemptId,String draftToken);
    Optional<TrainingLearningRevision> findByIdAndAttemptId(Long id,Long attemptId);
}
