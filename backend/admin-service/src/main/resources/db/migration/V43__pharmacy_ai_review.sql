ALTER TABLE prescription
    ADD COLUMN review_interactions_json LONGTEXT NULL,
    ADD COLUMN review_allergy_risks_json LONGTEXT NULL,
    ADD COLUMN review_model_used BOOLEAN NULL,
    ADD COLUMN review_mock_used BOOLEAN NULL;

CREATE TABLE pharmacy_review_snapshot (
    id BIGINT NOT NULL AUTO_INCREMENT,
    prescription_id BIGINT NOT NULL,
    stage VARCHAR(32) NOT NULL,
    source_type VARCHAR(32) NOT NULL,
    risk_level VARCHAR(32) NULL,
    review_result TEXT NULL,
    review_suggestion TEXT NULL,
    interactions_json LONGTEXT NULL,
    allergy_risks_json LONGTEXT NULL,
    rule_findings_json LONGTEXT NOT NULL,
    input_snapshot_json LONGTEXT NOT NULL,
    status VARCHAR(24) NOT NULL,
    hard_blocked BOOLEAN NOT NULL DEFAULT FALSE,
    acknowledged BOOLEAN NOT NULL DEFAULT FALSE,
    acknowledged_by BIGINT NULL,
    acknowledged_at DATETIME(6) NULL,
    review_note TEXT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    row_version BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_pharmacy_review_stage (prescription_id, stage),
    KEY idx_pharmacy_review_prescription (prescription_id),
    KEY idx_pharmacy_review_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

ALTER TABLE pharmacy_transaction
    ADD COLUMN review_snapshot_id BIGINT NULL,
    ADD KEY idx_pharmacy_transaction_review (review_snapshot_id);
