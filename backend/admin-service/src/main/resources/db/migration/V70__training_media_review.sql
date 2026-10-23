-- Keep this separate for installations that already applied V69 before the
-- explicit media review acknowledgement was added. MySQL 8.0 does not
-- support ADD COLUMN IF NOT EXISTS on every supported minor release, so use
-- information_schema checks and prepared statements for repeat-safe DDL.
SET @training_schema = DATABASE();
SET @media_review_by_exists = (
  SELECT COUNT(*) FROM information_schema.columns
  WHERE table_schema=@training_schema AND table_name='training_case'
    AND column_name='media_review_confirmed_by'
);
SET @media_review_by_sql = IF(@media_review_by_exists=0,
  'ALTER TABLE training_case ADD COLUMN media_review_confirmed_by BIGINT NULL',
  'SELECT 1');
PREPARE media_review_by_stmt FROM @media_review_by_sql;
EXECUTE media_review_by_stmt;
DEALLOCATE PREPARE media_review_by_stmt;

SET @media_review_at_exists = (
  SELECT COUNT(*) FROM information_schema.columns
  WHERE table_schema=@training_schema AND table_name='training_case'
    AND column_name='media_review_confirmed_at'
);
SET @media_review_at_sql = IF(@media_review_at_exists=0,
  'ALTER TABLE training_case ADD COLUMN media_review_confirmed_at DATETIME(6) NULL',
  'SELECT 1');
PREPARE media_review_at_stmt FROM @media_review_at_sql;
EXECUTE media_review_at_stmt;
DEALLOCATE PREPARE media_review_at_stmt;

ALTER TABLE training_case
  ADD COLUMN capture_job_id BIGINT NULL,
  ADD COLUMN deidentify_report_json LONGTEXT NULL;
