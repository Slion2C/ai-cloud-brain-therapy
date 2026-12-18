-- GAP-02 synthetic fixture. No patients, accounts, phones, or clinical records.
-- Session time zone is Asia/Shanghai so CURDATE() matches the clinic clock.
-- Run seed, bench, and the HTTP probe on the same Shanghai calendar day.
-- Scale: 8 departments x 30 doctors x 14 future days x 2 shifts.
-- AM has 8 slots, PM has 6. Target read: department 9101, visit date = tomorrow.
--
--   mysql -h 127.0.0.1 -P 3309 -u root -p cloudbrain < scripts/performance/seed-schedule-availability.sql

SET time_zone = '+08:00';
SET SESSION cte_max_recursion_depth = 1000;

DELETE FROM doctor_schedule_slot
WHERE doctor_id BETWEEN 920001 AND 929999;
DELETE FROM doctor_schedule
WHERE doctor_id BETWEEN 920001 AND 929999;
DELETE FROM doctor
WHERE id BETWEEN 920001 AND 929999;
DELETE FROM department
WHERE id BETWEEN 9101 AND 9199;

INSERT INTO department (id, name, description, enabled, created_at)
WITH RECURSIVE seq AS (
  SELECT 0 AS n
  UNION ALL
  SELECT n + 1 FROM seq WHERE n < 7
)
SELECT 9101 + n,
       CONCAT('性能演练科室', 9101 + n),
       'GAP-02 synthetic fixture',
       TRUE,
       NOW(6)
FROM seq;

INSERT INTO doctor (id, department_id, name, title, specialty, enabled, created_at)
WITH RECURSIVE seq AS (
  SELECT 0 AS n
  UNION ALL
  SELECT n + 1 FROM seq WHERE n < 239
)
SELECT 920001 + n,
       9101 + FLOOR(n / 30),
       CONCAT('演练医生', 920001 + n),
       '主治医师',
       '性能演练',
       TRUE,
       NOW(6)
FROM seq;

INSERT INTO doctor_schedule (
  doctor_id, schedule_date, shift_type, time_slot, start_time, end_time,
  total_quota, left_quota, max_visit_count, left_visit_count, status, enabled, created_at
)
WITH RECURSIVE days AS (
  SELECT 0 AS n
  UNION ALL
  SELECT n + 1 FROM days WHERE n < 13
)
SELECT d.id,
       DATE_ADD(CURDATE(), INTERVAL days.n + 1 DAY),
       shift.shift_type,
       shift.time_slot,
       shift.start_time,
       shift.end_time,
       shift.max_visit_count,
       shift.left_visit_count,
       shift.max_visit_count,
       shift.left_visit_count,
       'OPEN',
       TRUE,
       NOW(6)
FROM doctor d
JOIN days
JOIN (
  SELECT 'AM' AS shift_type, '08:00-12:00' AS time_slot, '08:00:00' AS start_time, '12:00:00' AS end_time,
         8 AS max_visit_count, 8 AS left_visit_count
  UNION ALL
  SELECT 'PM', '14:00-17:00', '14:00:00', '17:00:00', 6, 6
) shift
WHERE d.id BETWEEN 920001 AND 920240;

INSERT INTO doctor_schedule_slot (
  schedule_id, doctor_id, slot_start_time, slot_end_time,
  max_visit_count, left_visit_count, enabled, created_at
)
WITH RECURSIVE seq AS (
  SELECT 0 AS n
  UNION ALL
  SELECT n + 1 FROM seq WHERE n < 7
)
SELECT s.id,
       s.doctor_id,
       ADDTIME(s.start_time, SEC_TO_TIME(seq.n * 1800)),
       ADDTIME(s.start_time, SEC_TO_TIME((seq.n + 1) * 1800)),
       1,
       1,
       TRUE,
       NOW(6)
FROM doctor_schedule s
JOIN seq
WHERE s.doctor_id BETWEEN 920001 AND 920240
  AND ((s.shift_type = 'AM' AND seq.n < 8) OR (s.shift_type = 'PM' AND seq.n < 6));

SELECT 9101 AS department_id,
       DATE_ADD(CURDATE(), INTERVAL 1 DAY) AS visit_date,
       COUNT(*) AS target_schedules
FROM doctor_schedule s
JOIN doctor d ON d.id = s.doctor_id
WHERE d.department_id = 9101
  AND s.schedule_date = DATE_ADD(CURDATE(), INTERVAL 1 DAY);
