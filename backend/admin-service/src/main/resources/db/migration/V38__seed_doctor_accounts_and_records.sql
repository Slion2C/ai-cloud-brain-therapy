SET NAMES utf8mb4;

-- Complete doctor profiles for the existing demo accounts and repair account links.
SET @cardiology_id = (SELECT id FROM department WHERE name = '心内科' ORDER BY id LIMIT 1);
SET @respiratory_id = (SELECT id FROM department WHERE name = '呼吸内科' ORDER BY id LIMIT 1);
SET @gastro_id = (SELECT id FROM department WHERE name = '消化内科' ORDER BY id LIMIT 1);
SET @general_id = (SELECT id FROM department WHERE name = '全科医学科' ORDER BY id LIMIT 1);

INSERT INTO doctor (department_id, name, title, specialty, enabled, created_at)
SELECT @cardiology_id, '刘伟', '主任医师', '胸痛、冠心病、心律失常、高血压', TRUE, NOW(6)
WHERE @cardiology_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM doctor WHERE name = '刘伟' AND department_id = @cardiology_id);

INSERT INTO doctor (department_id, name, title, specialty, enabled, created_at)
SELECT @respiratory_id, '陈芳', '副主任医师', '发热、咳嗽、哮喘、慢性阻塞性肺疾病', TRUE, NOW(6)
WHERE @respiratory_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM doctor WHERE name = '陈芳' AND department_id = @respiratory_id);

SET @liuwei_id = (SELECT id FROM doctor WHERE name = '刘伟' AND department_id = @cardiology_id ORDER BY id LIMIT 1);
SET @chenfang_id = (SELECT id FROM doctor WHERE name = '陈芳' AND department_id = @respiratory_id ORDER BY id LIMIT 1);
SET @sunli_id = (SELECT id FROM doctor WHERE name = '孙丽' AND department_id = @gastro_id ORDER BY id LIMIT 1);
SET @zhouping_id = (SELECT id FROM doctor WHERE name = '周平' AND department_id = @general_id ORDER BY id LIMIT 1);

UPDATE doctor_account SET linked_doctor_id = @liuwei_id, department_name = '心内科', title = '主任医师'
WHERE username = 'doctor002' AND @liuwei_id IS NOT NULL;
UPDATE doctor_account SET linked_doctor_id = @chenfang_id, department_name = '呼吸内科', title = '副主任医师'
WHERE username = 'doctor003' AND @chenfang_id IS NOT NULL;
UPDATE doctor_account SET linked_doctor_id = @sunli_id, department_name = '消化内科', title = '副主任医师'
WHERE username = 'doctor004' AND @sunli_id IS NOT NULL;
UPDATE doctor_account SET linked_doctor_id = @zhouping_id, department_name = '全科医学科', title = '主治医师'
WHERE username = 'doctor005' AND @zhouping_id IS NOT NULL;

-- Demo visits for the doctors above. The patient records already seeded by V2 are reused.
INSERT INTO registration (
    registration_no, patient_id, department_id, doctor_id, visit_date, time_slot,
    symptom_description, queue_no, status, payment_method, payment_status, fee_amount, created_at, updated_at
)
SELECT 'DEMO202609250101', 2, @cardiology_id, @liuwei_id, '2026-09-25', '09:00-09:30',
       '活动后胸闷、心悸 3 天', '101', 'COMPLETED', '医保', 'PAID', 10.00, NOW(6), NOW(6)
WHERE @liuwei_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM registration WHERE registration_no = 'DEMO202609250101');

INSERT INTO registration (
    registration_no, patient_id, department_id, doctor_id, visit_date, time_slot,
    symptom_description, queue_no, status, payment_method, payment_status, fee_amount, created_at, updated_at
)
SELECT 'DEMO202609250102', 3, @respiratory_id, @chenfang_id, '2026-09-25', '09:30-10:00',
       '反复咳嗽、夜间气促 1 周', '102', 'IN_PROGRESS', '医保', 'PAID', 10.00, NOW(6), NOW(6)
WHERE @chenfang_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM registration WHERE registration_no = 'DEMO202609250102');

INSERT INTO registration (
    registration_no, patient_id, department_id, doctor_id, visit_date, time_slot,
    symptom_description, queue_no, status, payment_method, payment_status, fee_amount, created_at, updated_at
)
SELECT 'DEMO202609250103', 4, @gastro_id, @sunli_id, '2026-09-25', '10:00-10:30',
       '上腹部隐痛、反酸 2 周', '103', 'COMPLETED', '医保', 'PAID', 10.00, NOW(6), NOW(6)
WHERE @sunli_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM registration WHERE registration_no = 'DEMO202609250103');

INSERT INTO registration (
    registration_no, patient_id, department_id, doctor_id, visit_date, time_slot,
    symptom_description, queue_no, status, payment_method, payment_status, fee_amount, created_at, updated_at
)
SELECT 'DEMO202609250104', 2, @general_id, @zhouping_id, '2026-09-25', '10:30-11:00',
       '头晕、乏力，需综合评估', '104', 'PENDING', '医保', 'PAID', 10.00, NOW(6), NOW(6)
