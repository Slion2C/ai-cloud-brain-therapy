package com.cloudbrain.examlesion;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
public interface LesionSessionRepository extends JpaRepository<LesionSession,Long> {
    Optional<LesionSession> findByAnalysisTaskId(Long taskId);
    List<LesionSession> findByStatusIn(List<String> statuses);
}
