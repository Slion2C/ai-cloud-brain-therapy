-- Manual rollback helper for V17__drop_patient_remember_password.sql.
-- This script is not executed by Flyway automatically.
-- Use only after restoring or confirming that the legacy remember-password table is required.

CREATE TABLE IF NOT EXISTS patient_remember_password (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    patient_id BIGINT NOT NULL,
    username VARCHAR(64) NOT NULL,
    encrypted_password VARCHAR(512) NULL,
    remember_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    UNIQUE KEY uk_patient_remember_password_patient (patient_id),
    UNIQUE KEY uk_patient_remember_password_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
