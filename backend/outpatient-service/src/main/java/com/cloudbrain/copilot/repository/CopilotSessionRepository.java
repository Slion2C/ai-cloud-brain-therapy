package com.cloudbrain.copilot.repository;
import com.cloudbrain.copilot.domain.CopilotSession;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
public interface CopilotSessionRepository extends JpaRepository<CopilotSession,Long> { Optional<CopilotSession> findBySessionId(String sessionId); Optional<CopilotSession> findByRegistrationId(Long registrationId); }
