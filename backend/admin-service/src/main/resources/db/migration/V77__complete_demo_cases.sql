-- V77__complete_demo_cases.sql
-- 为 5 名在职医生各补 2 个已走完门诊流程的演示病例（共 10 例）。
-- 所有病例均为演示数据：不是临床诊断，也不是模型性能结论。
-- 可重复执行：username / registration_no / order_no / prescription_no /
-- exam_no / lab_no 已存在即跳过；医生、科室、检查/检验项目均按名称查找，
-- 不写死自增 id。发药记录不扣减库存。

SET NAMES utf8mb4;

-- 医生与科室（按名称查找，不写死 id）
SET @doc_zhang = (SELECT id FROM doctor WHERE name = '张明远' AND enabled = TRUE ORDER BY id LIMIT 1);
SET @doc_liu = (SELECT id FROM doctor WHERE name = '刘伟' AND enabled = TRUE ORDER BY id LIMIT 1);
SET @doc_chen = (SELECT id FROM doctor WHERE name = '陈芳' AND enabled = TRUE ORDER BY id LIMIT 1);
SET @doc_sun = (SELECT id FROM doctor WHERE name = '孙丽' AND enabled = TRUE ORDER BY id LIMIT 1);
SET @doc_zhou = (SELECT id FROM doctor WHERE name = '周平' AND enabled = TRUE ORDER BY id LIMIT 1);
SET @dept_neuro = (SELECT id FROM department WHERE name = '神经内科' ORDER BY id LIMIT 1);
SET @dept_cardio = (SELECT id FROM department WHERE name = '心内科' ORDER BY id LIMIT 1);
SET @dept_resp = (SELECT id FROM department WHERE name = '呼吸内科' ORDER BY id LIMIT 1);
SET @dept_gastro = (SELECT id FROM department WHERE name = '消化内科' ORDER BY id LIMIT 1);
SET @dept_general = (SELECT id FROM department WHERE name = '全科医学科' ORDER BY id LIMIT 1);
SET @pharm_op = (SELECT id FROM doctor_account WHERE username = 'pharm001' ORDER BY id LIMIT 1);

-- ---------------------------------------------------------------------------
-- 01 张明远 演示患者脑梗甲 男 66 突发右侧肢体无力2小时 I63.900 脑梗死
-- ---------------------------------------------------------------------------
INSERT INTO patient (username, password_hash, name, phone, enabled, age, gender, allergy_history, profile_completed, password_login_enabled, created_at, updated_at)
SELECT 'case-demo-01', '$2a$10$CaseDemoNotForLogin000000000000000000000000000000', '演示患者脑梗甲', '17000001001', 1, 66, '男', '无药物过敏史', 1, 0, NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM patient WHERE username = 'case-demo-01');
SET @p = (SELECT id FROM patient WHERE username = 'case-demo-01');

INSERT INTO registration (registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, symptom_description, status, payment_method, payment_status, fee_amount, row_version, called_at, completed_at, created_at, updated_at)
SELECT 'CASE20261013-01', @p, @dept_neuro, @doc_zhang, '2026-10-06', '09:00-09:30', '突发右侧肢体无力2小时', 'COMPLETED', '医保', 'PAID', 10.00, 0, '2026-10-06 09:00:00', '2026-10-06 09:30:00', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM registration WHERE registration_no = 'CASE20261013-01');
SET @r = (SELECT id FROM registration WHERE registration_no = 'CASE20261013-01');

INSERT INTO consultation_record (registration_id, patient_id, doctor_id, department_id, chief_complaint, present_illness, past_history, physical_exam, initial_diagnosis, note, status, created_at, updated_at)
SELECT @r, @p, @doc_zhang, @dept_neuro, '突发右侧肢体无力2小时', '突发右侧肢体无力2小时，无意识障碍。', '无药物过敏史', '右上肢肌力4级，病理征阴性。', '脑梗死', '演示病例，非临床诊断。', 'CONFIRMED', NOW(6), NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM consultation_record WHERE registration_id = @r);

INSERT INTO medical_record (patient_id, doctor_id, department_id, registration_id, chief_complaint, present_illness, past_history, physical_exam, diagnosis, treatment_advice, ai_generated, doctor_confirmed, diagnosis_code, diagnosis_code_system, visit_time, created_at)
SELECT @p, @doc_zhang, @dept_neuro, @r, '突发右侧肢体无力2小时', '突发右侧肢体无力2小时。', '无药物过敏史', '右上肢肌力4级。', '脑梗死', '完善头颅 CT 与血常规，神经内科随诊。', 0, 1, 'I63.900', 'ICD10_CN_CLINICAL_2.0', '2026-10-06 09:20:00', NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM medical_record WHERE registration_id = @r);

INSERT INTO exam_order (order_no, patient_id, doctor_id, department_id, registration_id, exam_item_id, clinical_diagnosis, purpose, remark, status, created_at, updated_at, completed_at)
SELECT 'CASE20261013-EX-01', @p, @doc_zhang, @dept_neuro, @r, item.id, '脑梗死', '评估颅内病变', '演示病例检查', 'COMPLETED', NOW(6), NOW(6), '2026-10-06 09:25:00'
FROM exam_item item
WHERE item.name = '头颅 CT' AND NOT EXISTS (SELECT 1 FROM exam_order WHERE order_no = 'CASE20261013-EX-01');
SET @ex = (SELECT id FROM exam_order WHERE order_no = 'CASE20261013-EX-01');

INSERT INTO exam_result (patient_id, doctor_id, department_id, registration_id, exam_order_id, exam_no, exam_item, exam_type, exam_time, summary, abnormal_flags, doctor_interpretation, source, created_at)
SELECT @p, @doc_zhang, @dept_neuro, @r, order_row.id, 'CASE20261013-EXR-01', item.name, item.category, '2026-10-06 09:25:00', '演示病例检查结果摘要，非临床诊断。', '', '演示病例，非临床结论。', 'DEMO_CASE', NOW(6)
FROM exam_order order_row JOIN exam_item item ON item.id = order_row.exam_item_id
WHERE order_row.order_no = 'CASE20261013-EX-01' AND NOT EXISTS (SELECT 1 FROM exam_result WHERE exam_no = 'CASE20261013-EXR-01');

INSERT INTO lab_order (order_no, patient_id, doctor_id, department_id, registration_id, lab_item_id, clinical_diagnosis, purpose, remark, status, created_at, updated_at, completed_at)
SELECT 'CASE20261013-LB-01', @p, @doc_zhang, @dept_neuro, @r, item.id, '脑梗死', '评估血细胞及感染指标', '演示病例检验', 'COMPLETED', NOW(6), NOW(6), '2026-10-06 09:40:00'
FROM lab_item item
WHERE item.name = '血常规' AND NOT EXISTS (SELECT 1 FROM lab_order WHERE order_no = 'CASE20261013-LB-01');
SET @lb = (SELECT id FROM lab_order WHERE order_no = 'CASE20261013-LB-01');

INSERT INTO lab_result (lab_no, patient_id, doctor_id, department_id, registration_id, lab_order_id, lab_item_name, sample_type, result_summary, abnormal_flags, doctor_interpretation, source, created_at)
SELECT 'CASE20261013-LBR-01', @p, @doc_zhang, @dept_neuro, @r, order_row.id, item.name, item.sample_type, '演示病例检验结果摘要，非临床结论。', '', '演示病例，非临床结论。', 'DEMO_CASE', NOW(6)
FROM lab_order order_row JOIN lab_item item ON item.id = order_row.lab_item_id
WHERE order_row.order_no = 'CASE20261013-LB-01' AND NOT EXISTS (SELECT 1 FROM lab_result WHERE lab_no = 'CASE20261013-LBR-01');

INSERT INTO prescription (patient_id, doctor_id, department_id, registration_id, prescription_no, diagnosis, status, created_at)
SELECT @p, @doc_zhang, @dept_neuro, @r, 'CASE20261013-RX-01', '脑梗死', 'DISPENSED', NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM prescription WHERE prescription_no = 'CASE20261013-RX-01');
SET @rx = (SELECT id FROM prescription WHERE prescription_no = 'CASE20261013-RX-01');

INSERT INTO prescription_item (prescription_id, drug_name, specification, dosage, frequency, usage_method, quantity, notes)
SELECT @rx, '阿司匹林肠溶片', '100mg', '100mg', '每日一次', '口服', '14片', '演示病例用药'
WHERE @rx IS NOT NULL AND NOT EXISTS (SELECT 1 FROM prescription_item WHERE prescription_id = @rx AND drug_name = '阿司匹林肠溶片');

INSERT INTO pharmacy_transaction (prescription_id, patient_id, operator_account_id, transaction_type, drug_name, specification, quantity, before_stock, after_stock, remark, created_at)
SELECT @rx, @p, @pharm_op, 'DISPENSE', '阿司匹林肠溶片', '100mg', 2, 20, 18, '演示病例发药记录，未扣减库存', NOW(6)
WHERE @rx IS NOT NULL AND NOT EXISTS (SELECT 1 FROM pharmacy_transaction WHERE prescription_id = @rx AND transaction_type = 'DISPENSE');

