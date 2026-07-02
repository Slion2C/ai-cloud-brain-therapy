-- =============================================
-- AI 智慧云脑诊疗平台 — 种子数据
-- =============================================
-- 用法: docker exec -i cloudbrain-mysql mysql -u cloudbrain -pcloudbrain123 cloudbrain < deploy/seed-data.sql
-- =============================================

SET NAMES utf8mb4;
SET @now = NOW(6);

-- ══════════════════════════════════════════════
-- 1. 扩展参考数据
-- ══════════════════════════════════════════════

-- 1.1 医生（已有张明远 id=1 @神经内科）
INSERT IGNORE INTO doctor (id, department_id, name, title, specialty, enabled, created_at) VALUES
(2, 1, '刘伟',  '主任医师', '冠心病、高血压、心律失常等心血管疾病', TRUE, @now),
(3, 2, '陈芳',  '副主任医师', '慢性咳嗽、哮喘、肺部感染等呼吸系统疾病', TRUE, @now),
(4, 3, '赵建国', '主治医师', '胃炎、胃溃疡、功能性消化不良等消化疾病', TRUE, @now);

-- 1.2 药品（通过 pharmacy_inventory 管理，见 7.3）

-- 1.3 设备分类
INSERT IGNORE INTO medical_device_category (id, category_code, category_name, remark, enabled, created_at) VALUES
(1, 'IMG',   '影像设备',  'CT、MRI、X光等影像检查设备', TRUE, @now),
(2, 'ULS',   '超声设备',  '超声诊断设备', TRUE, @now),
(3, 'LAB',   '检验设备',  '血液、尿液等检验分析设备', TRUE, @now);

-- 1.4 设备
INSERT IGNORE INTO medical_device (id, device_code, device_name, category_id, department_id, department_name, manufacturer, model, location, status, created_at) VALUES
(1, 'CT-001', '西门子CT扫描仪',   1, 5, '全科医学科', '西门子医疗', 'SOMATOM go.Up',    '影像科CT室1', 'ENABLED', @now),
(2, 'MRI-001','GE核磁共振成像仪', 1, 5, '全科医学科', 'GE医疗',     'SIGNA Architect',  '影像科MRI室', 'ENABLED', @now),
(3, 'ULS-001','飞利浦超声诊断仪', 2, 1, '心内科',     '飞利浦医疗', 'EPIQ 7C',          '心内科超声室', 'USING', @now);

-- ══════════════════════════════════════════════
-- 2. 账号数据
-- ══════════════════════════════════════════════

-- 2.1 医生账号
-- 演示账号: admin / admin123
-- 其他账号: doctor001~003 / 123456
INSERT IGNORE INTO doctor_account (id, username, password_hash, name, role_id, role_name, department_name, title, enabled, linked_doctor_id, created_at) VALUES
(1, 'doctor001', '$2b$10$qaBior.MIctvkfkdf9MyyeQprjnGG96CAcyZLfMVyDu61wRrQsMD2', '张明远', 'doctor', '医生', '神经内科', '主任医师', TRUE, 1, @now),
(2, 'doctor002', '$2b$10$qaBior.MIctvkfkdf9MyyeQprjnGG96CAcyZLfMVyDu61wRrQsMD2', '刘伟',   'doctor', '医生', '心内科',   '主任医师', TRUE, 2, @now),
(3, 'doctor003', '$2b$10$qaBior.MIctvkfkdf9MyyeQprjnGG96CAcyZLfMVyDu61wRrQsMD2', '陈芳',   'doctor', '医生', '呼吸内科', '副主任医师', TRUE, 3, @now),
(4, 'admin',     '$2b$10$y5svh9XMttfujdmbGhh/AeMdHUqGtHeAhnbkzJnfi9EsIhfGJf6w6', '演示管理员', 'doctor', '医生', '全科医学科', '主治医师', TRUE, 1, @now),
(5, 'exam001',   '$2b$10$y5svh9XMttfujdmbGhh/AeMdHUqGtHeAhnbkzJnfi9EsIhfGJf6w6', '王影像',   'exam',     '检查医生', '影像科', '主治医师', TRUE, 1, @now),
(6, 'lab001',    '$2b$10$y5svh9XMttfujdmbGhh/AeMdHUqGtHeAhnbkzJnfi9EsIhfGJf6w6', '李检验',   'lab',      '检验医生', '检验科', '主管检验师', TRUE, 1, @now),
(7, 'pharm001',  '$2b$10$y5svh9XMttfujdmbGhh/AeMdHUqGtHeAhnbkzJnfi9EsIhfGJf6w6', '赵药房',   'pharmacy', '药房管理员', '药房', '主管药师', TRUE, 1, @now);

