UPDATE patient_remember_password
SET encrypted_password = '',
    remember_enabled = FALSE,
    updated_at = CURRENT_TIMESTAMP(6)
WHERE remember_enabled = TRUE
   OR encrypted_password IS NOT NULL;
