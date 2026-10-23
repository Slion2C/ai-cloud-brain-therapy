SET @admin_account_phone_exists = (
  SELECT COUNT(*)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'admin_account'
    AND column_name = 'phone'
);

SET @admin_account_phone_sql = IF(
  @admin_account_phone_exists = 0,
  'ALTER TABLE admin_account ADD COLUMN phone VARCHAR(32)',
  'SELECT 1'
);

PREPARE admin_account_phone_stmt FROM @admin_account_phone_sql;
EXECUTE admin_account_phone_stmt;
DEALLOCATE PREPARE admin_account_phone_stmt;