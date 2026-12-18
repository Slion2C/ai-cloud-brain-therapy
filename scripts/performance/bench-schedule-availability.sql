-- In-process timing for a simplified entity-shaped read.
-- This is not the captured Hibernate SQL and not HTTP latency.
-- The saved numbers in docs/performance/GAP-02-sql-comparison.txt match this
-- script. The captured plan (with filesort) is recorded in that same file.
-- The timed statement wraps the SELECT in a derived table with a huge LIMIT so MySQL
-- materializes the ordered rows inside the procedure. EXPLAIN in
-- explain-schedule-availability.sql is the unwrapped statement.
-- This is still not HTTP latency.
--
--   mysql ... cloudbrain < scripts/performance/bench-schedule-availability.sql

SET time_zone = '+08:00';
SET SESSION group_concat_max_len = 1048576;
SET @visit = DATE_ADD(CURDATE(), INTERVAL 1 DAY);

SELECT COUNT(*) AS schedules_on_date
FROM doctor_schedule
WHERE schedule_date = @visit;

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

SELECT COUNT(*) AS target_schedule_ids FROM gap02_bench_ids;

SET @ids = (SELECT GROUP_CONCAT(id ORDER BY id) FROM gap02_bench_ids);
SET @id_n = (SELECT COUNT(*) FROM gap02_bench_ids);
SET @id_parts = IF(@ids IS NULL OR @ids = '', 0, CHAR_LENGTH(@ids) - CHAR_LENGTH(REPLACE(@ids, ',', '')) + 1);
SELECT @visit AS visit_date, @id_n AS target_schedule_ids, @id_parts AS id_list_parts,
       IF(@id_parts = @id_n, 'ok', 'TRUNCATED') AS id_list_check;

