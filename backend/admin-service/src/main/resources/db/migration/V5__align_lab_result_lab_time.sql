SET @lab_result_lab_time_exists = (
  SELECT COUNT(*)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'lab_result'
    AND column_name = 'lab_time'
);

SET @lab_result_lab_time_sql = IF(
  @lab_result_lab_time_exists = 0,
  'ALTER TABLE lab_result ADD COLUMN lab_time DATETIME(6) AFTER sample_type',
  'SELECT 1'
);

PREPARE lab_result_lab_time_stmt FROM @lab_result_lab_time_sql;
EXECUTE lab_result_lab_time_stmt;
DEALLOCATE PREPARE lab_result_lab_time_stmt;