-- ---------------------------------------------------------------------------
-- 02 张明远 演示患者头痛乙 女 34 反复搏动性头痛1年 G43.900 偏头痛
-- ---------------------------------------------------------------------------
INSERT INTO patient (username, password_hash, name, phone, enabled, age, gender, allergy_history, profile_completed, password_login_enabled, created_at, updated_at)
SELECT 'case-demo-02', '$2a$10$CaseDemoNotForLogin000000000000000000000000000000', '演示患者头痛乙', '17000001002', 1, 34, '女', '无药物过敏史', 1, 0, NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM patient WHERE username = 'case-demo-02');
SET @p = (SELECT id FROM patient WHERE username = 'case-demo-02');

INSERT INTO registration (registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, symptom_description, status, payment_method, payment_status, fee_amount, row_version, called_at, completed_at, created_at, updated_at)
SELECT 'CASE20261013-02', @p, @dept_neuro, @doc_zhang, '2026-10-06', '09:30-10:00', '反复搏动性头痛1年', 'COMPLETED', '医保', 'PAID', 10.00, 0, '2026-10-06 09:30:00', '2026-10-06 10:00:00', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM registration WHERE registration_no = 'CASE20261013-02');
SET @r = (SELECT id FROM registration WHERE registration_no = 'CASE20261013-02');

INSERT INTO consultation_record (registration_id, patient_id, doctor_id, department_id, chief_complaint, present_illness, past_history, physical_exam, initial_diagnosis, note, status, created_at, updated_at)
SELECT @r, @p, @doc_zhang, @dept_neuro, '反复搏动性头痛1年', '反复搏动性头痛1年，无明显先兆。', '无药物过敏史', '神经系统查体未见明显阳性体征。', '偏头痛', '演示病例，非临床诊断。', 'CONFIRMED', NOW(6), NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM consultation_record WHERE registration_id = @r);

INSERT INTO medical_record (patient_id, doctor_id, department_id, registration_id, chief_complaint, present_illness, past_history, physical_exam, diagnosis, treatment_advice, ai_generated, doctor_confirmed, diagnosis_code, diagnosis_code_system, visit_time, created_at)
SELECT @p, @doc_zhang, @dept_neuro, @r, '反复搏动性头痛1年', '反复搏动性头痛1年。', '无药物过敏史', '神经系统查体未见异常。', '偏头痛', '完善头颅 MRI 平扫与血常规。', 0, 1, 'G43.900', 'ICD10_CN_CLINICAL_2.0', '2026-10-06 09:50:00', NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM medical_record WHERE registration_id = @r);

INSERT INTO exam_order (order_no, patient_id, doctor_id, department_id, registration_id, exam_item_id, clinical_diagnosis, purpose, remark, status, created_at, updated_at, completed_at)
SELECT 'CASE20261013-EX-02', @p, @doc_zhang, @dept_neuro, @r, item.id, '偏头痛', '评估颅内结构', '演示病例检查', 'COMPLETED', NOW(6), NOW(6), '2026-10-06 09:55:00'
FROM exam_item item
WHERE item.name = '头颅 MRI 平扫' AND NOT EXISTS (SELECT 1 FROM exam_order WHERE order_no = 'CASE20261013-EX-02');
SET @ex = (SELECT id FROM exam_order WHERE order_no = 'CASE20261013-EX-02');

INSERT INTO exam_result (patient_id, doctor_id, department_id, registration_id, exam_order_id, exam_no, exam_item, exam_type, exam_time, summary, abnormal_flags, doctor_interpretation, source, created_at)
SELECT @p, @doc_zhang, @dept_neuro, @r, order_row.id, 'CASE20261013-EXR-02', item.name, item.category, '2026-10-06 09:55:00', '演示病例检查结果摘要，非临床诊断。', '', '演示病例，非临床结论。', 'DEMO_CASE', NOW(6)
FROM exam_order order_row JOIN exam_item item ON item.id = order_row.exam_item_id
WHERE order_row.order_no = 'CASE20261013-EX-02' AND NOT EXISTS (SELECT 1 FROM exam_result WHERE exam_no = 'CASE20261013-EXR-02');

INSERT INTO lab_order (order_no, patient_id, doctor_id, department_id, registration_id, lab_item_id, clinical_diagnosis, purpose, remark, status, created_at, updated_at, completed_at)
SELECT 'CASE20261013-LB-02', @p, @doc_zhang, @dept_neuro, @r, item.id, '偏头痛', '评估血细胞指标', '演示病例检验', 'COMPLETED', NOW(6), NOW(6), '2026-10-06 10:10:00'
FROM lab_item item
WHERE item.name = '血常规' AND NOT EXISTS (SELECT 1 FROM lab_order WHERE order_no = 'CASE20261013-LB-02');
SET @lb = (SELECT id FROM lab_order WHERE order_no = 'CASE20261013-LB-02');

INSERT INTO lab_result (lab_no, patient_id, doctor_id, department_id, registration_id, lab_order_id, lab_item_name, sample_type, result_summary, abnormal_flags, doctor_interpretation, source, created_at)
SELECT 'CASE20261013-LBR-02', @p, @doc_zhang, @dept_neuro, @r, order_row.id, item.name, item.sample_type, '演示病例检验结果摘要，非临床结论。', '', '演示病例，非临床结论。', 'DEMO_CASE', NOW(6)
FROM lab_order order_row JOIN lab_item item ON item.id = order_row.lab_item_id
WHERE order_row.order_no = 'CASE20261013-LB-02' AND NOT EXISTS (SELECT 1 FROM lab_result WHERE lab_no = 'CASE20261013-LBR-02');

INSERT INTO prescription (patient_id, doctor_id, department_id, registration_id, prescription_no, diagnosis, status, created_at)
SELECT @p, @doc_zhang, @dept_neuro, @r, 'CASE20261013-RX-02', '偏头痛', 'DISPENSED', NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM prescription WHERE prescription_no = 'CASE20261013-RX-02');
SET @rx = (SELECT id FROM prescription WHERE prescription_no = 'CASE20261013-RX-02');

INSERT INTO prescription_item (prescription_id, drug_name, specification, dosage, frequency, usage_method, quantity, notes)
SELECT @rx, '对乙酰氨基酚片', '0.5g', '0.5g', '疼痛时', '口服', '6片', '演示病例用药'
WHERE @rx IS NOT NULL AND NOT EXISTS (SELECT 1 FROM prescription_item WHERE prescription_id = @rx AND drug_name = '对乙酰氨基酚片');

INSERT INTO pharmacy_transaction (prescription_id, patient_id, operator_account_id, transaction_type, drug_name, specification, quantity, before_stock, after_stock, remark, created_at)
SELECT @rx, @p, @pharm_op, 'DISPENSE', '对乙酰氨基酚片', '0.5g', 2, 20, 18, '演示病例发药记录，未扣减库存', NOW(6)
WHERE @rx IS NOT NULL AND NOT EXISTS (SELECT 1 FROM pharmacy_transaction WHERE prescription_id = @rx AND transaction_type = 'DISPENSE');

-- ---------------------------------------------------------------------------
-- 03 刘伟 演示患者胸闷甲 男 60 活动后胸闷3天 I10.x00 原发性高血压
-- ---------------------------------------------------------------------------
INSERT INTO patient (username, password_hash, name, phone, enabled, age, gender, allergy_history, profile_completed, password_login_enabled, created_at, updated_at)
SELECT 'case-demo-03', '$2a$10$CaseDemoNotForLogin000000000000000000000000000000', '演示患者胸闷甲', '17000001003', 1, 60, '男', '无药物过敏史', 1, 0, NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM patient WHERE username = 'case-demo-03');
SET @p = (SELECT id FROM patient WHERE username = 'case-demo-03');

INSERT INTO registration (registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, symptom_description, status, payment_method, payment_status, fee_amount, row_version, called_at, completed_at, created_at, updated_at)
SELECT 'CASE20261013-03', @p, @dept_cardio, @doc_liu, '2026-10-07', '09:00-09:30', '活动后胸闷3天', 'COMPLETED', '医保', 'PAID', 10.00, 0, '2026-10-07 09:00:00', '2026-10-07 09:30:00', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM registration WHERE registration_no = 'CASE20261013-03');
SET @r = (SELECT id FROM registration WHERE registration_no = 'CASE20261013-03');

INSERT INTO consultation_record (registration_id, patient_id, doctor_id, department_id, chief_complaint, present_illness, past_history, physical_exam, initial_diagnosis, note, status, created_at, updated_at)
SELECT @r, @p, @doc_liu, @dept_cardio, '活动后胸闷3天', '活动后胸闷3天，休息后缓解。', '无药物过敏史', '血压 150/95 mmHg，心率 80 次/分。', '原发性高血压', '演示病例，非临床诊断。', 'CONFIRMED', NOW(6), NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM consultation_record WHERE registration_id = @r);

