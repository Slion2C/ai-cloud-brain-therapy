-- Existing manually created accounts retain password login. Phone-first accounts
-- contain a random unusable password until their owner explicitly sets one.
ALTER TABLE patient
  ADD COLUMN password_login_enabled BIT(1) NOT NULL DEFAULT b'1';

UPDATE patient
SET password_login_enabled = b'0'
WHERE username REGEXP '^p_[0-9a-f]{32}$'
  AND privacy_policy_version = 'privacy-v1'
  AND privacy_consent_at IS NOT NULL
  AND EXISTS (
    SELECT 1 FROM patient_phone_binding binding
    WHERE binding.patient_id = patient.id AND BINARY binding.phone = BINARY patient.phone
  );
