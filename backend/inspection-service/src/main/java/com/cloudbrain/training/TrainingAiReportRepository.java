package com.cloudbrain.training;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Collection;

public interface TrainingAiReportRepository extends JpaRepository<TrainingAiReport, Long> {
    Optional<TrainingAiReport> findFirstByStudentIdOrderByIdDesc(Long studentId);
    long countByStudentIdAndCreatedAtAfter(Long studentId, LocalDateTime after);
    long deleteByStudentIdIn(Collection<Long> studentIds);
}