-- 2.2 管理员账号
INSERT IGNORE INTO admin_account (id, username, password_hash, name, role_id, role_name, phone, enabled, created_at) VALUES
(1, 'admin', '$2b$10$qadLNrlxXj50w/YjpwIdR.px0qYDEoOTnsTP4jj4TRD3FZ/vvOeaK', '系统管理员', 'admin', '管理员', '13800000001', TRUE, @now);

-- ══════════════════════════════════════════════
-- 3. 排班 + 号源（今天起3天，上午+下午）
-- ══════════════════════════════════════════════

SET @today = CURDATE();
SET @d1 = @today;
SET @d2 = DATE_ADD(@today, INTERVAL 1 DAY);
SET @d3 = DATE_ADD(@today, INTERVAL 2 DAY);

-- 3.1 排班主表
INSERT IGNORE INTO doctor_schedule (doctor_id, schedule_date, shift_type, time_slot, start_time, end_time, max_visit_count, left_visit_count, total_quota, left_quota, status, enabled, created_at) VALUES
-- doctor001 张明远（神经内科）
(1, @d1, 'MORNING', '上午', '08:00', '12:00', 20, 15, 20, 15, 'OPEN', TRUE, @now),
(1, @d1, 'AFTERNOON', '下午', '13:30', '17:00', 15, 12, 15, 12, 'OPEN', TRUE, @now),
(1, @d2, 'MORNING', '上午', '08:00', '12:00', 20, 18, 20, 18, 'OPEN', TRUE, @now),
(1, @d3, 'MORNING', '上午', '08:00', '12:00', 20, 20, 20, 20, 'OPEN', TRUE, @now),
-- doctor002 刘伟（心内科）
(2, @d1, 'MORNING', '上午', '08:00', '12:00', 25, 20, 25, 20, 'OPEN', TRUE, @now),
(2, @d1, 'AFTERNOON', '下午', '13:30', '17:00', 20, 18, 20, 18, 'OPEN', TRUE, @now),
(2, @d2, 'MORNING', '上午', '08:00', '12:00', 25, 22, 25, 22, 'OPEN', TRUE, @now),
(2, @d2, 'AFTERNOON', '下午', '13:30', '17:00', 20, 20, 20, 20, 'OPEN', TRUE, @now),
(2, @d3, 'MORNING', '上午', '08:00', '12:00', 25, 25, 25, 25, 'OPEN', TRUE, @now),
-- doctor003 陈芳（呼吸内科）
(3, @d1, 'MORNING', '上午', '08:00', '12:00', 20, 16, 20, 16, 'OPEN', TRUE, @now),
(3, @d1, 'AFTERNOON', '下午', '13:30', '17:00', 15, 14, 15, 14, 'OPEN', TRUE, @now),
(3, @d2, 'MORNING', '上午', '08:00', '12:00', 20, 18, 20, 18, 'OPEN', TRUE, @now),
(3, @d3, 'MORNING', '上午', '08:00', '12:00', 20, 20, 20, 20, 'OPEN', TRUE, @now);

-- 3.2 号源时段
-- 上午 08:00-12:00 → 4 个 slot × 30 分钟
-- 下午 13:30-17:00 → 3 个 slot × 30 分钟

