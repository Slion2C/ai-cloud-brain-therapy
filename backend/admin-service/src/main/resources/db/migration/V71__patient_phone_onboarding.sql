-- Existing patients keep their current experience. Only newly verified phone accounts
-- are explicitly marked incomplete by auth-service until their profile is saved.
ALTER TABLE patient
  ADD COLUMN profile_completed BIT(1) NOT NULL DEFAULT b'1';

-- The nullable owner permits a transaction to reserve and lock the phone before
-- creating its patient. The unique owner also limits a patient to one login phone.
CREATE TABLE patient_phone_binding (
  phone VARCHAR(11) NOT NULL,
  patient_id BIGINT NULL,
  PRIMARY KEY (phone),
  UNIQUE KEY uk_patient_phone_binding_patient (patient_id),
  CONSTRAINT fk_patient_phone_binding_patient FOREIGN KEY (patient_id) REFERENCES patient (id)
);

-- Ambiguous historical phone groups remain untouched and cannot use phone login.
INSERT INTO patient_phone_binding (phone, patient_id)
SELECT phone, MIN(id)
FROM patient
WHERE phone REGEXP '^1[0-9]{10}$'
GROUP BY phone
HAVING COUNT(*) = 1;
