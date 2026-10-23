package com.cloudbrain.ai.log.repository;

import com.cloudbrain.ai.log.domain.AiCallLog;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiCallLogRepository extends JpaRepository<AiCallLog, Long> {
}