SET @sched_1 = 1;  -- doctor001 @d1 上午
INSERT IGNORE INTO doctor_schedule_slot (schedule_id, doctor_id, slot_start_time, slot_end_time, max_visit_count, left_visit_count) VALUES
(@sched_1, 1, '08:00', '09:00', 5, 4),
(@sched_1, 1, '09:00', '10:00', 5, 4),
(@sched_1, 1, '10:00', '11:00', 5, 4),
(@sched_1, 1, '11:00', '12:00', 5, 3);

SET @sched_2 = 2;  -- doctor001 @d1 下午
INSERT IGNORE INTO doctor_schedule_slot (schedule_id, doctor_id, slot_start_time, slot_end_time, max_visit_count, left_visit_count) VALUES
(@sched_2, 1, '13:30', '14:30', 5, 4),
(@sched_2, 1, '14:30', '15:30', 5, 4),
(@sched_2, 1, '15:30', '16:30', 5, 4);

SET @sched_5 = 5;  -- doctor002 @d1 上午
INSERT IGNORE INTO doctor_schedule_slot (schedule_id, doctor_id, slot_start_time, slot_end_time, max_visit_count, left_visit_count) VALUES
(@sched_5, 2, '08:00', '09:00', 7, 5),
(@sched_5, 2, '09:00', '10:00', 6, 5),
(@sched_5, 2, '10:00', '11:00', 6, 5),
(@sched_5, 2, '11:00', '12:00', 6, 5);

-- ══════════════════════════════════════════════
-- 4. 患者业务数据（patient001 = id 2）
-- ══════════════════════════════════════════════

-- 4.1 挂号记录
-- PENDING 待就诊：呼吸内科 × 陈芳 × @d1
INSERT IGNORE INTO registration (registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, queue_no, queue_ahead_count, estimated_wait_minutes, estimated_start_time, status, fee_amount, floor, room, created_at)
VALUES ('REG202606280001', 2, 2, 3, @d1, '上午', 'A008', 3, 15, TIMESTAMP(@d1, '09:15:00'), 'PENDING', 20.00, '2楼', '呼吸内科诊室3', @now);

-- COMPLETED 已就诊：神经内科 × 张明远 × @d2-1
INSERT IGNORE INTO registration (registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, queue_no, status, fee_amount, floor, room, completed_at, created_at)
VALUES ('REG202606270002', 2, 4, 1, DATE_SUB(@today, INTERVAL 1 DAY), '上午', 'A003', 'COMPLETED', 20.00, '3楼', '神经内科诊室1', DATE_SUB(@today, INTERVAL 1 DAY), @now);

-- CANCELLED 已取消
INSERT IGNORE INTO registration (registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, queue_no, status, fee_amount, floor, room, cancelled_at, created_at)
VALUES ('REG202606260003', 2, 1, 2, DATE_SUB(@today, INTERVAL 2 DAY), '下午', 'B012', 'CANCELLED', 20.00, '2楼', '心内科诊室2', DATE_SUB(@today, INTERVAL 2 DAY), @now);

-- 4.2 问诊记录
SET @reg_completed = (SELECT id FROM registration WHERE registration_no = 'REG202606270002');
INSERT IGNORE INTO consultation_record (registration_id, patient_id, doctor_id, department_id, chief_complaint, present_illness, past_history, physical_exam, initial_diagnosis, status, created_at)
VALUES (@reg_completed, 2, 1, 4,
  '反复头痛1个月，加重3天',
  '患者近1个月无明显诱因出现阵发性头痛，以前额部及颞部为主，呈搏动性疼痛，每次持续约2-3小时。近3天头痛加重，伴有轻微眩晕，无恶心呕吐。',
  '既往体健，否认高血压、糖尿病史，否认药物过敏史。',
  'T 36.5℃，P 78次/分，R 18次/分，BP 125/80mmHg。神清，双瞳孔等大等圆，对光反射灵敏，颈软无抵抗，神经系统检查未见明显阳性体征。',
  '紧张性头痛待查',
  'COMPLETED', @now);

