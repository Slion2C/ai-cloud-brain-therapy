ALTER TABLE medical_device_usage_record
  ADD COLUMN source VARCHAR(32) NOT NULL DEFAULT 'LEGACY',
  ADD COLUMN doctor_id BIGINT NULL,
  ADD COLUMN operator_account_id BIGINT NULL,
  ADD COLUMN operator_name VARCHAR(100) NULL,
  ADD COLUMN completed_by_account_id BIGINT NULL,
  ADD COLUMN completed_by_name VARCHAR(100) NULL,
  ADD COLUMN completed_at DATETIME(6) NULL,
  ADD COLUMN verified_order_id BIGINT GENERATED ALWAYS AS
    (CASE WHEN source = 'DOCTOR_WORKFLOW' THEN exam_order_id ELSE NULL END) STORED,
  ADD UNIQUE KEY uk_device_usage_verified_order (verified_order_id),
  ADD INDEX idx_device_usage_active (device_id, source, result_status);

-- Keep the known initialization fixture visible, but exclude it from real usage statistics.
UPDATE medical_device_usage_record
SET source = 'DEMO'
WHERE exam_order_no = 'EXO202606240001'
  AND patient_name = 'Demo Patient' AND doctor_name = 'Demo Doctor';
