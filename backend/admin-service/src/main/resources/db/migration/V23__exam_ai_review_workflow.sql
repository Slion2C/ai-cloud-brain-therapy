ALTER TABLE exam_item ADD COLUMN exam_profile_code VARCHAR(32) NULL;
UPDATE exam_item SET exam_profile_code = CASE
    WHEN name IN ('头颅 CT', '头部 CT') THEN 'HEAD_CT'
    WHEN name = '胸部 CT' THEN 'CHEST_CT'
    WHEN name = '心电图' THEN 'ECG_12LEAD'
    WHEN name = '腹部超声' THEN 'ABDOMINAL_US'
    ELSE NULL END;

CREATE TABLE exam_ai_task (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    doctor_id BIGINT NOT NULL,
    kind VARCHAR(16) NOT NULL,
    profile VARCHAR(32) NOT NULL,
    status VARCHAR(24) NOT NULL,
    parent_id BIGINT NULL,
    confirmed_version INT NOT NULL DEFAULT 0,
    source_hash VARCHAR(64) NOT NULL,
    selections_json LONGTEXT NOT NULL,
    scope_text VARCHAR(2000) NOT NULL,
    clinical_context TEXT NOT NULL,
    result_json LONGTEXT NULL,
    confirmed_json LONGTEXT NULL,
    review_history_json LONGTEXT NOT NULL,
    confirmed_by BIGINT NULL,
    confirmed_at DATETIME(6) NULL,
    adopted_by BIGINT NULL,
    adopted_at DATETIME(6) NULL,
    error_message VARCHAR(1000) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    row_version BIGINT NOT NULL DEFAULT 0,
    INDEX idx_exam_ai_order (order_id, id),
    INDEX idx_exam_ai_parent (parent_id),
    INDEX idx_exam_ai_status (status),
    CONSTRAINT fk_exam_ai_order FOREIGN KEY (order_id) REFERENCES exam_order(id)
);
ALTER TABLE exam_result ADD COLUMN accepted_ai_draft_id BIGINT NULL;
