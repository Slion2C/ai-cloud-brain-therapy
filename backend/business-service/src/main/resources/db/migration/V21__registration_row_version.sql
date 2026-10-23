SET @schema_name = DATABASE();
SET @row_version_sql = (
    SELECT IF(
        EXISTS (SELECT 1 FROM information_schema.columns
                WHERE table_schema = @schema_name AND table_name = 'registration' AND column_name = 'row_version'),
        'SELECT 1',
        'ALTER TABLE registration ADD COLUMN row_version BIGINT NOT NULL DEFAULT 0'
    )
);
PREPARE row_version_stmt FROM @row_version_sql;
EXECUTE row_version_stmt;
DEALLOCATE PREPARE row_version_stmt;
