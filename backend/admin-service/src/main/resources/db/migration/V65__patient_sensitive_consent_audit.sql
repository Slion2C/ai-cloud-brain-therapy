-- Keep the separately checked sensitive-data consent auditable.  This is a new
-- migration so installations that already applied V64 do not get a checksum change.
ALTER TABLE patient
  ADD COLUMN sensitive_data_policy_version VARCHAR(64) NULL,
  ADD COLUMN sensitive_data_consent_at DATETIME(6) NULL;
