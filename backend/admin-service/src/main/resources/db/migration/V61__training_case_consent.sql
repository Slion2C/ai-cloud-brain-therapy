-- 患者授权后发布真实脱敏实训案例。
-- 来源定位字段只供授权服务使用，不进入学生端案例 DTO、通知或公开数据。

ALTER TABLE training_case
  ADD COLUMN content_revision INT NOT NULL DEFAULT 1,
  ADD COLUMN row_version BIGINT NOT NULL DEFAULT 0,
  ADD COLUMN consent_patient_id BIGINT NULL,
  ADD COLUMN consent_registration_id BIGINT NULL,
  ADD COLUMN consent_source_order_id BIGINT NULL,
  ADD COLUMN consent_source_task_id BIGINT NULL;

CREATE INDEX idx_training_case_consent_patient
  ON training_case (consent_patient_id, status);

CREATE TABLE training_case_consent_request (
  id BIGINT NOT NULL AUTO_INCREMENT,
  case_id BIGINT NOT NULL,
  case_revision INT NOT NULL,
  content_hash VARCHAR(64) NOT NULL,
  patient_id BIGINT NOT NULL,
  source_registration_id BIGINT NULL,
  source_order_id BIGINT NULL,
  source_task_id BIGINT NULL,
  scopes_json VARCHAR(256) NOT NULL,
  granted_scopes_json VARCHAR(256) NOT NULL DEFAULT '[]',
  terms_version VARCHAR(32) NOT NULL,
  terms_hash VARCHAR(64) NOT NULL,
  row_version BIGINT NOT NULL DEFAULT 0,
  status VARCHAR(16) NOT NULL,
  requested_by BIGINT NOT NULL,
  requested_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  expires_at DATETIME(6) NOT NULL,
  decided_at DATETIME(6) NULL,
  withdrawn_at DATETIME(6) NULL,
  decision_reason VARCHAR(500) NULL,
  PRIMARY KEY (id),
  KEY idx_training_consent_patient (patient_id, status, requested_at),
  KEY idx_training_consent_case (case_id, case_revision, status),
  CONSTRAINT fk_training_consent_case FOREIGN KEY (case_id) REFERENCES training_case(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='真实脱敏实训案例患者授权记录';

-- Existing real cases have no version-bound patient authorization. Recreate them as drafts before requesting consent.
UPDATE training_case SET status='RETIRED' WHERE provenance_type='AUTHORIZED_DEIDENTIFIED' AND status='PUBLISHED';

