package com.cloudbrain.triage.repository;

import com.cloudbrain.triage.domain.TriageSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TriageSessionRepository extends JpaRepository<TriageSession, Long> {

    Optional<TriageSession> findBySessionId(String sessionId);
}
