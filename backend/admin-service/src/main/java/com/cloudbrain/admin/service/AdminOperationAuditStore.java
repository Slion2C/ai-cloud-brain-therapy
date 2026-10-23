package com.cloudbrain.admin.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public class AdminOperationAuditStore {
    private final JdbcTemplate db;

    public AdminOperationAuditStore(JdbcTemplate db) {
        this.db = db;
    }

    public void record(long operatorId, String module, String targetId, String action,
                       String beforeState, String afterState, String reason) {
        db.update("INSERT INTO admin_operation_audit(operator_id,module,target_id,action,before_state,after_state,reason,created_at) VALUES (?,?,?,?,?,?,?,?)",
                operatorId, module, targetId, action, beforeState, afterState,
                reason == null ? "" : reason, LocalDateTime.now());
    }

    public Optional<AuditEntry> latest(String module, String targetId) {
        return db.query("SELECT action, reason, created_at FROM admin_operation_audit WHERE module=? AND target_id=? ORDER BY id DESC LIMIT 1",
                rs -> rs.next()
                        ? Optional.of(new AuditEntry(rs.getString("action"), rs.getString("reason"),
                        rs.getTimestamp("created_at").toLocalDateTime()))
                        : Optional.empty(), module, targetId);
    }

    public record AuditEntry(String action, String reason, LocalDateTime createdAt) {
    }
}
