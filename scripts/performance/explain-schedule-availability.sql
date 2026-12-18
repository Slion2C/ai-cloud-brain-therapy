-- Simplified entity-shaped EXPLAIN. Not the captured Hibernate SQL.
-- These statements join department on dept.id. Hibernate filters
-- doctor.department_id and LEFT JOINs department. Both captured plans
-- filesort; see the captured_schedule / captured_slots section in
-- docs/performance/GAP-02-sql-comparison.txt. Do not treat this file as
-- the live execution plan or as HTTP latency.
-- Not a COUNT/SUM stand-in. Column lists match the JPA entities.
-- Old slot query is findByScheduleIdOrderBySlotStartTimeAsc: no enabled filter,
-- and it join-fetches schedule, doctor, and department.
-- New slot query filters enabled and left_visit_count and join-fetches schedule only.
-- Session time zone is Asia/Shanghai. Run on the same calendar day as the seed.
--
--   mysql ... cloudbrain < scripts/performance/explain-schedule-availability.sql

SET time_zone = '+08:00';
SET SESSION group_concat_max_len = 1048576;
SET @visit = DATE_ADD(CURDATE(), INTERVAL 1 DAY);

DROP TABLE IF EXISTS gap02_bench_ids;
CREATE TABLE gap02_bench_ids (id BIGINT NOT NULL PRIMARY KEY);
INSERT INTO gap02_bench_ids (id)
SELECT s.id
FROM doctor_schedule s
JOIN doctor d ON d.id = s.doctor_id
JOIN department dept ON dept.id = d.department_id
WHERE s.schedule_date = @visit
  AND dept.id = 9101
  AND s.enabled = 1
  AND d.enabled = 1
  AND s.left_visit_count > 0;

SET @ids = (SELECT GROUP_CONCAT(id ORDER BY id) FROM gap02_bench_ids);
SET @id_n = (SELECT COUNT(*) FROM gap02_bench_ids);
SET @id_parts = IF(@ids IS NULL OR @ids = '', 0, CHAR_LENGTH(@ids) - CHAR_LENGTH(REPLACE(@ids, ',', '')) + 1);

SELECT @visit AS visit_date, @id_n AS target_schedule_ids, @id_parts AS id_list_parts,
       IF(@id_parts = @id_n, 'ok', 'TRUNCATED') AS id_list_check;

SELECT 'old_schedule_entity' AS query_shape;
EXPLAIN FORMAT=TRADITIONAL
SELECT s.id, s.doctor_id, s.schedule_date, s.time_slot, s.shift_type, s.start_time, s.end_time,
       s.total_quota, s.left_quota, s.max_visit_count, s.left_visit_count, s.status, s.enabled,
       s.created_at, s.updated_at,
       d.id, d.department_id, d.name, d.title, d.specialty, d.enabled, d.created_at,
       dept.id, dept.name, dept.description, dept.enabled, dept.created_at
FROM doctor_schedule s
JOIN doctor d ON d.id = s.doctor_id
JOIN department dept ON dept.id = d.department_id
WHERE s.schedule_date BETWEEN @visit AND @visit
ORDER BY s.schedule_date, s.time_slot;

SELECT 'new_schedule_entity' AS query_shape;
EXPLAIN FORMAT=TRADITIONAL
SELECT s.id, s.doctor_id, s.schedule_date, s.time_slot, s.shift_type, s.start_time, s.end_time,
       s.total_quota, s.left_quota, s.max_visit_count, s.left_visit_count, s.status, s.enabled,
       s.created_at, s.updated_at,
       d.id, d.department_id, d.name, d.title, d.specialty, d.enabled, d.created_at,
       dept.id, dept.name, dept.description, dept.enabled, dept.created_at
FROM doctor_schedule s
JOIN doctor d ON d.id = s.doctor_id
JOIN department dept ON dept.id = d.department_id
WHERE s.schedule_date = @visit
  AND dept.id = 9101
  AND s.enabled = 1
  AND d.enabled = 1
  AND s.left_visit_count > 0
ORDER BY s.schedule_date, s.time_slot;

SET @old_slot = CONCAT(
  'EXPLAIN FORMAT=TRADITIONAL ',
  'SELECT slot.id, slot.schedule_id, slot.doctor_id, slot.slot_start_time, slot.slot_end_time, ',
  'slot.max_visit_count, slot.left_visit_count, slot.enabled, slot.created_at, slot.updated_at, ',
  's.id, s.doctor_id, s.schedule_date, s.time_slot, s.shift_type, s.start_time, s.end_time, ',
  's.total_quota, s.left_quota, s.max_visit_count, s.left_visit_count, s.status, s.enabled, ',
  's.created_at, s.updated_at, ',
  'd.id, d.department_id, d.name, d.title, d.specialty, d.enabled, d.created_at, ',
  'dept.id, dept.name, dept.description, dept.enabled, dept.created_at ',
  'FROM doctor_schedule_slot slot ',
  'JOIN doctor_schedule s ON s.id = slot.schedule_id ',
  'JOIN doctor d ON d.id = slot.doctor_id ',
  'JOIN department dept ON dept.id = d.department_id ',
  'WHERE slot.schedule_id = ', (SELECT MIN(id) FROM gap02_bench_ids), ' ',
  'ORDER BY slot.slot_start_time');
PREPARE old_slot_stmt FROM @old_slot;
SELECT 'old_slot_entity_one_schedule' AS query_shape;
EXECUTE old_slot_stmt;
DEALLOCATE PREPARE old_slot_stmt;

SET @new_slot = CONCAT(
  'EXPLAIN FORMAT=TRADITIONAL ',
  'SELECT slot.id, slot.schedule_id, slot.doctor_id, slot.slot_start_time, slot.slot_end_time, ',
  'slot.max_visit_count, slot.left_visit_count, slot.enabled, slot.created_at, slot.updated_at, ',
  's.id, s.doctor_id, s.schedule_date, s.time_slot, s.shift_type, s.start_time, s.end_time, ',
  's.total_quota, s.left_quota, s.max_visit_count, s.left_visit_count, s.status, s.enabled, ',
  's.created_at, s.updated_at ',
  'FROM doctor_schedule_slot slot ',
  'JOIN doctor_schedule s ON s.id = slot.schedule_id ',
  'WHERE slot.schedule_id IN (', @ids, ') ',
  'AND slot.enabled = 1 AND slot.left_visit_count > 0 ',
  'ORDER BY slot.schedule_id, slot.slot_start_time');
PREPARE new_slot_stmt FROM @new_slot;
SELECT 'new_slot_entity_in_list' AS query_shape;
EXECUTE new_slot_stmt;
DEALLOCATE PREPARE new_slot_stmt;

DROP TABLE IF EXISTS gap02_bench_ids;
