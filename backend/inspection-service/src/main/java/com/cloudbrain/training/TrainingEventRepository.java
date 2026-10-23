package com.cloudbrain.training;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDateTime;
import java.util.List;

public interface TrainingEventRepository extends JpaRepository<TrainingEvent, Long> {
    List<TrainingEvent> findByAttemptIdAndEventType(Long attemptId, String eventType);
    List<TrainingEvent> findByEventType(String eventType);
    long countByAttemptIdAndEventType(Long attemptId, String eventType);
    long countByStudentIdAndEventTypeAndCreatedAtAfter(Long studentId, String eventType, LocalDateTime after);
    long countByEventTypeAndCreatedAtAfter(String eventType, LocalDateTime after);
}
