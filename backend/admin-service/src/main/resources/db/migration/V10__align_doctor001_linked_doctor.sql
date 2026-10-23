SET NAMES utf8mb4;

SET @neuro_department_id = (
  SELECT id
  FROM department
  WHERE name = '神经内科'
  ORDER BY id
  LIMIT 1
);

INSERT INTO doctor (department_id, name, title, specialty, enabled, created_at)
SELECT @neuro_department_id,
       '张明远',
       '主任医师',
       '头痛、头晕、脑血管病、神经系统常见病',
       TRUE,
       NOW()
WHERE @neuro_department_id IS NOT NULL
  AND NOT EXISTS (
    SELECT 1
    FROM doctor
    WHERE name = '张明远'
      AND department_id = @neuro_department_id
  );

SET @zhang_mingyuan_doctor_id = (
  SELECT id
  FROM doctor
  WHERE name = '张明远'
    AND department_id = @neuro_department_id
  ORDER BY id
  LIMIT 1
);

UPDATE doctor_account
SET name = '张明远',
    department_name = '神经内科',
    title = '主任医师',
    linked_doctor_id = @zhang_mingyuan_doctor_id
WHERE username = 'doctor001'
  AND @zhang_mingyuan_doctor_id IS NOT NULL;