INSERT INTO medical_record (patient_id, doctor_id, department_id, registration_id, chief_complaint, present_illness, past_history, physical_exam, diagnosis, treatment_advice, ai_generated, doctor_confirmed, diagnosis_code, diagnosis_code_system, visit_time, created_at)
SELECT @p, @doc_liu, @dept_cardio, @r, '活动后胸闷3天', '活动后胸闷3天。', '无药物过敏史', '血压 150/95 mmHg。', '原发性高血压', '完善心电图与心肌酶谱，控制血压。', 0, 1, 'I10.x00', 'ICD10_CN_CLINICAL_2.0', '2026-10-07 09:20:00', NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM medical_record WHERE registration_id = @r);

INSERT INTO exam_order (order_no, patient_id, doctor_id, department_id, registration_id, exam_item_id, clinical_diagnosis, purpose, remark, status, created_at, updated_at, completed_at)
SELECT 'CASE20261013-EX-03', @p, @doc_liu, @dept_cardio, @r, item.id, '原发性高血压', '评估心律及心肌缺血', '演示病例检查', 'COMPLETED', NOW(6), NOW(6), '2026-10-07 09:25:00'
FROM exam_item item
WHERE item.name = '心电图' AND NOT EXISTS (SELECT 1 FROM exam_order WHERE order_no = 'CASE20261013-EX-03');
SET @ex = (SELECT id FROM exam_order WHERE order_no = 'CASE20261013-EX-03');

INSERT INTO exam_result (patient_id, doctor_id, department_id, registration_id, exam_order_id, exam_no, exam_item, exam_type, exam_time, summary, abnormal_flags, doctor_interpretation, source, created_at)
SELECT @p, @doc_liu, @dept_cardio, @r, order_row.id, 'CASE20261013-EXR-03', item.name, item.category, '2026-10-07 09:25:00', '演示病例检查结果摘要，非临床诊断。', '', '演示病例，非临床结论。', 'DEMO_CASE', NOW(6)
FROM exam_order order_row JOIN exam_item item ON item.id = order_row.exam_item_id
WHERE order_row.order_no = 'CASE20261013-EX-03' AND NOT EXISTS (SELECT 1 FROM exam_result WHERE exam_no = 'CASE20261013-EXR-03');

INSERT INTO lab_order (order_no, patient_id, doctor_id, department_id, registration_id, lab_item_id, clinical_diagnosis, purpose, remark, status, created_at, updated_at, completed_at)
SELECT 'CASE20261013-LB-03', @p, @doc_liu, @dept_cardio, @r, item.id, '原发性高血压', '评估心肌损伤指标', '演示病例检验', 'COMPLETED', NOW(6), NOW(6), '2026-10-07 09:40:00'
FROM lab_item item
WHERE item.name = '心肌酶谱' AND NOT EXISTS (SELECT 1 FROM lab_order WHERE order_no = 'CASE20261013-LB-03');
SET @lb = (SELECT id FROM lab_order WHERE order_no = 'CASE20261013-LB-03');

INSERT INTO lab_result (lab_no, patient_id, doctor_id, department_id, registration_id, lab_order_id, lab_item_name, sample_type, result_summary, abnormal_flags, doctor_interpretation, source, created_at)
SELECT 'CASE20261013-LBR-03', @p, @doc_liu, @dept_cardio, @r, order_row.id, item.name, item.sample_type, '演示病例检验结果摘要，非临床结论。', '', '演示病例，非临床结论。', 'DEMO_CASE', NOW(6)
FROM lab_order order_row JOIN lab_item item ON item.id = order_row.lab_item_id
WHERE order_row.order_no = 'CASE20261013-LB-03' AND NOT EXISTS (SELECT 1 FROM lab_result WHERE lab_no = 'CASE20261013-LBR-03');

INSERT INTO prescription (patient_id, doctor_id, department_id, registration_id, prescription_no, diagnosis, status, created_at)
SELECT @p, @doc_liu, @dept_cardio, @r, 'CASE20261013-RX-03', '原发性高血压', 'DISPENSED', NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM prescription WHERE prescription_no = 'CASE20261013-RX-03');
SET @rx = (SELECT id FROM prescription WHERE prescription_no = 'CASE20261013-RX-03');

INSERT INTO prescription_item (prescription_id, drug_name, specification, dosage, frequency, usage_method, quantity, notes)
SELECT @rx, '苯磺酸氨氯地平片', '5mg', '5mg', '每日一次', '口服', '7片', '演示病例用药'
WHERE @rx IS NOT NULL AND NOT EXISTS (SELECT 1 FROM prescription_item WHERE prescription_id = @rx AND drug_name = '苯磺酸氨氯地平片');

INSERT INTO pharmacy_transaction (prescription_id, patient_id, operator_account_id, transaction_type, drug_name, specification, quantity, before_stock, after_stock, remark, created_at)
SELECT @rx, @p, @pharm_op, 'DISPENSE', '苯磺酸氨氯地平片', '5mg', 2, 20, 18, '演示病例发药记录，未扣减库存', NOW(6)
WHERE @rx IS NOT NULL AND NOT EXISTS (SELECT 1 FROM pharmacy_transaction WHERE prescription_id = @rx AND transaction_type = 'DISPENSE');

-- ---------------------------------------------------------------------------
-- 04 刘伟 演示患者心悸乙 女 72 心悸气短1周 I48.900 心房颤动
-- ---------------------------------------------------------------------------
INSERT INTO patient (username, password_hash, name, phone, enabled, age, gender, allergy_history, profile_completed, password_login_enabled, created_at, updated_at)
SELECT 'case-demo-04', '$2a$10$CaseDemoNotForLogin000000000000000000000000000000', '演示患者心悸乙', '17000001004', 1, 72, '女', '无药物过敏史', 1, 0, NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM patient WHERE username = 'case-demo-04');
SET @p = (SELECT id FROM patient WHERE username = 'case-demo-04');

INSERT INTO registration (registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, symptom_description, status, payment_method, payment_status, fee_amount, row_version, called_at, completed_at, created_at, updated_at)
SELECT 'CASE20261013-04', @p, @dept_cardio, @doc_liu, '2026-10-07', '09:30-10:00', '心悸气短1周', 'COMPLETED', '医保', 'PAID', 10.00, 0, '2026-10-07 09:30:00', '2026-10-07 10:00:00', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM registration WHERE registration_no = 'CASE20261013-04');
SET @r = (SELECT id FROM registration WHERE registration_no = 'CASE20261013-04');

INSERT INTO consultation_record (registration_id, patient_id, doctor_id, department_id, chief_complaint, present_illness, past_history, physical_exam, initial_diagnosis, note, status, created_at, updated_at)
SELECT @r, @p, @doc_liu, @dept_cardio, '心悸气短1周', '心悸气短1周，偶有心律不齐感。', '无药物过敏史', '心率 96 次/分，心律不齐。', '心房颤动', '演示病例，非临床诊断。', 'CONFIRMED', NOW(6), NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM consultation_record WHERE registration_id = @r);

INSERT INTO medical_record (patient_id, doctor_id, department_id, registration_id, chief_complaint, present_illness, past_history, physical_exam, diagnosis, treatment_advice, ai_generated, doctor_confirmed, diagnosis_code, diagnosis_code_system, visit_time, created_at)
SELECT @p, @doc_liu, @dept_cardio, @r, '心悸气短1周', '心悸气短1周。', '无药物过敏史', '心率 96 次/分，心律不齐。', '心房颤动', '完善动态心电图与凝血四项。', 0, 1, 'I48.900', 'ICD10_CN_CLINICAL_2.0', '2026-10-07 09:50:00', NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM medical_record WHERE registration_id = @r);

INSERT INTO exam_order (order_no, patient_id, doctor_id, department_id, registration_id, exam_item_id, clinical_diagnosis, purpose, remark, status, created_at, updated_at, completed_at)
SELECT 'CASE20261013-EX-04', @p, @doc_liu, @dept_cardio, @r, item.id, '心房颤动', '评估心律及节律', '演示病例检查', 'COMPLETED', NOW(6), NOW(6), '2026-10-07 09:55:00'
FROM exam_item item
WHERE item.name = '动态心电图' AND NOT EXISTS (SELECT 1 FROM exam_order WHERE order_no = 'CASE20261013-EX-04');
SET @ex = (SELECT id FROM exam_order WHERE order_no = 'CASE20261013-EX-04');

INSERT INTO exam_result (patient_id, doctor_id, department_id, registration_id, exam_order_id, exam_no, exam_item, exam_type, exam_time, summary, abnormal_flags, doctor_interpretation, source, created_at)
SELECT @p, @doc_liu, @dept_cardio, @r, order_row.id, 'CASE20261013-EXR-04', item.name, item.category, '2026-10-07 09:55:00', '演示病例检查结果摘要，非临床诊断。', '', '演示病例，非临床结论。', 'DEMO_CASE', NOW(6)
FROM exam_order order_row JOIN exam_item item ON item.id = order_row.exam_item_id
WHERE order_row.order_no = 'CASE20261013-EX-04' AND NOT EXISTS (SELECT 1 FROM exam_result WHERE exam_no = 'CASE20261013-EXR-04');

