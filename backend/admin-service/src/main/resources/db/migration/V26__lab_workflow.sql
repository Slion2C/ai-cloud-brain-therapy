ALTER TABLE lab_item ADD COLUMN lab_profile_code VARCHAR(32) NULL;
UPDATE lab_item SET lab_profile_code=CASE name WHEN '血常规' THEN 'CBC' WHEN '尿常规' THEN 'URINALYSIS' WHEN '肝功能' THEN 'LIVER_FUNCTION' WHEN '肾功能' THEN 'RENAL_FUNCTION' WHEN '血糖' THEN 'GLUCOSE' END;
CREATE TABLE lab_workspace (
 order_id BIGINT PRIMARY KEY, data_json LONGTEXT NOT NULL, revision INT NOT NULL DEFAULT 0,
 confirmed BIT NOT NULL DEFAULT 0, confirmed_by BIGINT NULL, updated_at DATETIME(6) NOT NULL,
 row_version BIGINT NOT NULL DEFAULT 0,
 CONSTRAINT fk_lab_workspace_order FOREIGN KEY(order_id) REFERENCES lab_order(id)
);
CREATE TABLE lab_attachment (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, order_id BIGINT NOT NULL, patient_id BIGINT NOT NULL, doctor_id BIGINT NOT NULL,
 original_name VARCHAR(255) NOT NULL, mime_type VARCHAR(100) NOT NULL, size_bytes BIGINT NOT NULL,
 bucket_name VARCHAR(100) NOT NULL, object_key VARCHAR(600) NOT NULL, staging_key VARCHAR(600) NOT NULL,
 status VARCHAR(24) NOT NULL, created_at DATETIME(6) NOT NULL,
 INDEX idx_lab_attachment_order(order_id,status),
 CONSTRAINT fk_lab_attachment_order FOREIGN KEY(order_id) REFERENCES lab_order(id)
);
CREATE TABLE lab_ai_task (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, order_id BIGINT NOT NULL, previous_order_id BIGINT NULL, doctor_id BIGINT NOT NULL,
 kind VARCHAR(24) NOT NULL, status VARCHAR(24) NOT NULL, phase VARCHAR(120) NOT NULL, revision INT NOT NULL DEFAULT 0,
 fingerprint VARCHAR(64) NOT NULL, input_json LONGTEXT NOT NULL, result_json LONGTEXT NULL, confirmed_json LONGTEXT NULL,
 audit_json LONGTEXT NOT NULL, error_message VARCHAR(1000) NULL, created_at DATETIME(6) NOT NULL,
 row_version BIGINT NOT NULL DEFAULT 0, INDEX idx_lab_task_order(order_id,id), INDEX idx_lab_task_previous(previous_order_id),
 CONSTRAINT fk_lab_task_order FOREIGN KEY(order_id) REFERENCES lab_order(id),
 CONSTRAINT fk_lab_task_previous FOREIGN KEY(previous_order_id) REFERENCES lab_order(id)
);
ALTER TABLE lab_result ADD COLUMN snapshot_json LONGTEXT NULL,
 ADD COLUMN accepted_draft_id BIGINT NULL, ADD COLUMN accepted_comparison_id BIGINT NULL;
CREATE INDEX idx_lab_order_patient_completed ON lab_order(patient_id,status,completed_at);
