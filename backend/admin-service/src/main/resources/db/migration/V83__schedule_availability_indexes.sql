-- GAP-02 index decision. V82 stays reserved for Track B #19
-- (V82__agent_memory_and_sessions.sql). Do not add another V82 here.
--
-- Captured Hibernate SQL EXPLAIN on the synthetic fixture (MySQL 8.0, 2026-12-18):
--   * schedule read drives doctor via idx_doctor_department (department_id),
--     then uk_doctor_schedule_slot (doctor_id, schedule_date, time_slot).
--     Extra includes Using temporary; Using filesort.
--   * slot IN-list drives doctor_schedule by PRIMARY, Extra Using temporary;
--     Using filesort, then uk_doctor_schedule_slot_time.
-- The draft indexes below were not present in that plan and were not chosen.
-- Keeping them would add write cost without a measured read plan change.
-- This migration only removes them when a database already created the drafts.
-- idx_doctor_schedule_date stays; the old date-range read still uses it.

SET @index_exists = (
  SELECT COUNT(*)
  FROM information_schema.statistics
  WHERE table_schema = DATABASE()
    AND table_name = 'doctor_schedule'
    AND index_name = 'idx_doctor_schedule_date_enabled_doctor'
);
SET @ddl = IF(@index_exists = 0,
  'SELECT 1',
  'ALTER TABLE doctor_schedule DROP INDEX idx_doctor_schedule_date_enabled_doctor'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @index_exists = (
  SELECT COUNT(*)
  FROM information_schema.statistics
  WHERE table_schema = DATABASE()
    AND table_name = 'doctor_schedule_slot'
    AND index_name = 'idx_doctor_schedule_slot_bookable'
);
SET @ddl = IF(@index_exists = 0,
  'SELECT 1',
  'ALTER TABLE doctor_schedule_slot DROP INDEX idx_doctor_schedule_slot_bookable'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