-- 4.3 病历
SET @consult_1 = (SELECT id FROM consultation_record WHERE registration_id = @reg_completed);
INSERT IGNORE INTO medical_record (patient_id, doctor_id, department_id, registration_id, chief_complaint, present_illness, past_history, physical_exam, diagnosis, treatment_advice, ai_generated, doctor_confirmed, visit_time, created_at)
VALUES (2, 1, 4, @reg_completed,
  '反复头痛1个月，加重3天',
  '患者近1个月无明显诱因出现阵发性头痛...',
  '既往体健',
  'T 36.5℃，BP 125/80mmHg，神经系统检查未见阳性体征',
  '紧张性头痛',
  '1. 注意休息，避免劳累和精神紧张。2. 必要时口服布洛芬缓释胶囊 0.3g 每日2次。3. 若症状持续或加重，建议进一步行头颅CT检查。',
  TRUE, TRUE, @now, @now);

-- 4.4 处方
SET @doc_zhang = 1;
INSERT IGNORE INTO prescription (prescription_no, patient_id, doctor_id, department_id, registration_id, diagnosis, status, created_at)
VALUES ('RX202606270001', 2, @doc_zhang, 4, @reg_completed, '紧张性头痛', 'PENDING_DISPENSE', @now);

SET @rx_1 = (SELECT id FROM prescription WHERE prescription_no = 'RX202606270001');
INSERT IGNORE INTO prescription_item (prescription_id, drug_name, specification, dosage, frequency, usage_method, quantity)
VALUES
(@rx_1, '布洛芬缓释胶囊', '0.3g*20粒', '0.3g', '每日2次', '口服，饭后服用', 2),
(@rx_1, '盐酸氨溴索片', '30mg*20片', '30mg', '每日3次', '口服', 1);

-- 4.5 检查+检验申请
INSERT IGNORE INTO exam_order (order_no, patient_id, doctor_id, department_id, registration_id, exam_item_id, clinical_diagnosis, purpose, status, created_at)
VALUES ('EO202606270001', 2, @doc_zhang, 4, @reg_completed, 4, '紧张性头痛', '排除颅内器质性病变', 'COMPLETED', @now);

INSERT IGNORE INTO lab_order (order_no, patient_id, doctor_id, department_id, registration_id, lab_item_id, clinical_diagnosis, purpose, status, created_at)
VALUES ('LO202606270001', 2, @doc_zhang, 4, @reg_completed, 1, '紧张性头痛', '常规检查评估全身状况', 'COMPLETED', @now);

-- 4.6 检查+检验结果
SET @eo_1 = (SELECT id FROM exam_order WHERE order_no = 'EO202606270001');
SET @lo_1 = (SELECT id FROM lab_order WHERE order_no = 'LO202606270001');

INSERT IGNORE INTO exam_result (patient_id, doctor_id, department_id, exam_order_id, exam_no, exam_item, exam_type, exam_time, summary, abnormal_flags, doctor_interpretation, created_at)
VALUES (2, @doc_zhang, 4, @eo_1, 'CT20260627001', '头颅CT', 'CT平扫', @now, '头颅CT平扫显示：脑实质未见明显异常密度影，脑沟、脑裂未见增宽，中线结构居中。', '未见明显异常', '头颅CT未见明显异常，基本排除颅内出血、占位等器质性病变。', @now);

INSERT IGNORE INTO lab_result (patient_id, doctor_id, department_id, lab_order_id, lab_no, lab_item_name, sample_type, lab_time, result_summary, abnormal_flags, doctor_interpretation, created_at)
VALUES (2, @doc_zhang, 4, @lo_1, 'LB20260627001', '血常规', '静脉血', @now, 'WBC 6.5×10^9/L, RBC 4.8×10^12/L, Hb 145g/L, PLT 210×10^9/L, NEUT% 65%', '未见明显异常', '血常规指标均在正常范围内，无感染或贫血迹象。', @now);

