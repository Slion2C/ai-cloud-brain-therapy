package com.cloudbrain.copilot.repository;
import com.cloudbrain.copilot.domain.CopilotAlert;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
public interface CopilotAlertRepository extends JpaRepository<CopilotAlert,Long> { List<CopilotAlert> findBySessionIdOrderByIdAsc(Long sessionId); Optional<CopilotAlert> findByPublicId(String publicId); long countBySessionIdAndSeverityAndAcknowledgedFalse(Long sessionId,String severity); }