WHERE @zhouping_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM registration WHERE registration_no = 'DEMO202609250104');

SET @reg_cardiology = (SELECT id FROM registration WHERE registration_no = 'DEMO202609250101');
SET @reg_respiratory = (SELECT id FROM registration WHERE registration_no = 'DEMO202609250102');
SET @reg_gastro = (SELECT id FROM registration WHERE registration_no = 'DEMO202609250103');

INSERT INTO consultation_record (
    registration_id, patient_id, doctor_id, department_id, chief_complaint, present_illness,
    past_history, physical_exam, initial_diagnosis, note, status, created_at, updated_at
)
SELECT @reg_cardiology, 2, @liuwei_id, @cardiology_id, '活动后胸闷、心悸 3 天',
       '活动后出现胸闷，休息后缓解，无晕厥。', '高血压病史 5 年，青霉素过敏。',
       '血压 148/92 mmHg，心率 86 次/分，心律齐。', '胸闷待查；高血压病',
       '建议完成心电图、动态心电图及心肌酶谱，医生确认后提交。', 'CONFIRMED', NOW(6), NOW(6)
WHERE @reg_cardiology IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM consultation_record WHERE registration_id = @reg_cardiology);

INSERT INTO consultation_record (
    registration_id, patient_id, doctor_id, department_id, chief_complaint, present_illness,
    past_history, physical_exam, initial_diagnosis, note, status, created_at, updated_at
)
SELECT @reg_respiratory, 3, @chenfang_id, @respiratory_id, '反复咳嗽、夜间气促 1 周',
       '干咳为主，夜间明显，伴活动后气促，无咯血。', '既往有过敏性鼻炎，无药物过敏史。',
       '体温 36.8℃，呼吸 20 次/分，双肺呼吸音稍粗。', '咳嗽待查；支气管高反应性？',
       '建议血常规、C 反应蛋白、肺功能检查，继续问诊。', 'DRAFT', NOW(6), NOW(6)
WHERE @reg_respiratory IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM consultation_record WHERE registration_id = @reg_respiratory);

INSERT INTO medical_record (
    patient_id, doctor_id, department_id, registration_id, chief_complaint, present_illness,
    past_history, physical_exam, diagnosis, treatment_advice, ai_generated, doctor_confirmed, visit_time, created_at
)
SELECT 2, @liuwei_id, @cardiology_id, @reg_cardiology, '活动后胸闷、心悸 3 天',
       '活动后胸闷，休息后缓解。', '高血压病史 5 年；青霉素过敏。',
       '血压 148/92 mmHg，心率 86 次/分。', '胸闷待查；高血压病',
       '完成心电图及相关检验后复诊，暂不自动开药。', FALSE, TRUE, '2026-09-25 09:20:00', NOW(6)
WHERE @reg_cardiology IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM medical_record WHERE registration_id = @reg_cardiology);

INSERT INTO medical_record (
    patient_id, doctor_id, department_id, registration_id, chief_complaint, present_illness,
    past_history, physical_exam, diagnosis, treatment_advice, ai_generated, doctor_confirmed, visit_time, created_at
)
SELECT 4, @sunli_id, @gastro_id, @reg_gastro, '上腹部隐痛、反酸 2 周',
       '餐后上腹部隐痛，伴反酸，无呕血黑便。', '既往慢性胃炎。',
       '腹部平软，上腹部轻压痛，无反跳痛。', '慢性胃炎待排；胃食管反流待排',
       '建议胃镜检查及幽门螺杆菌 13C 呼气试验，结果回报后复诊。', FALSE, TRUE, '2026-09-25 10:20:00', NOW(6)
WHERE @reg_gastro IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM medical_record WHERE registration_id = @reg_gastro);

-- Orders use the expanded catalog and are linked to the corresponding doctor/visit.
INSERT INTO exam_order (
    order_no, patient_id, doctor_id, department_id, registration_id, exam_item_id,
    clinical_diagnosis, purpose, remark, status, created_at, updated_at, completed_at
)
SELECT 'DEMO-EXAM-20260925-001', 2, @liuwei_id, @cardiology_id, @reg_cardiology, item.id,
       '胸闷待查', '评估心律及心肌缺血风险', '医生确认后执行', 'COMPLETED', '2026-09-25 09:10:00', NOW(6), '2026-09-25 09:45:00'
FROM exam_item item
WHERE item.name = '心电图'
  AND NOT EXISTS (SELECT 1 FROM exam_order WHERE order_no = 'DEMO-EXAM-20260925-001');