-- 第二条异常结果
INSERT IGNORE INTO exam_result (patient_id, doctor_id, department_id, exam_order_id, exam_no, exam_item, exam_type, exam_time, summary, abnormal_flags, doctor_interpretation, created_at)
VALUES (2, @doc_zhang, 4, @eo_1, 'CT20260627002', '胸部CT', 'CT平扫', @now, '双肺纹理增粗，右肺下叶可见斑片状高密度影，边缘模糊。', '右肺下叶斑片影，建议随访复查', '右肺下叶炎性改变可能，建议抗炎治疗后复查。', @now);

-- ══════════════════════════════════════════════
-- 5. 分诊数据
-- ══════════════════════════════════════════════

INSERT IGNORE INTO triage_session (session_id, patient_id, status, started_at, completed_at, created_at)
VALUES ('triage-session-001', 2, 'CONFIRMED', DATE_SUB(@now, INTERVAL 1 HOUR), @now, @now);

SET @ts_1 = (SELECT id FROM triage_session WHERE session_id = 'triage-session-001');
INSERT IGNORE INTO triage_message (session_id, patient_id, role, question_key, content, created_at)
VALUES
(@ts_1, 2, 'system', NULL, '您好，我是AI智能分诊助手。请问您主要有哪些不适症状？', DATE_SUB(@now, INTERVAL 55 MINUTE)),
(@ts_1, 2, 'patient', 'main_symptom', '我最近总是头痛，特别是前额和太阳穴附近。', DATE_SUB(@now, INTERVAL 53 MINUTE)),
(@ts_1, 2, 'system', NULL, '了解了。请问您的头痛是持续性的还是阵发性的？有没有伴随恶心、呕吐或视力模糊？', DATE_SUB(@now, INTERVAL 52 MINUTE)),
(@ts_1, 2, 'patient', 'pain_pattern', '阵发性的，一疼就是2-3小时。没有恶心呕吐，就是有点头晕。', DATE_SUB(@now, INTERVAL 50 MINUTE)),
(@ts_1, 2, 'system', NULL, '好的，感谢您的回答。根据您的情况，建议您前往神经内科就诊。已为您重定向到挂号页面。', DATE_SUB(@now, INTERVAL 48 MINUTE));

INSERT IGNORE INTO triage_result (session_id, patient_id, symptom_description, risk_level, recommended_department_id, recommended_doctor_id, reason, suggestions_json, created_at)
VALUES (@ts_1, 2, '阵发性头痛1个月，部位前额及颞部，伴轻度眩晕，无恶心呕吐', '低风险', 4, 1, '根据您描述的阵发性头痛、部位在前额和颞部、伴轻度眩晕等症状，初步判断适合神经内科就诊。', '["建议神经内科门诊就诊","必要时行头颅CT检查","注意休息，避免劳累"]', @now);

-- ══════════════════════════════════════════════
-- 6. 健康趋势（patient001 = id 2，最近30天）
-- ══════════════════════════════════════════════

INSERT IGNORE INTO patient_health_trend (patient_id, record_date, blood_pressure, heart_rate, blood_glucose, weight, summary)
SELECT 2, DATE_SUB(@today, INTERVAL seq DAY),
  CASE seq % 3 WHEN 0 THEN '120/80' WHEN 1 THEN '125/82' ELSE '118/78' END,
  72 + (seq % 5),
  ROUND(5.2 + (seq % 7) * 0.1, 1),
  68.0 + (seq % 3) * 0.5,
  CASE seq % 5
    WHEN 0 THEN '今日状态良好'
    WHEN 1 THEN '轻微头晕，注意休息'
    WHEN 2 THEN '血压正常，继续保持'
    WHEN 3 THEN '睡眠质量一般'
    ELSE '适量运动，保持健康'
  END
FROM (
  SELECT 0 AS seq UNION SELECT 1 UNION SELECT 2 UNION SELECT 3 UNION SELECT 4
  UNION SELECT 5 UNION SELECT 6 UNION SELECT 7 UNION SELECT 8 UNION SELECT 9
  UNION SELECT 10 UNION SELECT 11 UNION SELECT 12 UNION SELECT 13 UNION SELECT 14
  UNION SELECT 15 UNION SELECT 16 UNION SELECT 17 UNION SELECT 18 UNION SELECT 19
  UNION SELECT 20 UNION SELECT 21 UNION SELECT 22 UNION SELECT 23 UNION SELECT 24
  UNION SELECT 25 UNION SELECT 26 UNION SELECT 27 UNION SELECT 28 UNION SELECT 29
) numbers
WHERE NOT EXISTS (SELECT 1 FROM patient_health_trend WHERE patient_id = 2 AND record_date = DATE_SUB(@today, INTERVAL seq DAY));

