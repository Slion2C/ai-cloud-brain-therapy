CREATE TABLE lab_import_batch (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, order_id BIGINT NOT NULL, patient_id BIGINT NOT NULL,
 doctor_id BIGINT NOT NULL, confirmed_by BIGINT NULL, original_name VARCHAR(255) NOT NULL,
 original_file LONGBLOB NOT NULL, file_hash VARCHAR(64) NOT NULL, content_hash VARCHAR(64) NOT NULL,
 source_key VARCHAR(64) NULL, source_version BIGINT NULL, accepted_key VARCHAR(64) NULL,
 status VARCHAR(24) NOT NULL, parsed_json LONGTEXT NOT NULL, audit_json LONGTEXT NOT NULL,
 created_at DATETIME(6) NOT NULL, confirmed_at DATETIME(6) NULL, row_version BIGINT NOT NULL DEFAULT 0,
 UNIQUE KEY uk_lab_import_accepted (accepted_key), INDEX idx_lab_import_order (order_id,id),
 INDEX idx_lab_import_source (source_key,source_version,status),
 CONSTRAINT fk_lab_import_order FOREIGN KEY(order_id) REFERENCES lab_order(id)
);