INSERT INTO lab_order (order_no, patient_id, doctor_id, department_id, registration_id, lab_item_id, clinical_diagnosis, purpose, remark, status, created_at, updated_at, completed_at)
SELECT 'CASE20261013-LB-04', @p, @doc_liu, @dept_cardio, @r, item.id, '心房颤动', '评估凝血功能', '演示病例检验', 'COMPLETED', NOW(6), NOW(6), '2026-10-07 10:10:00'
FROM lab_item item
WHERE item.name = '凝血四项' AND NOT EXISTS (SELECT 1 FROM lab_order WHERE order_no = 'CASE20261013-LB-04');
SET @lb = (SELECT id FROM lab_order WHERE order_no = 'CASE20261013-LB-04');

INSERT INTO lab_result (lab_no, patient_id, doctor_id, department_id, registration_id, lab_order_id, lab_item_name, sample_type, result_summary, abnormal_flags, doctor_interpretation, source, created_at)
SELECT 'CASE20261013-LBR-04', @p, @doc_liu, @dept_cardio, @r, order_row.id, item.name, item.sample_type, '演示病例检验结果摘要，非临床结论。', '', '演示病例，非临床结论。', 'DEMO_CASE', NOW(6)
FROM lab_order order_row JOIN lab_item item ON item.id = order_row.lab_item_id
WHERE order_row.order_no = 'CASE20261013-LB-04' AND NOT EXISTS (SELECT 1 FROM lab_result WHERE lab_no = 'CASE20261013-LBR-04');

INSERT INTO prescription (patient_id, doctor_id, department_id, registration_id, prescription_no, diagnosis, status, created_at)
SELECT @p, @doc_liu, @dept_cardio, @r, 'CASE20261013-RX-04', '心房颤动', 'DISPENSED', NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM prescription WHERE prescription_no = 'CASE20261013-RX-04');
SET @rx = (SELECT id FROM prescription WHERE prescription_no = 'CASE20261013-RX-04');

INSERT INTO prescription_item (prescription_id, drug_name, specification, dosage, frequency, usage_method, quantity, notes)
SELECT @rx, '琥珀酸美托洛尔缓释片', '47.5mg', '47.5mg', '每日一次', '口服', '7片', '演示病例用药'
WHERE @rx IS NOT NULL AND NOT EXISTS (SELECT 1 FROM prescription_item WHERE prescription_id = @rx AND drug_name = '琥珀酸美托洛尔缓释片');

INSERT INTO pharmacy_transaction (prescription_id, patient_id, operator_account_id, transaction_type, drug_name, specification, quantity, before_stock, after_stock, remark, created_at)
SELECT @rx, @p, @pharm_op, 'DISPENSE', '琥珀酸美托洛尔缓释片', '47.5mg', 2, 20, 18, '演示病例发药记录，未扣减库存', NOW(6)
WHERE @rx IS NOT NULL AND NOT EXISTS (SELECT 1 FROM pharmacy_transaction WHERE prescription_id = @rx AND transaction_type = 'DISPENSE');

-- ---------------------------------------------------------------------------
-- 05 陈芳 演示患者咳嗽甲 男 48 发热咳嗽4天 J18.900 肺炎
-- ---------------------------------------------------------------------------
INSERT INTO patient (username, password_hash, name, phone, enabled, age, gender, allergy_history, profile_completed, password_login_enabled, created_at, updated_at)
SELECT 'case-demo-05', '$2a$10$CaseDemoNotForLogin000000000000000000000000000000', '演示患者咳嗽甲', '17000001005', 1, 48, '男', '无药物过敏史', 1, 0, NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM patient WHERE username = 'case-demo-05');
SET @p = (SELECT id FROM patient WHERE username = 'case-demo-05');

INSERT INTO registration (registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, symptom_description, status, payment_method, payment_status, fee_amount, row_version, called_at, completed_at, created_at, updated_at)
SELECT 'CASE20261013-05', @p, @dept_resp, @doc_chen, '2026-10-08', '09:00-09:30', '发热咳嗽4天', 'COMPLETED', '医保', 'PAID', 10.00, 0, '2026-10-08 09:00:00', '2026-10-08 09:30:00', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM registration WHERE registration_no = 'CASE20261013-05');
SET @r = (SELECT id FROM registration WHERE registration_no = 'CASE20261013-05');

INSERT INTO consultation_record (registration_id, patient_id, doctor_id, department_id, chief_complaint, present_illness, past_history, physical_exam, initial_diagnosis, note, status, created_at, updated_at)
SELECT @r, @p, @doc_chen, @dept_resp, '发热咳嗽4天', '发热咳嗽4天，伴咳痰。', '无药物过敏史', '体温 38.2℃，双肺呼吸音粗。', '肺炎', '演示病例，非临床诊断。', 'CONFIRMED', NOW(6), NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM consultation_record WHERE registration_id = @r);

INSERT INTO medical_record (patient_id, doctor_id, department_id, registration_id, chief_complaint, present_illness, past_history, physical_exam, diagnosis, treatment_advice, ai_generated, doctor_confirmed, diagnosis_code, diagnosis_code_system, visit_time, created_at)
SELECT @p, @doc_chen, @dept_resp, @r, '发热咳嗽4天', '发热咳嗽4天。', '无药物过敏史', '体温 38.2℃。', '肺炎', '完善胸部 X 线正位与 C 反应蛋白。', 0, 1, 'J18.900', 'ICD10_CN_CLINICAL_2.0', '2026-10-08 09:20:00', NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM medical_record WHERE registration_id = @r);

INSERT INTO exam_order (order_no, patient_id, doctor_id, department_id, registration_id, exam_item_id, clinical_diagnosis, purpose, remark, status, created_at, updated_at, completed_at)
SELECT 'CASE20261013-EX-05', @p, @doc_chen, @dept_resp, @r, item.id, '肺炎', '评估肺部感染', '演示病例检查', 'COMPLETED', NOW(6), NOW(6), '2026-10-08 09:25:00'
FROM exam_item item
WHERE item.name = '胸部 X 线正位' AND NOT EXISTS (SELECT 1 FROM exam_order WHERE order_no = 'CASE20261013-EX-05');
SET @ex = (SELECT id FROM exam_order WHERE order_no = 'CASE20261013-EX-05');

INSERT INTO exam_result (patient_id, doctor_id, department_id, registration_id, exam_order_id, exam_no, exam_item, exam_type, exam_time, summary, abnormal_flags, doctor_interpretation, source, created_at)
SELECT @p, @doc_chen, @dept_resp, @r, order_row.id, 'CASE20261013-EXR-05', item.name, item.category, '2026-10-08 09:25:00', '演示病例检查结果摘要，非临床诊断。', '', '演示病例，非临床结论。', 'DEMO_CASE', NOW(6)
FROM exam_order order_row JOIN exam_item item ON item.id = order_row.exam_item_id
WHERE order_row.order_no = 'CASE20261013-EX-05' AND NOT EXISTS (SELECT 1 FROM exam_result WHERE exam_no = 'CASE20261013-EXR-05');

INSERT INTO lab_order (order_no, patient_id, doctor_id, department_id, registration_id, lab_item_id, clinical_diagnosis, purpose, remark, status, created_at, updated_at, completed_at)
SELECT 'CASE20261013-LB-05', @p, @doc_chen, @dept_resp, @r, item.id, '肺炎', '评估炎症指标', '演示病例检验', 'COMPLETED', NOW(6), NOW(6), '2026-10-08 09:40:00'
FROM lab_item item
WHERE item.name = 'C 反应蛋白' AND NOT EXISTS (SELECT 1 FROM lab_order WHERE order_no = 'CASE20261013-LB-05');
SET @lb = (SELECT id FROM lab_order WHERE order_no = 'CASE20261013-LB-05');

INSERT INTO lab_result (lab_no, patient_id, doctor_id, department_id, registration_id, lab_order_id, lab_item_name, sample_type, result_summary, abnormal_flags, doctor_interpretation, source, created_at)
SELECT 'CASE20261013-LBR-05', @p, @doc_chen, @dept_resp, @r, order_row.id, item.name, item.sample_type, '演示病例检验结果摘要，非临床结论。', '', '演示病例，非临床结论。', 'DEMO_CASE', NOW(6)
FROM lab_order order_row JOIN lab_item item ON item.id = order_row.lab_item_id
WHERE order_row.order_no = 'CASE20261013-LB-05' AND NOT EXISTS (SELECT 1 FROM lab_result WHERE lab_no = 'CASE20261013-LBR-05');

INSERT INTO prescription (patient_id, doctor_id, department_id, registration_id, prescription_no, diagnosis, status, created_at)
SELECT @p, @doc_chen, @dept_resp, @r, 'CASE20261013-RX-05', '肺炎', 'DISPENSED', NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM prescription WHERE prescription_no = 'CASE20261013-RX-05');
SET @rx = (SELECT id FROM prescription WHERE prescription_no = 'CASE20261013-RX-05');

