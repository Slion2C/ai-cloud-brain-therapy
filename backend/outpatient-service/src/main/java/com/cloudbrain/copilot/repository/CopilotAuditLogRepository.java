package com.cloudbrain.copilot.repository;

import com.cloudbrain.copilot.domain.CopilotAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CopilotAuditLogRepository extends JpaRepository<CopilotAuditLog, Long> {
}
