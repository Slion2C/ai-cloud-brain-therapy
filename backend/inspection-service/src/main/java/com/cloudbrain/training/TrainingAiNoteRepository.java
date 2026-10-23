package com.cloudbrain.training;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface TrainingAiNoteRepository extends JpaRepository<TrainingAiNote, Long> {
    long deleteByCaseId(Long caseId);
    List<TrainingAiNote> findByAttemptIdAndStageNoOrderByIdAsc(Long attemptId, int stageNo);
    List<TrainingAiNote> findByAttemptIdOrderByIdAsc(Long attemptId);
}