INSERT INTO prescription_item (prescription_id, drug_name, specification, dosage, frequency, usage_method, quantity, notes)
SELECT @rx, '盐酸氨溴索片', '30mg', '30mg', '每日三次', '口服', '18片', '演示病例用药'
WHERE @rx IS NOT NULL AND NOT EXISTS (SELECT 1 FROM prescription_item WHERE prescription_id = @rx AND drug_name = '盐酸氨溴索片');

INSERT INTO pharmacy_transaction (prescription_id, patient_id, operator_account_id, transaction_type, drug_name, specification, quantity, before_stock, after_stock, remark, created_at)
SELECT @rx, @p, @pharm_op, 'DISPENSE', '盐酸氨溴索片', '30mg', 2, 20, 18, '演示病例发药记录，未扣减库存', NOW(6)
WHERE @rx IS NOT NULL AND NOT EXISTS (SELECT 1 FROM pharmacy_transaction WHERE prescription_id = @rx AND transaction_type = 'DISPENSE');

-- ---------------------------------------------------------------------------
-- 06 陈芳 演示患者气促乙 女 62 活动后气促2年 J44.900 慢性阻塞性肺病
-- ---------------------------------------------------------------------------
INSERT INTO patient (username, password_hash, name, phone, enabled, age, gender, allergy_history, profile_completed, password_login_enabled, created_at, updated_at)
SELECT 'case-demo-06', '$2a$10$CaseDemoNotForLogin000000000000000000000000000000', '演示患者气促乙', '17000001006', 1, 62, '女', '无药物过敏史', 1, 0, NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM patient WHERE username = 'case-demo-06');
SET @p = (SELECT id FROM patient WHERE username = 'case-demo-06');

INSERT INTO registration (registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, symptom_description, status, payment_method, payment_status, fee_amount, row_version, called_at, completed_at, created_at, updated_at)
SELECT 'CASE20261013-06', @p, @dept_resp, @doc_chen, '2026-10-08', '09:30-10:00', '活动后气促2年', 'COMPLETED', '医保', 'PAID', 10.00, 0, '2026-10-08 09:30:00', '2026-10-08 10:00:00', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM registration WHERE registration_no = 'CASE20261013-06');
SET @r = (SELECT id FROM registration WHERE registration_no = 'CASE20261013-06');

INSERT INTO consultation_record (registration_id, patient_id, doctor_id, department_id, chief_complaint, present_illness, past_history, physical_exam, initial_diagnosis, note, status, created_at, updated_at)
SELECT @r, @p, @doc_chen, @dept_resp, '活动后气促2年', '活动后气促2年，逐年加重。', '无药物过敏史', '双肺呼吸音减弱。', '慢性阻塞性肺病', '演示病例，非临床诊断。', 'CONFIRMED', NOW(6), NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM consultation_record WHERE registration_id = @r);

INSERT INTO medical_record (patient_id, doctor_id, department_id, registration_id, chief_complaint, present_illness, past_history, physical_exam, diagnosis, treatment_advice, ai_generated, doctor_confirmed, diagnosis_code, diagnosis_code_system, visit_time, created_at)
SELECT @p, @doc_chen, @dept_resp, @r, '活动后气促2年', '活动后气促2年。', '无药物过敏史', '双肺呼吸音减弱。', '慢性阻塞性肺病', '完善肺功能检查与血常规。', 0, 1, 'J44.900', 'ICD10_CN_CLINICAL_2.0', '2026-10-08 09:50:00', NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM medical_record WHERE registration_id = @r);

INSERT INTO exam_order (order_no, patient_id, doctor_id, department_id, registration_id, exam_item_id, clinical_diagnosis, purpose, remark, status, created_at, updated_at, completed_at)
SELECT 'CASE20261013-EX-06', @p, @doc_chen, @dept_resp, @r, item.id, '慢性阻塞性肺病', '评估肺通气功能', '演示病例检查', 'COMPLETED', NOW(6), NOW(6), '2026-10-08 09:55:00'
FROM exam_item item
WHERE item.name = '肺功能检查' AND NOT EXISTS (SELECT 1 FROM exam_order WHERE order_no = 'CASE20261013-EX-06');
SET @ex = (SELECT id FROM exam_order WHERE order_no = 'CASE20261013-EX-06');

INSERT INTO exam_result (patient_id, doctor_id, department_id, registration_id, exam_order_id, exam_no, exam_item, exam_type, exam_time, summary, abnormal_flags, doctor_interpretation, source, created_at)
SELECT @p, @doc_chen, @dept_resp, @r, order_row.id, 'CASE20261013-EXR-06', item.name, item.category, '2026-10-08 09:55:00', '演示病例检查结果摘要，非临床诊断。', '', '演示病例，非临床结论。', 'DEMO_CASE', NOW(6)
FROM exam_order order_row JOIN exam_item item ON item.id = order_row.exam_item_id
WHERE order_row.order_no = 'CASE20261013-EX-06' AND NOT EXISTS (SELECT 1 FROM exam_result WHERE exam_no = 'CASE20261013-EXR-06');

INSERT INTO lab_order (order_no, patient_id, doctor_id, department_id, registration_id, lab_item_id, clinical_diagnosis, purpose, remark, status, created_at, updated_at, completed_at)
SELECT 'CASE20261013-LB-06', @p, @doc_chen, @dept_resp, @r, item.id, '慢性阻塞性肺病', '评估血细胞指标', '演示病例检验', 'COMPLETED', NOW(6), NOW(6), '2026-10-08 10:10:00'
FROM lab_item item
WHERE item.name = '血常规' AND NOT EXISTS (SELECT 1 FROM lab_order WHERE order_no = 'CASE20261013-LB-06');
SET @lb = (SELECT id FROM lab_order WHERE order_no = 'CASE20261013-LB-06');

INSERT INTO lab_result (lab_no, patient_id, doctor_id, department_id, registration_id, lab_order_id, lab_item_name, sample_type, result_summary, abnormal_flags, doctor_interpretation, source, created_at)
SELECT 'CASE20261013-LBR-06', @p, @doc_chen, @dept_resp, @r, order_row.id, item.name, item.sample_type, '演示病例检验结果摘要，非临床结论。', '', '演示病例，非临床结论。', 'DEMO_CASE', NOW(6)
FROM lab_order order_row JOIN lab_item item ON item.id = order_row.lab_item_id
WHERE order_row.order_no = 'CASE20261013-LB-06' AND NOT EXISTS (SELECT 1 FROM lab_result WHERE lab_no = 'CASE20261013-LBR-06');

INSERT INTO prescription (patient_id, doctor_id, department_id, registration_id, prescription_no, diagnosis, status, created_at)
SELECT @p, @doc_chen, @dept_resp, @r, 'CASE20261013-RX-06', '慢性阻塞性肺病', 'DISPENSED', NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM prescription WHERE prescription_no = 'CASE20261013-RX-06');
SET @rx = (SELECT id FROM prescription WHERE prescription_no = 'CASE20261013-RX-06');

INSERT INTO prescription_item (prescription_id, drug_name, specification, dosage, frequency, usage_method, quantity, notes)
SELECT @rx, '盐酸氨溴索片', '30mg', '30mg', '每日三次', '口服', '18片', '演示病例用药'
WHERE @rx IS NOT NULL AND NOT EXISTS (SELECT 1 FROM prescription_item WHERE prescription_id = @rx AND drug_name = '盐酸氨溴索片');

INSERT INTO pharmacy_transaction (prescription_id, patient_id, operator_account_id, transaction_type, drug_name, specification, quantity, before_stock, after_stock, remark, created_at)
SELECT @rx, @p, @pharm_op, 'DISPENSE', '盐酸氨溴索片', '30mg', 2, 20, 18, '演示病例发药记录，未扣减库存', NOW(6)
WHERE @rx IS NOT NULL AND NOT EXISTS (SELECT 1 FROM pharmacy_transaction WHERE prescription_id = @rx AND transaction_type = 'DISPENSE');

-- ---------------------------------------------------------------------------
-- 07 孙丽 演示患者反酸甲 男 45 反酸烧心2周 K21.900 胃食管反流病
-- ---------------------------------------------------------------------------
INSERT INTO patient (username, password_hash, name, phone, enabled, age, gender, allergy_history, profile_completed, password_login_enabled, created_at, updated_at)
SELECT 'case-demo-07', '$2a$10$CaseDemoNotForLogin000000000000000000000000000000', '演示患者反酸甲', '17000001007', 1, 45, '男', '无药物过敏史', 1, 0, NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM patient WHERE username = 'case-demo-07');
SET @p = (SELECT id FROM patient WHERE username = 'case-demo-07');

