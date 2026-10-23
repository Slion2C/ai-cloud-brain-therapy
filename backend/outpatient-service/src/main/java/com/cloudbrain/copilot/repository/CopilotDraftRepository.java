package com.cloudbrain.copilot.repository;
import com.cloudbrain.copilot.domain.CopilotDraft;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
public interface CopilotDraftRepository extends JpaRepository<CopilotDraft,Long> { Optional<CopilotDraft> findTopBySessionIdOrderByVersionDesc(Long sessionId); Optional<CopilotDraft> findByPublicId(String publicId); }
