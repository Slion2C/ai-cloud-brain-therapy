SET @column_exists = (
  SELECT COUNT(*)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'doctor_schedule'
    AND column_name = 'shift_type'
);
SET @ddl = IF(@column_exists = 0,
  'ALTER TABLE doctor_schedule ADD COLUMN shift_type VARCHAR(20) NULL AFTER schedule_date',
  'SELECT 1'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @column_exists = (
  SELECT COUNT(*)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'doctor_schedule'
    AND column_name = 'start_time'
);
SET @ddl = IF(@column_exists = 0,
  'ALTER TABLE doctor_schedule ADD COLUMN start_time TIME NULL AFTER time_slot',
  'SELECT 1'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @column_exists = (
  SELECT COUNT(*)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'doctor_schedule'
    AND column_name = 'end_time'
);
SET @ddl = IF(@column_exists = 0,
  'ALTER TABLE doctor_schedule ADD COLUMN end_time TIME NULL AFTER start_time',
  'SELECT 1'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @column_exists = (
  SELECT COUNT(*)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'doctor_schedule'
    AND column_name = 'max_visit_count'
);
SET @ddl = IF(@column_exists = 0,
  'ALTER TABLE doctor_schedule ADD COLUMN max_visit_count INT NULL AFTER end_time',
  'SELECT 1'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @column_exists = (
  SELECT COUNT(*)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'doctor_schedule'
    AND column_name = 'left_visit_count'
);
SET @ddl = IF(@column_exists = 0,
  'ALTER TABLE doctor_schedule ADD COLUMN left_visit_count INT NULL AFTER max_visit_count',
  'SELECT 1'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @column_exists = (
  SELECT COUNT(*)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'doctor_schedule'
    AND column_name = 'status'
);
SET @ddl = IF(@column_exists = 0,
  'ALTER TABLE doctor_schedule ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT ''OPEN'' AFTER left_visit_count',
  'SELECT 1'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

UPDATE doctor_schedule
SET
  start_time = CASE
    WHEN time_slot LIKE '%-%' THEN STR_TO_DATE(
      CASE
        WHEN TRIM(SUBSTRING_INDEX(time_slot, '-', 1)) REGEXP '^0[0-9]{2}:' THEN SUBSTRING(TRIM(SUBSTRING_INDEX(time_slot, '-', 1)), 2)
        ELSE TRIM(SUBSTRING_INDEX(time_slot, '-', 1))
      END,
      '%H:%i'
    )
    WHEN time_slot LIKE '%~%' THEN STR_TO_DATE(
      CASE
        WHEN TRIM(SUBSTRING_INDEX(time_slot, '~', 1)) REGEXP '^0[0-9]{2}:' THEN SUBSTRING(TRIM(SUBSTRING_INDEX(time_slot, '~', 1)), 2)
        ELSE TRIM(SUBSTRING_INDEX(time_slot, '~', 1))
      END,
      '%H:%i'
    )
    WHEN time_slot = '上午' THEN '08:00:00'
    WHEN time_slot = '下午' THEN '14:00:00'
    WHEN time_slot = '涓婂崍' THEN '08:00:00'
    WHEN time_slot = '涓嬪崍' THEN '14:00:00'
    ELSE STR_TO_DATE(
      CASE
        WHEN TRIM(time_slot) REGEXP '^0[0-9]{2}:' THEN SUBSTRING(TRIM(time_slot), 2)
        ELSE TRIM(time_slot)
      END,
      '%H:%i'
    )
  END,
  end_time = CASE
    WHEN time_slot LIKE '%-%' THEN STR_TO_DATE(
      CASE
        WHEN TRIM(SUBSTRING_INDEX(time_slot, '-', -1)) REGEXP '^0[0-9]{2}:' THEN SUBSTRING(TRIM(SUBSTRING_INDEX(time_slot, '-', -1)), 2)
        ELSE TRIM(SUBSTRING_INDEX(time_slot, '-', -1))
      END,
      '%H:%i'
    )
    WHEN time_slot LIKE '%~%' THEN STR_TO_DATE(
      CASE
        WHEN TRIM(SUBSTRING_INDEX(time_slot, '~', -1)) REGEXP '^0[0-9]{2}:' THEN SUBSTRING(TRIM(SUBSTRING_INDEX(time_slot, '~', -1)), 2)
        ELSE TRIM(SUBSTRING_INDEX(time_slot, '~', -1))
      END,
      '%H:%i'
    )
    WHEN time_slot = '上午' THEN '12:00:00'
    WHEN time_slot = '下午' THEN '17:00:00'
    WHEN time_slot = '涓婂崍' THEN '12:00:00'
    WHEN time_slot = '涓嬪崍' THEN '17:00:00'
    ELSE ADDTIME(
      STR_TO_DATE(
        CASE
          WHEN TRIM(time_slot) REGEXP '^0[0-9]{2}:' THEN SUBSTRING(TRIM(time_slot), 2)
          ELSE TRIM(time_slot)
        END,
        '%H:%i'
      ),
      '00:30:00'
    )
  END,
  max_visit_count = total_quota,
  left_visit_count = left_quota;

UPDATE doctor_schedule
SET
  start_time = COALESCE(start_time, '08:00:00'),
  end_time = COALESCE(end_time, '12:00:00'),
  max_visit_count = COALESCE(max_visit_count, total_quota),
  left_visit_count = COALESCE(left_visit_count, left_quota);

UPDATE doctor_schedule
SET shift_type = CASE
  WHEN start_time < '12:00:00' THEN 'AM'
  ELSE 'PM'
END
WHERE shift_type IS NULL;

UPDATE doctor_schedule
SET status = CASE
  WHEN enabled = FALSE THEN 'STOPPED'
  WHEN COALESCE(left_visit_count, 0) <= 0 THEN 'FULL'
  ELSE 'OPEN'
END;

ALTER TABLE doctor_schedule
  MODIFY shift_type VARCHAR(20) NOT NULL,
  MODIFY start_time TIME NOT NULL,
  MODIFY end_time TIME NOT NULL,
  MODIFY max_visit_count INT NOT NULL,
  MODIFY left_visit_count INT NOT NULL;

CREATE TABLE IF NOT EXISTS doctor_schedule_slot (
  id BIGINT NOT NULL AUTO_INCREMENT,
  schedule_id BIGINT NOT NULL,
  doctor_id BIGINT NOT NULL,
  slot_start_time TIME NOT NULL,
  slot_end_time TIME NOT NULL,
  max_visit_count INT NOT NULL,
  left_visit_count INT NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_doctor_schedule_slot_time (schedule_id, slot_start_time, slot_end_time),
  KEY idx_doctor_schedule_slot_doctor (doctor_id),
  CONSTRAINT fk_doctor_schedule_slot_schedule FOREIGN KEY (schedule_id) REFERENCES doctor_schedule (id),
  CONSTRAINT fk_doctor_schedule_slot_doctor FOREIGN KEY (doctor_id) REFERENCES doctor (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO doctor_schedule_slot (
  schedule_id,
  doctor_id,
  slot_start_time,
  slot_end_time,
  max_visit_count,
  left_visit_count,
  enabled,
  created_at,
  updated_at
)
WITH RECURSIVE slot_numbers AS (
  SELECT 0 AS slot_index
  UNION ALL
  SELECT slot_index + 1 FROM slot_numbers WHERE slot_index < 23
),
schedule_slots AS (
  SELECT
    ds.id AS schedule_id,
    ds.doctor_id,
    ADDTIME(ds.start_time, SEC_TO_TIME(slot_numbers.slot_index * 30 * 60)) AS slot_start_time,
    ADDTIME(ds.start_time, SEC_TO_TIME((slot_numbers.slot_index + 1) * 30 * 60)) AS slot_end_time,
    ds.max_visit_count,
    ds.left_visit_count,
    ds.enabled,
    ds.created_at,
    ds.updated_at,
    slot_numbers.slot_index,
    TIMESTAMPDIFF(MINUTE, ds.start_time, ds.end_time) AS duration_minutes
  FROM doctor_schedule ds
  JOIN slot_numbers
    ON slot_numbers.slot_index < GREATEST(1, CEIL(TIMESTAMPDIFF(MINUTE, ds.start_time, ds.end_time) / 30))
)
SELECT
  schedule_id,
  doctor_id,
  slot_start_time,
  slot_end_time,
  FLOOR(max_visit_count / GREATEST(1, CEIL(duration_minutes / 30))) +
    CASE WHEN slot_index < MOD(max_visit_count, GREATEST(1, CEIL(duration_minutes / 30))) THEN 1 ELSE 0 END AS max_visit_count,
  CASE
    WHEN slot_index < MOD(left_visit_count, GREATEST(1, CEIL(duration_minutes / 30)))
      THEN FLOOR(left_visit_count / GREATEST(1, CEIL(duration_minutes / 30))) + 1
    ELSE GREATEST(0, FLOOR(left_visit_count / GREATEST(1, CEIL(duration_minutes / 30))))
  END AS left_visit_count,
  CASE
    WHEN FLOOR(max_visit_count / GREATEST(1, CEIL(duration_minutes / 30))) +
      CASE WHEN slot_index < MOD(max_visit_count, GREATEST(1, CEIL(duration_minutes / 30))) THEN 1 ELSE 0 END <= 0
      THEN FALSE
    ELSE enabled
  END AS enabled,
  COALESCE(created_at, NOW(6)),
  updated_at
FROM schedule_slots
WHERE slot_start_time < slot_end_time
  AND NOT EXISTS (
    SELECT 1
    FROM doctor_schedule_slot existing
    WHERE existing.schedule_id = schedule_slots.schedule_id
      AND existing.slot_start_time = schedule_slots.slot_start_time
      AND existing.slot_end_time = schedule_slots.slot_end_time
  );

SET @column_exists = (
  SELECT COUNT(*)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'registration'
    AND column_name = 'schedule_id'
);
SET @ddl = IF(@column_exists = 0,
  'ALTER TABLE registration ADD COLUMN schedule_id BIGINT NULL AFTER doctor_id',
  'SELECT 1'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @column_exists = (
  SELECT COUNT(*)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'registration'
    AND column_name = 'slot_id'
);
SET @ddl = IF(@column_exists = 0,
  'ALTER TABLE registration ADD COLUMN slot_id BIGINT NULL AFTER schedule_id',
  'SELECT 1'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @index_exists = (
  SELECT COUNT(*)
  FROM information_schema.statistics
  WHERE table_schema = DATABASE()
    AND table_name = 'registration'
    AND index_name = 'idx_registration_schedule'
);
SET @ddl = IF(@index_exists = 0,
  'ALTER TABLE registration ADD KEY idx_registration_schedule (schedule_id)',
  'SELECT 1'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @index_exists = (
  SELECT COUNT(*)
  FROM information_schema.statistics
  WHERE table_schema = DATABASE()
    AND table_name = 'registration'
    AND index_name = 'idx_registration_slot'
);
SET @ddl = IF(@index_exists = 0,
  'ALTER TABLE registration ADD KEY idx_registration_slot (slot_id)',
  'SELECT 1'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @constraint_exists = (
  SELECT COUNT(*)
  FROM information_schema.table_constraints
  WHERE constraint_schema = DATABASE()
    AND table_name = 'registration'
    AND constraint_name = 'fk_registration_schedule'
);
SET @ddl = IF(@constraint_exists = 0,
  'ALTER TABLE registration ADD CONSTRAINT fk_registration_schedule FOREIGN KEY (schedule_id) REFERENCES doctor_schedule (id)',
  'SELECT 1'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @constraint_exists = (
  SELECT COUNT(*)
  FROM information_schema.table_constraints
  WHERE constraint_schema = DATABASE()
    AND table_name = 'registration'
    AND constraint_name = 'fk_registration_slot'
);
SET @ddl = IF(@constraint_exists = 0,
  'ALTER TABLE registration ADD CONSTRAINT fk_registration_slot FOREIGN KEY (slot_id) REFERENCES doctor_schedule_slot (id)',
  'SELECT 1'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