INSERT INTO registration (registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, symptom_description, status, payment_method, payment_status, fee_amount, row_version, called_at, completed_at, created_at, updated_at)
SELECT 'CASE20261013-07', @p, @dept_gastro, @doc_sun, '2026-10-09', '09:00-09:30', '反酸烧心2周', 'COMPLETED', '医保', 'PAID', 10.00, 0, '2026-10-09 09:00:00', '2026-10-09 09:30:00', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM registration WHERE registration_no = 'CASE20261013-07');
SET @r = (SELECT id FROM registration WHERE registration_no = 'CASE20261013-07');

INSERT INTO consultation_record (registration_id, patient_id, doctor_id, department_id, chief_complaint, present_illness, past_history, physical_exam, initial_diagnosis, note, status, created_at, updated_at)
SELECT @r, @p, @doc_sun, @dept_gastro, '反酸烧心2周', '反酸烧心2周，餐后明显。', '无药物过敏史', '腹部平软，无明显压痛。', '胃食管反流病', '演示病例，非临床诊断。', 'CONFIRMED', NOW(6), NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM consultation_record WHERE registration_id = @r);

INSERT INTO medical_record (patient_id, doctor_id, department_id, registration_id, chief_complaint, present_illness, past_history, physical_exam, diagnosis, treatment_advice, ai_generated, doctor_confirmed, diagnosis_code, diagnosis_code_system, visit_time, created_at)
SELECT @p, @doc_sun, @dept_gastro, @r, '反酸烧心2周', '反酸烧心2周。', '无药物过敏史', '腹部平软。', '胃食管反流病', '完善胃镜检查与幽门螺杆菌检测。', 0, 1, 'K21.900', 'ICD10_CN_CLINICAL_2.0', '2026-10-09 09:20:00', NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM medical_record WHERE registration_id = @r);

INSERT INTO exam_order (order_no, patient_id, doctor_id, department_id, registration_id, exam_item_id, clinical_diagnosis, purpose, remark, status, created_at, updated_at, completed_at)
SELECT 'CASE20261013-EX-07', @p, @doc_sun, @dept_gastro, @r, item.id, '胃食管反流病', '评估上消化道黏膜', '演示病例检查', 'COMPLETED', NOW(6), NOW(6), '2026-10-09 09:25:00'
FROM exam_item item
WHERE item.name = '胃镜检查' AND NOT EXISTS (SELECT 1 FROM exam_order WHERE order_no = 'CASE20261013-EX-07');
SET @ex = (SELECT id FROM exam_order WHERE order_no = 'CASE20261013-EX-07');

INSERT INTO exam_result (patient_id, doctor_id, department_id, registration_id, exam_order_id, exam_no, exam_item, exam_type, exam_time, summary, abnormal_flags, doctor_interpretation, source, created_at)
SELECT @p, @doc_sun, @dept_gastro, @r, order_row.id, 'CASE20261013-EXR-07', item.name, item.category, '2026-10-09 09:25:00', '演示病例检查结果摘要，非临床诊断。', '', '演示病例，非临床结论。', 'DEMO_CASE', NOW(6)
FROM exam_order order_row JOIN exam_item item ON item.id = order_row.exam_item_id
WHERE order_row.order_no = 'CASE20261013-EX-07' AND NOT EXISTS (SELECT 1 FROM exam_result WHERE exam_no = 'CASE20261013-EXR-07');

INSERT INTO lab_order (order_no, patient_id, doctor_id, department_id, registration_id, lab_item_id, clinical_diagnosis, purpose, remark, status, created_at, updated_at, completed_at)
SELECT 'CASE20261013-LB-07', @p, @doc_sun, @dept_gastro, @r, item.id, '胃食管反流病', '筛查幽门螺杆菌感染', '演示病例检验', 'COMPLETED', NOW(6), NOW(6), '2026-10-09 09:40:00'
FROM lab_item item
WHERE item.name = '幽门螺杆菌检测' AND NOT EXISTS (SELECT 1 FROM lab_order WHERE order_no = 'CASE20261013-LB-07');
SET @lb = (SELECT id FROM lab_order WHERE order_no = 'CASE20261013-LB-07');

INSERT INTO lab_result (lab_no, patient_id, doctor_id, department_id, registration_id, lab_order_id, lab_item_name, sample_type, result_summary, abnormal_flags, doctor_interpretation, source, created_at)
SELECT 'CASE20261013-LBR-07', @p, @doc_sun, @dept_gastro, @r, order_row.id, item.name, item.sample_type, '演示病例检验结果摘要，非临床结论。', '', '演示病例，非临床结论。', 'DEMO_CASE', NOW(6)
FROM lab_order order_row JOIN lab_item item ON item.id = order_row.lab_item_id
WHERE order_row.order_no = 'CASE20261013-LB-07' AND NOT EXISTS (SELECT 1 FROM lab_result WHERE lab_no = 'CASE20261013-LBR-07');

INSERT INTO prescription (patient_id, doctor_id, department_id, registration_id, prescription_no, diagnosis, status, created_at)
SELECT @p, @doc_sun, @dept_gastro, @r, 'CASE20261013-RX-07', '胃食管反流病', 'DISPENSED', NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM prescription WHERE prescription_no = 'CASE20261013-RX-07');
SET @rx = (SELECT id FROM prescription WHERE prescription_no = 'CASE20261013-RX-07');

INSERT INTO prescription_item (prescription_id, drug_name, specification, dosage, frequency, usage_method, quantity, notes)
SELECT @rx, '奥美拉唑肠溶胶囊', '20mg', '20mg', '每日一次', '口服', '14粒', '演示病例用药'
WHERE @rx IS NOT NULL AND NOT EXISTS (SELECT 1 FROM prescription_item WHERE prescription_id = @rx AND drug_name = '奥美拉唑肠溶胶囊');

INSERT INTO pharmacy_transaction (prescription_id, patient_id, operator_account_id, transaction_type, drug_name, specification, quantity, before_stock, after_stock, remark, created_at)
SELECT @rx, @p, @pharm_op, 'DISPENSE', '奥美拉唑肠溶胶囊', '20mg', 2, 20, 18, '演示病例发药记录，未扣减库存', NOW(6)
WHERE @rx IS NOT NULL AND NOT EXISTS (SELECT 1 FROM pharmacy_transaction WHERE prescription_id = @rx AND transaction_type = 'DISPENSE');

-- ---------------------------------------------------------------------------
-- 08 孙丽 演示患者腹痛乙 女 38 右上腹隐痛1周 K76.000 脂肪肝
-- ---------------------------------------------------------------------------
INSERT INTO patient (username, password_hash, name, phone, enabled, age, gender, allergy_history, profile_completed, password_login_enabled, created_at, updated_at)
SELECT 'case-demo-08', '$2a$10$CaseDemoNotForLogin000000000000000000000000000000', '演示患者腹痛乙', '17000001008', 1, 38, '女', '无药物过敏史', 1, 0, NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM patient WHERE username = 'case-demo-08');
SET @p = (SELECT id FROM patient WHERE username = 'case-demo-08');

INSERT INTO registration (registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, symptom_description, status, payment_method, payment_status, fee_amount, row_version, called_at, completed_at, created_at, updated_at)
SELECT 'CASE20261013-08', @p, @dept_gastro, @doc_sun, '2026-10-09', '09:30-10:00', '右上腹隐痛1周', 'COMPLETED', '医保', 'PAID', 10.00, 0, '2026-10-09 09:30:00', '2026-10-09 10:00:00', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM registration WHERE registration_no = 'CASE20261013-08');
SET @r = (SELECT id FROM registration WHERE registration_no = 'CASE20261013-08');

INSERT INTO consultation_record (registration_id, patient_id, doctor_id, department_id, chief_complaint, present_illness, past_history, physical_exam, initial_diagnosis, note, status, created_at, updated_at)
SELECT @r, @p, @doc_sun, @dept_gastro, '右上腹隐痛1周', '右上腹隐痛1周，无放射痛。', '无药物过敏史', '右上腹轻压痛，无反跳痛。', '脂肪肝', '演示病例，非临床诊断。', 'CONFIRMED', NOW(6), NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM consultation_record WHERE registration_id = @r);

INSERT INTO medical_record (patient_id, doctor_id, department_id, registration_id, chief_complaint, present_illness, past_history, physical_exam, diagnosis, treatment_advice, ai_generated, doctor_confirmed, diagnosis_code, diagnosis_code_system, visit_time, created_at)
SELECT @p, @doc_sun, @dept_gastro, @r, '右上腹隐痛1周', '右上腹隐痛1周。', '无药物过敏史', '右上腹轻压痛。', '脂肪肝', '完善腹部 CT 平扫与肝功能全套。', 0, 1, 'K76.000', 'ICD10_CN_CLINICAL_2.0', '2026-10-09 09:50:00', NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM medical_record WHERE registration_id = @r);

INSERT INTO exam_order (order_no, patient_id, doctor_id, department_id, registration_id, exam_item_id, clinical_diagnosis, purpose, remark, status, created_at, updated_at, completed_at)
SELECT 'CASE20261013-EX-08', @p, @doc_sun, @dept_gastro, @r, item.id, '脂肪肝', '评估肝脏结构', '演示病例检查', 'COMPLETED', NOW(6), NOW(6), '2026-10-09 09:55:00'
FROM exam_item item
WHERE item.name = '腹部 CT 平扫' AND NOT EXISTS (SELECT 1 FROM exam_order WHERE order_no = 'CASE20261013-EX-08');
SET @ex = (SELECT id FROM exam_order WHERE order_no = 'CASE20261013-EX-08');

