SET NAMES utf8mb4;

-- Complete the respiratory demo visit with the enabled catalog item name used in V35.
SET @respiratory_id = (SELECT id FROM department WHERE name = '呼吸内科' ORDER BY id LIMIT 1);
SET @chenfang_id = (SELECT id FROM doctor WHERE name = '陈芳' AND department_id = @respiratory_id ORDER BY id LIMIT 1);
SET @reg_respiratory = (SELECT id FROM registration WHERE registration_no = 'DEMO202609250102');

INSERT INTO exam_order (
    order_no, patient_id, doctor_id, department_id, registration_id, exam_item_id,
    clinical_diagnosis, purpose, remark, status, created_at, updated_at
)
SELECT 'DEMO-EXAM-20260925-002', 3, @chenfang_id, @respiratory_id, @reg_respiratory, item.id,
       '咳嗽待查', '评估肺部结构及气道情况', '待医生确认', 'PENDING', NOW(6), NOW(6)
FROM exam_item item
WHERE item.name = '胸部 CT'
  AND @chenfang_id IS NOT NULL
  AND @reg_respiratory IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM exam_order WHERE order_no = 'DEMO-EXAM-20260925-002');