DROP PROCEDURE IF EXISTS bench_gap02;
DELIMITER $$
CREATE PROCEDURE bench_gap02()
BEGIN
  DECLARE i INT DEFAULT 0;
  DECLARE sid BIGINT;
  DECLARE done INT DEFAULT 0;
  DECLARE cur CURSOR FOR SELECT id FROM gap02_bench_ids ORDER BY id;
  DECLARE CONTINUE HANDLER FOR NOT FOUND SET done = 1;

  IF @id_parts <> @id_n THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'schedule id list was truncated';
  END IF;

  SET @old_schedule = CONCAT(
    'SELECT COUNT(*) INTO @rows_counted FROM (',
    'SELECT s.id AS schedule_id, s.doctor_id, s.schedule_date, s.time_slot, s.shift_type, s.start_time, s.end_time, ',
    's.total_quota, s.left_quota, s.max_visit_count, s.left_visit_count, s.status, s.enabled AS schedule_enabled, ',
    's.created_at AS schedule_created_at, s.updated_at AS schedule_updated_at, ',
    'd.id AS doctor_row_id, d.department_id, d.name AS doctor_name, d.title, d.specialty, d.enabled AS doctor_enabled, d.created_at AS doctor_created_at, ',
    'dept.id AS department_row_id, dept.name AS department_name, dept.description, dept.enabled AS department_enabled, dept.created_at AS department_created_at ',
    'FROM doctor_schedule s ',
    'JOIN doctor d ON d.id = s.doctor_id ',
    'JOIN department dept ON dept.id = d.department_id ',
    'WHERE s.schedule_date BETWEEN ? AND ? ',
    'ORDER BY s.schedule_date, s.time_slot ',
    'LIMIT 18446744073709551615) gap02_materialized');

  SET @new_schedule = CONCAT(
    'SELECT COUNT(*) INTO @rows_counted FROM (',
    'SELECT s.id AS schedule_id, s.doctor_id, s.schedule_date, s.time_slot, s.shift_type, s.start_time, s.end_time, ',
    's.total_quota, s.left_quota, s.max_visit_count, s.left_visit_count, s.status, s.enabled AS schedule_enabled, ',
    's.created_at AS schedule_created_at, s.updated_at AS schedule_updated_at, ',
    'd.id AS doctor_row_id, d.department_id, d.name AS doctor_name, d.title, d.specialty, d.enabled AS doctor_enabled, d.created_at AS doctor_created_at, ',
    'dept.id AS department_row_id, dept.name AS department_name, dept.description, dept.enabled AS department_enabled, dept.created_at AS department_created_at ',
    'FROM doctor_schedule s ',
    'JOIN doctor d ON d.id = s.doctor_id ',
    'JOIN department dept ON dept.id = d.department_id ',
    'WHERE s.schedule_date = ? AND dept.id = 9101 AND s.enabled = 1 AND d.enabled = 1 ',
    'AND s.left_visit_count > 0 ',
    'ORDER BY s.schedule_date, s.time_slot ',
    'LIMIT 18446744073709551615) gap02_materialized');

  SET @day = @visit;
  PREPARE old_schedule_stmt FROM @old_schedule;
  SET @t0 = NOW(6);
  WHILE i < 30 DO
    EXECUTE old_schedule_stmt USING @day, @day;
    SET i = i + 1;
  END WHILE;
  DEALLOCATE PREPARE old_schedule_stmt;
  SELECT 'schedule_all_departments_entity' AS mode, 30 AS iters, 30 AS queries, @rows_counted AS rows_counted,
         ROUND(TIMESTAMPDIFF(MICROSECOND, @t0, NOW(6)) / 1000, 2) AS total_ms,
         ROUND(TIMESTAMPDIFF(MICROSECOND, @t0, NOW(6)) / 1000 / 30, 2) AS avg_ms;

  SET i = 0;
  PREPARE new_schedule_stmt FROM @new_schedule;
  SET @t0 = NOW(6);
  WHILE i < 30 DO
    EXECUTE new_schedule_stmt USING @day;
    SET i = i + 1;
  END WHILE;
  DEALLOCATE PREPARE new_schedule_stmt;
  SELECT 'schedule_one_department_entity' AS mode, 30 AS iters, 30 AS queries, @rows_counted AS rows_counted,
         ROUND(TIMESTAMPDIFF(MICROSECOND, @t0, NOW(6)) / 1000, 2) AS total_ms,
         ROUND(TIMESTAMPDIFF(MICROSECOND, @t0, NOW(6)) / 1000 / 30, 2) AS avg_ms;

  SET @new_slots = CONCAT(
    'SELECT COUNT(*) INTO @slot_rows FROM (',
    'SELECT slot.id AS slot_id, slot.schedule_id AS slot_schedule_id, slot.doctor_id AS slot_doctor_id, slot.slot_start_time, slot.slot_end_time, ',
    'slot.max_visit_count AS slot_max_visit_count, slot.left_visit_count AS slot_left_visit_count, slot.enabled AS slot_enabled, ',
    'slot.created_at AS slot_created_at, slot.updated_at AS slot_updated_at, ',
    's.id AS schedule_row_id, s.doctor_id AS schedule_doctor_id, s.schedule_date, s.time_slot, s.shift_type, s.start_time, s.end_time, ',
    's.total_quota, s.left_quota, s.max_visit_count, s.left_visit_count, s.status, s.enabled AS schedule_enabled, ',
    's.created_at AS schedule_created_at, s.updated_at AS schedule_updated_at ',
    'FROM doctor_schedule_slot slot ',
    'JOIN doctor_schedule s ON s.id = slot.schedule_id ',
    'WHERE slot.schedule_id IN (', @ids, ') AND slot.enabled = 1 AND slot.left_visit_count > 0 ',
    'ORDER BY slot.schedule_id, slot.slot_start_time ',
    'LIMIT 18446744073709551615) gap02_materialized');
  PREPARE new_slots_stmt FROM @new_slots;
  SET i = 0;
  SET @t0 = NOW(6);
  WHILE i < 20 DO
    EXECUTE new_slots_stmt;
    SET i = i + 1;
  END WHILE;
  SELECT 'slots_in_list_entity' AS mode, 20 AS iters, 20 AS queries, @slot_rows AS slot_rows,
         ROUND(TIMESTAMPDIFF(MICROSECOND, @t0, NOW(6)) / 1000, 2) AS total_ms,
         ROUND(TIMESTAMPDIFF(MICROSECOND, @t0, NOW(6)) / 1000 / 20, 2) AS avg_ms;
  DEALLOCATE PREPARE new_slots_stmt;

  SET @old_one_slot = CONCAT(
    'SELECT COUNT(*) INTO @last_slot_rows FROM (',
    'SELECT slot.id AS slot_id, slot.schedule_id AS slot_schedule_id, slot.doctor_id AS slot_doctor_id, slot.slot_start_time, slot.slot_end_time, ',
    'slot.max_visit_count AS slot_max_visit_count, slot.left_visit_count AS slot_left_visit_count, slot.enabled AS slot_enabled, ',
    'slot.created_at AS slot_created_at, slot.updated_at AS slot_updated_at, ',
    's.id AS schedule_row_id, s.doctor_id AS schedule_doctor_id, s.schedule_date, s.time_slot, s.shift_type, s.start_time, s.end_time, ',
    's.total_quota, s.left_quota, s.max_visit_count, s.left_visit_count, s.status, s.enabled AS schedule_enabled, ',
    's.created_at AS schedule_created_at, s.updated_at AS schedule_updated_at, ',
    'd.id AS doctor_row_id, d.department_id, d.name AS doctor_name, d.title, d.specialty, d.enabled AS doctor_enabled, d.created_at AS doctor_created_at, ',
    'dept.id AS department_row_id, dept.name AS department_name, dept.description, dept.enabled AS department_enabled, dept.created_at AS department_created_at ',
    'FROM doctor_schedule_slot slot ',
    'JOIN doctor_schedule s ON s.id = slot.schedule_id ',
    'JOIN doctor d ON d.id = slot.doctor_id ',
    'JOIN department dept ON dept.id = d.department_id ',
    'WHERE slot.schedule_id = ? ',
    'ORDER BY slot.slot_start_time ',
    'LIMIT 18446744073709551615) gap02_materialized');
  PREPARE old_one_slot_stmt FROM @old_one_slot;
  SET i = 0;
  SET @t0 = NOW(6);
  WHILE i < 20 DO
    OPEN cur;
    read_loop: LOOP
      FETCH cur INTO sid;
      IF done = 1 THEN
        LEAVE read_loop;
      END IF;
      SET @sid = sid;
      EXECUTE old_one_slot_stmt USING @sid;
    END LOOP;
    CLOSE cur;
    SET done = 0;
    SET i = i + 1;
  END WHILE;
  DEALLOCATE PREPARE old_one_slot_stmt;
  SELECT 'slots_per_schedule_entity' AS mode, 20 AS iters,
         20 * (SELECT COUNT(*) FROM gap02_bench_ids) AS queries,
         @last_slot_rows AS last_schedule_slot_rows,
         ROUND(TIMESTAMPDIFF(MICROSECOND, @t0, NOW(6)) / 1000, 2) AS total_ms,
         ROUND(TIMESTAMPDIFF(MICROSECOND, @t0, NOW(6)) / 1000 / 20, 2) AS avg_ms;
END$$
DELIMITER ;

CALL bench_gap02();
DROP PROCEDURE IF EXISTS bench_gap02;
DROP TABLE IF EXISTS gap02_bench_ids;