INSERT INTO exam_order (
    order_no, patient_id, doctor_id, department_id, registration_id, exam_item_id,
    clinical_diagnosis, purpose, remark, status, created_at, updated_at
)
SELECT 'DEMO-EXAM-20260925-002', 3, @chenfang_id, @respiratory_id, @reg_respiratory, item.id,
       '咳嗽待查', '评估肺部结构及气道情况', '待医生确认', 'PENDING', NOW(6), NOW(6)
FROM exam_item item
WHERE item.name = '胸部 CT 平扫'
  AND NOT EXISTS (SELECT 1 FROM exam_order WHERE order_no = 'DEMO-EXAM-20260925-002');

INSERT INTO exam_order (
    order_no, patient_id, doctor_id, department_id, registration_id, exam_item_id,
    clinical_diagnosis, purpose, remark, status, created_at, updated_at
)
SELECT 'DEMO-EXAM-20260925-003', 4, @sunli_id, @gastro_id, @reg_gastro, item.id,
       '上腹痛待查', '评估上消化道黏膜病变', '检查前核对禁食要求', 'PENDING', NOW(6), NOW(6)
FROM exam_item item
WHERE item.name = '胃镜检查'
  AND NOT EXISTS (SELECT 1 FROM exam_order WHERE order_no = 'DEMO-EXAM-20260925-003');

INSERT INTO lab_order (
    order_no, patient_id, doctor_id, department_id, registration_id, lab_item_id,
    clinical_diagnosis, purpose, remark, status, created_at, updated_at, completed_at
)
SELECT 'DEMO-LAB-20260925-001', 2, @liuwei_id, @cardiology_id, @reg_cardiology, item.id,
       '胸闷待查', '评估心肌损伤相关指标', '结果回报后复诊', 'COMPLETED', '2026-09-25 09:12:00', NOW(6), '2026-09-25 10:00:00'
FROM lab_item item
WHERE item.name = '心肌酶谱'
  AND NOT EXISTS (SELECT 1 FROM lab_order WHERE order_no = 'DEMO-LAB-20260925-001');

INSERT INTO lab_order (
    order_no, patient_id, doctor_id, department_id, registration_id, lab_item_id,
    clinical_diagnosis, purpose, remark, status, created_at, updated_at
)
SELECT 'DEMO-LAB-20260925-002', 3, @chenfang_id, @respiratory_id, @reg_respiratory, item.id,
       '咳嗽待查', '评估感染及炎症反应', '待采样', 'PENDING', NOW(6), NOW(6)
FROM lab_item item
WHERE item.name = 'C 反应蛋白'
  AND NOT EXISTS (SELECT 1 FROM lab_order WHERE order_no = 'DEMO-LAB-20260925-002');

INSERT INTO lab_order (
    order_no, patient_id, doctor_id, department_id, registration_id, lab_item_id,
    clinical_diagnosis, purpose, remark, status, created_at, updated_at
)
SELECT 'DEMO-LAB-20260925-003', 4, @sunli_id, @gastro_id, @reg_gastro, item.id,
       '上腹痛待查', '筛查幽门螺杆菌感染', '检查前避免进食', 'PENDING', NOW(6), NOW(6)
FROM lab_item item
WHERE item.name = '幽门螺杆菌 13C 呼气试验'
  AND NOT EXISTS (SELECT 1 FROM lab_order WHERE order_no = 'DEMO-LAB-20260925-003');

INSERT INTO exam_result (
    patient_id, doctor_id, department_id, registration_id, exam_order_id, exam_no,
    exam_item, exam_type, exam_time, summary, abnormal_flags, doctor_interpretation, source, created_at
)
SELECT 2, @liuwei_id, @cardiology_id, @reg_cardiology, order_row.id, 'DEMO-EXAM-R-001',
       item.name, item.category, '2026-09-25 09:45:00', '窦性心律，未见明显急性 ST-T 改变。', '',
       '结合症状及后续检查综合判断。', 'DEMO_SEED', NOW(6)
FROM exam_order order_row
JOIN exam_item item ON item.id = order_row.exam_item_id
WHERE order_row.order_no = 'DEMO-EXAM-20260925-001'
  AND NOT EXISTS (SELECT 1 FROM exam_result WHERE exam_no = 'DEMO-EXAM-R-001');

INSERT INTO lab_result (
    lab_no, patient_id, doctor_id, department_id, registration_id, lab_order_id,
    lab_item_name, sample_type, result_summary, abnormal_flags, doctor_interpretation, source, created_at
)
SELECT 'DEMO-LAB-R-001', 2, @liuwei_id, @cardiology_id, @reg_cardiology, order_row.id,
       item.name, item.sample_type, '肌酸激酶同工酶未见明显异常。', '',
       '结合心电图和临床症状随访。', 'DEMO_SEED', NOW(6)
FROM lab_order order_row
JOIN lab_item item ON item.id = order_row.lab_item_id
WHERE order_row.order_no = 'DEMO-LAB-20260925-001'
  AND NOT EXISTS (SELECT 1 FROM lab_result WHERE lab_no = 'DEMO-LAB-R-001');
