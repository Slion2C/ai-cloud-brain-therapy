CREATE TABLE exam_archive_metadata (
    order_id BIGINT NOT NULL PRIMARY KEY,
    data_json LONGTEXT NOT NULL,
    revision BIGINT NOT NULL DEFAULT 0,
    confirmed_by BIGINT NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    row_version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_archive_metadata_order FOREIGN KEY (order_id) REFERENCES exam_order(id)
);

CREATE TABLE exam_comparison_task (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    previous_order_id BIGINT NOT NULL,
    current_order_id BIGINT NOT NULL,
    doctor_id BIGINT NOT NULL,
    profile VARCHAR(32) NOT NULL,
    status VARCHAR(24) NOT NULL,
    phase VARCHAR(100) NOT NULL,
    revision INT NOT NULL DEFAULT 0,
    fingerprint VARCHAR(64) NOT NULL,
    input_json LONGTEXT NOT NULL,
    context_json LONGTEXT NOT NULL,
    result_json LONGTEXT NULL,
    confirmed_json LONGTEXT NULL,
    audit_json LONGTEXT NOT NULL,
    error_message VARCHAR(1000) NULL,
    confirmed_by BIGINT NULL,
    confirmed_at DATETIME(6) NULL,
    applied_by BIGINT NULL,
    applied_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    row_version BIGINT NOT NULL DEFAULT 0,
    INDEX idx_comparison_current (current_order_id,id),
    INDEX idx_comparison_previous (previous_order_id),
    INDEX idx_comparison_status (status),
    CONSTRAINT fk_comparison_previous FOREIGN KEY(previous_order_id) REFERENCES exam_order(id),
    CONSTRAINT fk_comparison_current FOREIGN KEY(current_order_id) REFERENCES exam_order(id)
);
ALTER TABLE exam_result ADD COLUMN accepted_comparison_id BIGINT NULL;
CREATE INDEX idx_exam_order_patient_completed ON exam_order(patient_id,status,completed_at);