INSERT INTO exam_result (patient_id, doctor_id, department_id, registration_id, exam_order_id, exam_no, exam_item, exam_type, exam_time, summary, abnormal_flags, doctor_interpretation, source, created_at)
SELECT @p, @doc_sun, @dept_gastro, @r, order_row.id, 'CASE20261013-EXR-08', item.name, item.category, '2026-10-09 09:55:00', '演示病例检查结果摘要，非临床诊断。', '', '演示病例，非临床结论。', 'DEMO_CASE', NOW(6)
FROM exam_order order_row JOIN exam_item item ON item.id = order_row.exam_item_id
WHERE order_row.order_no = 'CASE20261013-EX-08' AND NOT EXISTS (SELECT 1 FROM exam_result WHERE exam_no = 'CASE20261013-EXR-08');

INSERT INTO lab_order (order_no, patient_id, doctor_id, department_id, registration_id, lab_item_id, clinical_diagnosis, purpose, remark, status, created_at, updated_at, completed_at)
SELECT 'CASE20261013-LB-08', @p, @doc_sun, @dept_gastro, @r, item.id, '脂肪肝', '评估肝功能', '演示病例检验', 'COMPLETED', NOW(6), NOW(6), '2026-10-09 10:10:00'
FROM lab_item item
WHERE item.name = '肝功能全套' AND NOT EXISTS (SELECT 1 FROM lab_order WHERE order_no = 'CASE20261013-LB-08');
SET @lb = (SELECT id FROM lab_order WHERE order_no = 'CASE20261013-LB-08');

INSERT INTO lab_result (lab_no, patient_id, doctor_id, department_id, registration_id, lab_order_id, lab_item_name, sample_type, result_summary, abnormal_flags, doctor_interpretation, source, created_at)
SELECT 'CASE20261013-LBR-08', @p, @doc_sun, @dept_gastro, @r, order_row.id, item.name, item.sample_type, '演示病例检验结果摘要，非临床结论。', '', '演示病例，非临床结论。', 'DEMO_CASE', NOW(6)
FROM lab_order order_row JOIN lab_item item ON item.id = order_row.lab_item_id
WHERE order_row.order_no = 'CASE20261013-LB-08' AND NOT EXISTS (SELECT 1 FROM lab_result WHERE lab_no = 'CASE20261013-LBR-08');

INSERT INTO prescription (patient_id, doctor_id, department_id, registration_id, prescription_no, diagnosis, status, created_at)
SELECT @p, @doc_sun, @dept_gastro, @r, 'CASE20261013-RX-08', '脂肪肝', 'DISPENSED', NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM prescription WHERE prescription_no = 'CASE20261013-RX-08');
SET @rx = (SELECT id FROM prescription WHERE prescription_no = 'CASE20261013-RX-08');

INSERT INTO prescription_item (prescription_id, drug_name, specification, dosage, frequency, usage_method, quantity, notes)
SELECT @rx, '水飞蓟宾胶囊', '35mg', '35mg', '每日三次', '口服', '18粒', '演示病例用药'
WHERE @rx IS NOT NULL AND NOT EXISTS (SELECT 1 FROM prescription_item WHERE prescription_id = @rx AND drug_name = '水飞蓟宾胶囊');

INSERT INTO pharmacy_transaction (prescription_id, patient_id, operator_account_id, transaction_type, drug_name, specification, quantity, before_stock, after_stock, remark, created_at)
SELECT @rx, @p, @pharm_op, 'DISPENSE', '水飞蓟宾胶囊', '35mg', 2, 20, 18, '演示病例发药记录，未扣减库存', NOW(6)
WHERE @rx IS NOT NULL AND NOT EXISTS (SELECT 1 FROM pharmacy_transaction WHERE prescription_id = @rx AND transaction_type = 'DISPENSE');

-- ---------------------------------------------------------------------------
-- 09 周平 演示患者头晕甲 男 58 头晕伴血压升高 I10.x00 原发性高血压
-- ---------------------------------------------------------------------------
INSERT INTO patient (username, password_hash, name, phone, enabled, age, gender, allergy_history, profile_completed, password_login_enabled, created_at, updated_at)
SELECT 'case-demo-09', '$2a$10$CaseDemoNotForLogin000000000000000000000000000000', '演示患者头晕甲', '17000001009', 1, 58, '男', '无药物过敏史', 1, 0, NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM patient WHERE username = 'case-demo-09');
SET @p = (SELECT id FROM patient WHERE username = 'case-demo-09');

INSERT INTO registration (registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, symptom_description, status, payment_method, payment_status, fee_amount, row_version, called_at, completed_at, created_at, updated_at)
SELECT 'CASE20261013-09', @p, @dept_general, @doc_zhou, '2026-10-10', '09:00-09:30', '头晕伴血压升高', 'COMPLETED', '医保', 'PAID', 10.00, 0, '2026-10-10 09:00:00', '2026-10-10 09:30:00', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM registration WHERE registration_no = 'CASE20261013-09');
SET @r = (SELECT id FROM registration WHERE registration_no = 'CASE20261013-09');

INSERT INTO consultation_record (registration_id, patient_id, doctor_id, department_id, chief_complaint, present_illness, past_history, physical_exam, initial_diagnosis, note, status, created_at, updated_at)
SELECT @r, @p, @doc_zhou, @dept_general, '头晕伴血压升高', '头晕伴血压升高，无眩晕。', '无药物过敏史', '血压 158/98 mmHg。', '原发性高血压', '演示病例，非临床诊断。', 'CONFIRMED', NOW(6), NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM consultation_record WHERE registration_id = @r);

INSERT INTO medical_record (patient_id, doctor_id, department_id, registration_id, chief_complaint, present_illness, past_history, physical_exam, diagnosis, treatment_advice, ai_generated, doctor_confirmed, diagnosis_code, diagnosis_code_system, visit_time, created_at)
SELECT @p, @doc_zhou, @dept_general, @r, '头晕伴血压升高', '头晕伴血压升高。', '无药物过敏史', '血压 158/98 mmHg。', '原发性高血压', '完善头颅 CT 与血糖，控制血压。', 0, 1, 'I10.x00', 'ICD10_CN_CLINICAL_2.0', '2026-10-10 09:20:00', NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM medical_record WHERE registration_id = @r);

INSERT INTO exam_order (order_no, patient_id, doctor_id, department_id, registration_id, exam_item_id, clinical_diagnosis, purpose, remark, status, created_at, updated_at, completed_at)
SELECT 'CASE20261013-EX-09', @p, @doc_zhou, @dept_general, @r, item.id, '原发性高血压', '评估颅内情况', '演示病例检查', 'COMPLETED', NOW(6), NOW(6), '2026-10-10 09:25:00'
FROM exam_item item
WHERE item.name = '头颅 CT' AND NOT EXISTS (SELECT 1 FROM exam_order WHERE order_no = 'CASE20261013-EX-09');
SET @ex = (SELECT id FROM exam_order WHERE order_no = 'CASE20261013-EX-09');

INSERT INTO exam_result (patient_id, doctor_id, department_id, registration_id, exam_order_id, exam_no, exam_item, exam_type, exam_time, summary, abnormal_flags, doctor_interpretation, source, created_at)
SELECT @p, @doc_zhou, @dept_general, @r, order_row.id, 'CASE20261013-EXR-09', item.name, item.category, '2026-10-10 09:25:00', '演示病例检查结果摘要，非临床诊断。', '', '演示病例，非临床结论。', 'DEMO_CASE', NOW(6)
FROM exam_order order_row JOIN exam_item item ON item.id = order_row.exam_item_id
WHERE order_row.order_no = 'CASE20261013-EX-09' AND NOT EXISTS (SELECT 1 FROM exam_result WHERE exam_no = 'CASE20261013-EXR-09');

INSERT INTO lab_order (order_no, patient_id, doctor_id, department_id, registration_id, lab_item_id, clinical_diagnosis, purpose, remark, status, created_at, updated_at, completed_at)
SELECT 'CASE20261013-LB-09', @p, @doc_zhou, @dept_general, @r, item.id, '原发性高血压', '评估血糖指标', '演示病例检验', 'COMPLETED', NOW(6), NOW(6), '2026-10-10 09:40:00'
FROM lab_item item
WHERE item.name = '血糖' AND NOT EXISTS (SELECT 1 FROM lab_order WHERE order_no = 'CASE20261013-LB-09');
SET @lb = (SELECT id FROM lab_order WHERE order_no = 'CASE20261013-LB-09');

