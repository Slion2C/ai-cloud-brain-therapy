package com.cloudbrain.attachment.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/** Best-effort access trail for sensitive exam attachments. */
@Component
public class AttachmentAccessAuditStore {
    private final JdbcTemplate db;
    public AttachmentAccessAuditStore(JdbcTemplate db) { this.db = db; }
    public void record(Long operatorId, String action, Long targetId, Long patientId, String source) {
        try {
            db.update("INSERT INTO admin_operation_audit(operator_id,module,target_id,action,before_state,after_state,reason,created_at) VALUES (?,?,?,?,?,?,?,?)",
                    operatorId == null ? 0L : operatorId, "attachment-access", String.valueOf(targetId == null ? "" : targetId),
                    action, null, null, "patientId=" + (patientId == null ? "" : patientId) + ";source=" + (source == null ? "" : source), LocalDateTime.now());
        } catch (RuntimeException ignored) { }
    }
}