-- ══════════════════════════════════════════════
-- 7. AI日志 + 通知 + 药房库存
-- ══════════════════════════════════════════════

-- 7.1 AI日志
INSERT IGNORE INTO ai_call_log (scene, model, request_summary, response_summary, duration_millis, created_at)
VALUES ('TRIAGE', 'Qwen/Qwen2.5-72B-Instruct', '{"symptoms":"头痛1个月","department":"神经内科"}', '{"recommendation":"建议神经内科就诊","risk":"低风险","confidence":0.85}', 2340, @now);

-- 7.2 通知消息
INSERT IGNORE INTO notification_message (receiver_type, receiver_id, message_type, title, content, status, event_id, created_at)
VALUES ('PATIENT', '2', 'APPOINTMENT_REMINDER', '就诊提醒', '您于明日08:00在神经内科有预约，请提前15分钟到达。', 'UNREAD', UUID(), @now);

-- 7.3 药房库存（AI 开方白名单基础药品）
INSERT IGNORE INTO pharmacy_inventory (id, drug_name, specification, stock_quantity, warning_threshold, created_at) VALUES
(1,  '阿莫西林胶囊',       '0.5g*24粒',  500, 50, @now),
(2,  '布洛芬缓释胶囊',     '0.3g*20粒',  300, 30, @now),
(3,  '硝苯地平控释片',     '30mg*7片',   200, 20, @now),
(4,  '头孢克肟分散片',     '50mg*6片',   150, 20, @now),
(5,  '奥美拉唑肠溶片',     '20mg*14片',  250, 30, @now),
(6,  '阿司匹林肠溶片',     '100mg*30片', 400, 40, @now),
(7,  '甲钴胺片',           '0.5mg*20片', 200, 20, @now),
(8,  '对乙酰氨基酚片',     '500mg*20片', 350, 30, @now),
(9,  '氨氯地平片',         '5mg*7片',    220, 20, @now),
(10, '盐酸二甲双胍片',     '0.5g*20片',  260, 30, @now),
(11, '氯雷他定片',         '10mg*6片',   180, 20, @now),
(12, '蒙脱石散',           '3g*15袋',    140, 15, @now),
(13, '复方甘草片',         '100片/瓶',   120, 15, @now),
(14, '维生素B6片',         '10mg*100片', 200, 20, @now),
(15, '维生素C片',          '100mg*100片',200, 20, @now),
(16, '硫酸沙丁胺醇片',     '2.4mg*20片', 100, 10, @now),
(17, '孟鲁司特钠片',       '10mg*7片',   120, 10, @now),
(18, '甘露醇注射液',       '250ml:50g',  100, 10, @now),
(19, '氨甲环酸注射液',     '5ml:0.5g',   80,  10, @now),
(20, '生理盐水',           '250ml',      500, 50, @now);

INSERT IGNORE INTO pharmacy_inventory_batch (inventory_id, batch_no, manufacturer, production_date, expire_date, package_quantity, min_unit_quantity, locked_min_unit_quantity)
SELECT id, CONCAT('BATCH', DATE_FORMAT(@now, '%Y%m'), LPAD(id, 3, '0')), '默认供应商', @now, DATE_ADD(@now, INTERVAL 2 YEAR), 1, 0, 0
FROM pharmacy_inventory
WHERE NOT EXISTS (SELECT 1 FROM pharmacy_inventory_batch WHERE inventory_id = pharmacy_inventory.id);

-- ══════════════════════════════════════════════
-- 验证
-- ══════════════════════════════════════════════
SELECT '种子数据已插入' AS status;