INSERT INTO lab_result (lab_no, patient_id, doctor_id, department_id, registration_id, lab_order_id, lab_item_name, sample_type, result_summary, abnormal_flags, doctor_interpretation, source, created_at)
SELECT 'CASE20261013-LBR-09', @p, @doc_zhou, @dept_general, @r, order_row.id, item.name, item.sample_type, '演示病例检验结果摘要，非临床结论。', '', '演示病例，非临床结论。', 'DEMO_CASE', NOW(6)
FROM lab_order order_row JOIN lab_item item ON item.id = order_row.lab_item_id
WHERE order_row.order_no = 'CASE20261013-LB-09' AND NOT EXISTS (SELECT 1 FROM lab_result WHERE lab_no = 'CASE20261013-LBR-09');

INSERT INTO prescription (patient_id, doctor_id, department_id, registration_id, prescription_no, diagnosis, status, created_at)
SELECT @p, @doc_zhou, @dept_general, @r, 'CASE20261013-RX-09', '原发性高血压', 'DISPENSED', NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM prescription WHERE prescription_no = 'CASE20261013-RX-09');
SET @rx = (SELECT id FROM prescription WHERE prescription_no = 'CASE20261013-RX-09');

INSERT INTO prescription_item (prescription_id, drug_name, specification, dosage, frequency, usage_method, quantity, notes)
SELECT @rx, '苯磺酸氨氯地平片', '5mg', '5mg', '每日一次', '口服', '7片', '演示病例用药'
WHERE @rx IS NOT NULL AND NOT EXISTS (SELECT 1 FROM prescription_item WHERE prescription_id = @rx AND drug_name = '苯磺酸氨氯地平片');

INSERT INTO pharmacy_transaction (prescription_id, patient_id, operator_account_id, transaction_type, drug_name, specification, quantity, before_stock, after_stock, remark, created_at)
SELECT @rx, @p, @pharm_op, 'DISPENSE', '苯磺酸氨氯地平片', '5mg', 2, 20, 18, '演示病例发药记录，未扣减库存', NOW(6)
WHERE @rx IS NOT NULL AND NOT EXISTS (SELECT 1 FROM pharmacy_transaction WHERE prescription_id = @rx AND transaction_type = 'DISPENSE');

-- ---------------------------------------------------------------------------
-- 10 周平 演示患者乏力乙 女 51 多饮乏力2月 E11.900 2型糖尿病
-- ---------------------------------------------------------------------------
INSERT INTO patient (username, password_hash, name, phone, enabled, age, gender, allergy_history, profile_completed, password_login_enabled, created_at, updated_at)
SELECT 'case-demo-10', '$2a$10$CaseDemoNotForLogin000000000000000000000000000000', '演示患者乏力乙', '17000001010', 1, 51, '女', '无药物过敏史', 1, 0, NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM patient WHERE username = 'case-demo-10');
SET @p = (SELECT id FROM patient WHERE username = 'case-demo-10');

INSERT INTO registration (registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, symptom_description, status, payment_method, payment_status, fee_amount, row_version, called_at, completed_at, created_at, updated_at)
SELECT 'CASE20261013-10', @p, @dept_general, @doc_zhou, '2026-10-10', '09:30-10:00', '多饮乏力2月', 'COMPLETED', '医保', 'PAID', 10.00, 0, '2026-10-10 09:30:00', '2026-10-10 10:00:00', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM registration WHERE registration_no = 'CASE20261013-10');
SET @r = (SELECT id FROM registration WHERE registration_no = 'CASE20261013-10');

INSERT INTO consultation_record (registration_id, patient_id, doctor_id, department_id, chief_complaint, present_illness, past_history, physical_exam, initial_diagnosis, note, status, created_at, updated_at)
SELECT @r, @p, @doc_zhou, @dept_general, '多饮乏力2月', '多饮乏力2月，无明显体重变化。', '无药物过敏史', '一般情况可。', '2型糖尿病', '演示病例，非临床诊断。', 'CONFIRMED', NOW(6), NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM consultation_record WHERE registration_id = @r);

INSERT INTO medical_record (patient_id, doctor_id, department_id, registration_id, chief_complaint, present_illness, past_history, physical_exam, diagnosis, treatment_advice, ai_generated, doctor_confirmed, diagnosis_code, diagnosis_code_system, visit_time, created_at)
SELECT @p, @doc_zhou, @dept_general, @r, '多饮乏力2月', '多饮乏力2月。', '无药物过敏史', '一般情况可。', '2型糖尿病', '完善心电图与血糖。', 0, 1, 'E11.900', 'ICD10_CN_CLINICAL_2.0', '2026-10-10 09:50:00', NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM medical_record WHERE registration_id = @r);

INSERT INTO exam_order (order_no, patient_id, doctor_id, department_id, registration_id, exam_item_id, clinical_diagnosis, purpose, remark, status, created_at, updated_at, completed_at)
SELECT 'CASE20261013-EX-10', @p, @doc_zhou, @dept_general, @r, item.id, '2型糖尿病', '评估心律', '演示病例检查', 'COMPLETED', NOW(6), NOW(6), '2026-10-10 09:55:00'
FROM exam_item item
WHERE item.name = '心电图' AND NOT EXISTS (SELECT 1 FROM exam_order WHERE order_no = 'CASE20261013-EX-10');
SET @ex = (SELECT id FROM exam_order WHERE order_no = 'CASE20261013-EX-10');

INSERT INTO exam_result (patient_id, doctor_id, department_id, registration_id, exam_order_id, exam_no, exam_item, exam_type, exam_time, summary, abnormal_flags, doctor_interpretation, source, created_at)
SELECT @p, @doc_zhou, @dept_general, @r, order_row.id, 'CASE20261013-EXR-10', item.name, item.category, '2026-10-10 09:55:00', '演示病例检查结果摘要，非临床诊断。', '', '演示病例，非临床结论。', 'DEMO_CASE', NOW(6)
FROM exam_order order_row JOIN exam_item item ON item.id = order_row.exam_item_id
WHERE order_row.order_no = 'CASE20261013-EX-10' AND NOT EXISTS (SELECT 1 FROM exam_result WHERE exam_no = 'CASE20261013-EXR-10');

INSERT INTO lab_order (order_no, patient_id, doctor_id, department_id, registration_id, lab_item_id, clinical_diagnosis, purpose, remark, status, created_at, updated_at, completed_at)
SELECT 'CASE20261013-LB-10', @p, @doc_zhou, @dept_general, @r, item.id, '2型糖尿病', '评估血糖指标', '演示病例检验', 'COMPLETED', NOW(6), NOW(6), '2026-10-10 10:10:00'
FROM lab_item item
WHERE item.name = '血糖' AND NOT EXISTS (SELECT 1 FROM lab_order WHERE order_no = 'CASE20261013-LB-10');
SET @lb = (SELECT id FROM lab_order WHERE order_no = 'CASE20261013-LB-10');

INSERT INTO lab_result (lab_no, patient_id, doctor_id, department_id, registration_id, lab_order_id, lab_item_name, sample_type, result_summary, abnormal_flags, doctor_interpretation, source, created_at)
SELECT 'CASE20261013-LBR-10', @p, @doc_zhou, @dept_general, @r, order_row.id, item.name, item.sample_type, '演示病例检验结果摘要，非临床结论。', '', '演示病例，非临床结论。', 'DEMO_CASE', NOW(6)
FROM lab_order order_row JOIN lab_item item ON item.id = order_row.lab_item_id
WHERE order_row.order_no = 'CASE20261013-LB-10' AND NOT EXISTS (SELECT 1 FROM lab_result WHERE lab_no = 'CASE20261013-LBR-10');

INSERT INTO prescription (patient_id, doctor_id, department_id, registration_id, prescription_no, diagnosis, status, created_at)
SELECT @p, @doc_zhou, @dept_general, @r, 'CASE20261013-RX-10', '2型糖尿病', 'DISPENSED', NOW(6)
WHERE @r IS NOT NULL AND NOT EXISTS (SELECT 1 FROM prescription WHERE prescription_no = 'CASE20261013-RX-10');
SET @rx = (SELECT id FROM prescription WHERE prescription_no = 'CASE20261013-RX-10');

INSERT INTO prescription_item (prescription_id, drug_name, specification, dosage, frequency, usage_method, quantity, notes)
SELECT @rx, '盐酸二甲双胍片', '0.5g', '0.5g', '每日两次', '口服', '14片', '演示病例用药'
WHERE @rx IS NOT NULL AND NOT EXISTS (SELECT 1 FROM prescription_item WHERE prescription_id = @rx AND drug_name = '盐酸二甲双胍片');

INSERT INTO pharmacy_transaction (prescription_id, patient_id, operator_account_id, transaction_type, drug_name, specification, quantity, before_stock, after_stock, remark, created_at)
SELECT @rx, @p, @pharm_op, 'DISPENSE', '盐酸二甲双胍片', '0.5g', 2, 20, 18, '演示病例发药记录，未扣减库存', NOW(6)
WHERE @rx IS NOT NULL AND NOT EXISTS (SELECT 1 FROM pharmacy_transaction WHERE prescription_id = @rx AND transaction_type = 'DISPENSE');
