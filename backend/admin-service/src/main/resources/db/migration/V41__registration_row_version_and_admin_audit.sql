SET @schema_name = DATABASE();
SET @row_version_sql = (
    SELECT IF(
        EXISTS (SELECT 1 FROM information_schema.columns
                WHERE table_schema = @schema_name AND table_name = 'registration' AND column_name = 'row_version'),
        'SELECT 1',
        'ALTER TABLE registration ADD COLUMN row_version BIGINT NOT NULL DEFAULT 0'
    )
);
PREPARE row_version_stmt FROM @row_version_sql;
EXECUTE row_version_stmt;
DEALLOCATE PREPARE row_version_stmt;

CREATE TABLE IF NOT EXISTS admin_operation_audit (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    operator_id BIGINT NOT NULL,
    module VARCHAR(64) NOT NULL,
    target_id VARCHAR(128) NOT NULL,
    action VARCHAR(64) NOT NULL,
    before_state VARCHAR(128) NULL,
    after_state VARCHAR(128) NULL,
    reason VARCHAR(1000) NULL,
    created_at DATETIME(6) NOT NULL,
    INDEX idx_admin_operation_audit_target (module, target_id),
    INDEX idx_admin_operation_audit_created (created_at)
);
