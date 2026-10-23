package com.cloudbrain.triage.repository;

import com.cloudbrain.triage.domain.TriageMessage;
import com.cloudbrain.triage.domain.TriageSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TriageMessageRepository extends JpaRepository<TriageMessage, Long> {

    List<TriageMessage> findBySessionOrderByCreatedAtAscIdAsc(TriageSession session);
}
