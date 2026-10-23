-- Versioned registration consent audit. Existing accounts remain nullable and require
-- renewed consent before any future sensitive-purpose expansion.
ALTER TABLE patient
  ADD COLUMN privacy_policy_version VARCHAR(64) NULL,
  ADD COLUMN privacy_consent_at DATETIME(6) NULL;
