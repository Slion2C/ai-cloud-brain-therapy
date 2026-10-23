-- =============================================
-- AI 智慧云脑诊疗平台 — 种子数据（完整版）
-- =============================================
-- 用法: docker exec -i cloudbrain-mysql mysql -u cloudbrain -pcloudbrain123 cloudbrain < deploy/seed-data.sql
--
-- ⚠️ 日期说明：所有日期基于当前时间自动计算。
--    首次运行使用 INSERT IGNORE，数据只写一次。
--    如需重新生成（更新日期），请设置 @reset=1，
--    会先删除已有种子数据再重新插入。
-- =============================================

SET NAMES utf8mb4;
SET collation_connection = 'utf8mb4_unicode_ci';
SET @now = NOW(6);
SET @today = CURDATE();
SET @d1 = @today;
SET @d2 = DATE_ADD(@today, INTERVAL 1 DAY);
SET @d3 = DATE_ADD(@today, INTERVAL 2 DAY);

-- 日期编码（用于 registration_no / order_no 等）
SET @d1c = DATE_FORMAT(@d1, '%Y%m%d');
SET @d2c = DATE_FORMAT(@d2, '%Y%m%d');
SET @d3c = DATE_FORMAT(@d3, '%Y%m%d');
SET @ydc = DATE_FORMAT(DATE_SUB(@today, INTERVAL 1 DAY), '%Y%m%d');
SET @tdc = DATE_FORMAT(DATE_SUB(@today, INTERVAL 2 DAY), '%Y%m%d');

-- ══════════════════════════════════════════════
-- 可选：重新生成模式（重置后重新插入）
-- ══════════════════════════════════════════════
-- 默认 @reset=0，使用 INSERT IGNORE 只插入不覆盖。
-- 取消下面注释设置 @reset=1 会先删除已有种子数据再重新插入，
-- 这样所有日期始终为当前日期，适合开发环境定期刷新。

-- SET @reset = 1;
SET @reset = COALESCE(@reset, 0);

-- 重置数据（注意删除顺序需满足外键约束）
-- 按需取消注释使用，生产环境请勿执行
-- DELETE FROM medical_device_usage_record WHERE id BETWEEN 1 AND 999;
-- DELETE FROM medical_device_maintenance WHERE id BETWEEN 1 AND 999;
-- DELETE FROM medical_device WHERE id BETWEEN 1 AND 999;
-- DELETE FROM medical_device_category WHERE id BETWEEN 1 AND 999;
-- DELETE FROM pharmacy_transaction WHERE id BETWEEN 1 AND 999;
-- DELETE FROM pharmacy_inventory_batch WHERE id BETWEEN 1 AND 999;
-- DELETE FROM pharmacy_inventory WHERE id BETWEEN 1 AND 999;
-- DELETE FROM notification_message WHERE id BETWEEN 1 AND 999;
-- DELETE FROM ai_call_log WHERE id BETWEEN 1 AND 999;
-- DELETE FROM patient_health_trend WHERE patient_id IN (2,3,4);
-- DELETE FROM triage_result WHERE id BETWEEN 1 AND 999;
-- DELETE FROM triage_message WHERE id BETWEEN 1 AND 999;
-- DELETE FROM triage_session WHERE id BETWEEN 1 AND 999;
-- DELETE FROM exam_result WHERE id BETWEEN 1 AND 999;
-- DELETE FROM lab_result WHERE id BETWEEN 1 AND 999;
-- DELETE FROM exam_order WHERE id BETWEEN 1 AND 999;
-- DELETE FROM lab_order WHERE id BETWEEN 1 AND 999;
-- DELETE FROM prescription_item WHERE id BETWEEN 1 AND 999;
-- DELETE FROM prescription WHERE id BETWEEN 1 AND 999;
-- DELETE FROM medical_record WHERE id BETWEEN 1 AND 999;
-- DELETE FROM consultation_record WHERE id BETWEEN 1 AND 999;
-- DELETE FROM registration WHERE id BETWEEN 1 AND 999;
-- DELETE FROM doctor_schedule_slot WHERE id BETWEEN 1 AND 999;
-- DELETE FROM doctor_schedule WHERE id BETWEEN 1 AND 999;
-- DELETE FROM patient WHERE id IN (2,3,4);

-- ══════════════════════════════════════════════
-- 业务编码（所有编号自动跟随当前日期）
-- ══════════════════════════════════════════════
-- 挂号编码
SET @reg_y1 = CONCAT('REG', @ydc, '0001');   -- 昨天
SET @reg_t1 = CONCAT('REG', @d1c, '0002');   -- 今天
SET @reg_b1 = CONCAT('REG', @tdc, '0003');   -- 前天
SET @reg_y2 = CONCAT('REG', @ydc, '0004');   -- 昨天
SET @reg_t2 = CONCAT('REG', @d1c, '0005');   -- 今天
SET @reg_tm1 = CONCAT('REG', @d2c, '0006');  -- 明天
SET @reg_y3 = CONCAT('REG', @ydc, '0007');   -- 昨天
SET @reg_t3 = CONCAT('REG', @d1c, '0008');   -- 今天
SET @reg_y4 = CONCAT('REG', @tdc, '0009');   -- 前天

-- 处方编码
SET @rx_y1 = CONCAT('RX', @ydc, '0001');
SET @rx_y2 = CONCAT('RX', @ydc, '0002');
SET @rx_y3 = CONCAT('RX', @ydc, '0003');
SET @rx_t1 = CONCAT('RX', @d1c, '0004');

-- 检查/检验申请编码
SET @eo_y1 = CONCAT('EO', @ydc, '0001');
SET @lo_y1 = CONCAT('LO', @ydc, '0001');
SET @eo_y2 = CONCAT('EO', @ydc, '0002');
SET @lo_y2 = CONCAT('LO', @ydc, '0002');
SET @lo_y3 = CONCAT('LO', @ydc, '0003');
SET @eo_y3 = CONCAT('EO', @ydc, '0003');
SET @lo_y4 = CONCAT('LO', @ydc, '0004');
SET @lo_y5 = CONCAT('LO', @ydc, '0005');
SET @lo_t1 = CONCAT('LO', @d1c, '0006');

-- 结果编码
SET @ct_y1 = CONCAT('CT', @ydc, '001');
SET @ct_y2 = CONCAT('CT', @ydc, '002');
SET @lb_y1 = CONCAT('LB', @ydc, '001');
SET @lb_y2 = CONCAT('LB', @ydc, '002');
SET @lb_y3 = CONCAT('LB', @ydc, '003');

-- ══════════════════════════════════════════════
-- 1. 科室（系统已有 5 个科室，此处补充）
-- ══════════════════════════════════════════════
-- 已有科室: 1=心内科, 2=呼吸内科, 3=消化内科, 4=神经内科, 5=全科医学科

-- ══════════════════════════════════════════════
-- 2. 患者（3 位不同特征的患者）
-- ══════════════════════════════════════════════

-- 2.1 患者基本信息
-- 密码全部为 123456（bcrypt hash）
SET @pwd_hash = '$2b$10$qaBior.MIctvkfkdf9MyyeQprjnGG96CAcyZLfMVyDu61wRrQsMD2';

INSERT IGNORE INTO patient (id, username, password_hash, name, phone, age, gender, allergy_history, past_history, current_medication, enabled, created_at, updated_at) VALUES
(2, 'patient001', @pwd_hash, '王小明', '13812345678', 22, '男', '青霉素过敏', '既往体健，否认高血压、糖尿病史', '无', TRUE, @now, @now),
(3, 'patient002', @pwd_hash, '李秀英', '13987654321', 58, '女', '无', '高血压病史5年，2型糖尿病史3年', '硝苯地平控释片30mg每日一次，盐酸二甲双胍片0.5g每日两次', TRUE, @now, @now),
(4, 'patient003', @pwd_hash, '张国强', '13712340987', 45, '男', '磺胺类药物过敏', '高脂血症史2年，否认糖尿病史', '阿托伐他汀20mg每日一次', TRUE, @now, @now);

-- ══════════════════════════════════════════════
-- 3. 医生资料（补充到完整团队）
-- ══════════════════════════════════════════════
-- doctor 表已有: 1=张明远(神经内科), 2=刘伟(心内科), 3=陈芳(呼吸内科)。
-- 补充医生：赵建国在 V10 迁移已创建为 id=4(神经内科)
-- 还需要: 消化内科医生、全科医生

INSERT IGNORE INTO doctor (id, department_id, name, title, specialty, enabled, created_at) VALUES
(5, 3, '孙丽',  '副主任医师', '胃炎、胃溃疡、肠易激综合征等消化疾病', TRUE, @now),
(6, 5, '周平',  '主治医师',   '常见病、多发病的诊治及健康管理', TRUE, @now);

-- 3.1 医生账号（补充完整角色账号）
INSERT IGNORE INTO doctor_account (id, username, password_hash, name, role_id, role_name, department_name, title, enabled, linked_doctor_id, created_at) VALUES
(1, 'doctor001', @pwd_hash, '张明远', 'doctor', '医生', '神经内科', '主任医师', TRUE, 1, @now),
(2, 'doctor002', @pwd_hash, '刘伟',   'doctor', '医生', '心内科',   '主任医师', TRUE, 2, @now),
(3, 'doctor003', @pwd_hash, '陈芳',   'doctor', '医生', '呼吸内科', '副主任医师', TRUE, 3, @now),
(4, 'doctor004', @pwd_hash, '孙丽',   'doctor', '医生', '消化内科', '副主任医师', TRUE, 5, @now),
(5, 'doctor005', @pwd_hash, '周平',   'doctor', '医生', '全科医学科', '主治医师', TRUE, 6, @now),
(6, 'admin',     @pwd_hash, '演示管理员', 'doctor', '医生', '全科医学科', '主治医师', TRUE, 1, @now),
(7, 'exam001',   @pwd_hash, '王影像', 'exam',   '检查医生', '影像科',   '主治医师', TRUE, 1, @now),
(8, 'lab001',    @pwd_hash, '李检验', 'lab',    '检验医生', '检验科',   '主管检验师', TRUE, 1, @now),
(9, 'pharm001',  @pwd_hash, '赵药房', 'pharmacy', '药房管理员', '药房', '主管药师', TRUE, 1, @now);

-- 3.2 管理员账号
INSERT IGNORE INTO admin_account (id, username, password_hash, name, role_id, role_name, phone, enabled, created_at) VALUES
(1, 'admin',    '$2b$10$qadLNrlxXj50w/YjpwIdR.px0qYDEoOTnsTP4jj4TRD3FZ/vvOeaK', '系统管理员', 'admin', '管理员', '13800000001', TRUE, @now);

-- The seed script is normally run after Flyway migrations.  Reconcile the
-- administrator link here as well so a fresh demo database can log in with
-- its RBAC permissions immediately, without requiring a service restart.
UPDATE admin_account
SET role_id = 'SUPER_ADMIN', role_name = '超级管理员'
WHERE username = 'admin';

INSERT IGNORE INTO rbac_account_role (account_type, account_id, role_id)
SELECT 'ADMIN', a.id, r.id
FROM admin_account a
JOIN rbac_role r ON r.role_code = 'SUPER_ADMIN'
WHERE a.username = 'admin' AND a.enabled = TRUE;

-- ══════════════════════════════════════════════
-- 4. 排班 + 号源（5 位门诊医生 × 3 天）
-- ══════════════════════════════════════════════

-- 4.1 排班主表
INSERT IGNORE INTO doctor_schedule (id, doctor_id, schedule_date, shift_type, time_slot, start_time, end_time, max_visit_count, left_visit_count, total_quota, left_quota, status, enabled, created_at) VALUES
-- doctor001 张明远（神经内科）
(1,  1, @d1, 'MORNING',    '上午', '08:00', '12:00', 20, 15, 20, 15, 'OPEN', TRUE, @now),
(2,  1, @d1, 'AFTERNOON',  '下午', '13:30', '17:00', 15, 12, 15, 12, 'OPEN', TRUE, @now),
(3,  1, @d2, 'MORNING',    '上午', '08:00', '12:00', 20, 18, 20, 18, 'OPEN', TRUE, @now),
(4,  1, @d3, 'MORNING',    '上午', '08:00', '12:00', 20, 20, 20, 20, 'OPEN', TRUE, @now),
-- doctor002 刘伟（心内科）
(5,  2, @d1, 'MORNING',    '上午', '08:00', '12:00', 25, 20, 25, 20, 'OPEN', TRUE, @now),
(6,  2, @d1, 'AFTERNOON',  '下午', '13:30', '17:00', 20, 18, 20, 18, 'OPEN', TRUE, @now),
(7,  2, @d2, 'MORNING',    '上午', '08:00', '12:00', 25, 22, 25, 22, 'OPEN', TRUE, @now),
(8,  2, @d2, 'AFTERNOON',  '下午', '13:30', '17:00', 20, 20, 20, 20, 'OPEN', TRUE, @now),
(9,  2, @d3, 'MORNING',    '上午', '08:00', '12:00', 25, 25, 25, 25, 'OPEN', TRUE, @now),
-- doctor003 陈芳（呼吸内科）
(10, 3, @d1, 'MORNING',    '上午', '08:00', '12:00', 20, 16, 20, 16, 'OPEN', TRUE, @now),
(11, 3, @d1, 'AFTERNOON',  '下午', '13:30', '17:00', 15, 14, 15, 14, 'OPEN', TRUE, @now),
(12, 3, @d2, 'MORNING',    '上午', '08:00', '12:00', 20, 18, 20, 18, 'OPEN', TRUE, @now),
(13, 3, @d3, 'MORNING',    '上午', '08:00', '12:00', 20, 20, 20, 20, 'OPEN', TRUE, @now),
-- doctor004 孙丽（消化内科）
(14, 5, @d1, 'MORNING',    '上午', '08:00', '12:00', 18, 14, 18, 14, 'OPEN', TRUE, @now),
(15, 5, @d1, 'AFTERNOON',  '下午', '13:30', '17:00', 14, 12, 14, 12, 'OPEN', TRUE, @now),
(16, 5, @d2, 'MORNING',    '上午', '08:00', '12:00', 18, 16, 18, 16, 'OPEN', TRUE, @now),
(17, 5, @d3, 'MORNING',    '上午', '08:00', '12:00', 18, 18, 18, 18, 'OPEN', TRUE, @now),
-- doctor005 周平（全科医学科）
(18, 6, @d1, 'MORNING',    '上午', '08:00', '12:00', 22, 18, 22, 18, 'OPEN', TRUE, @now),
(19, 6, @d2, 'MORNING',    '上午', '08:00', '12:00', 22, 20, 22, 20, 'OPEN', TRUE, @now),
(20, 6, @d2, 'AFTERNOON',  '下午', '13:30', '17:00', 16, 14, 16, 14, 'OPEN', TRUE, @now);

-- 4.2 号源时段
-- 上午 08:00-12:00 → 4 个 slot，下午 13:30-17:00 → 3 个 slot

-- schedule_id=1 (张明远 @d1 上午)
INSERT IGNORE INTO doctor_schedule_slot (schedule_id, doctor_id, slot_start_time, slot_end_time, max_visit_count, left_visit_count, created_at) VALUES
(1, 1, '08:00', '09:00', 5, 4, @now), (1, 1, '09:00', '10:00', 5, 4, @now),
(1, 1, '10:00', '11:00', 5, 4, @now), (1, 1, '11:00', '12:00', 5, 3, @now);

-- schedule_id=2 (张明远 @d1 下午)
INSERT IGNORE INTO doctor_schedule_slot (schedule_id, doctor_id, slot_start_time, slot_end_time, max_visit_count, left_visit_count, created_at) VALUES
(2, 1, '13:30', '14:30', 5, 4, @now), (2, 1, '14:30', '15:30', 5, 4, @now), (2, 1, '15:30', '16:30', 5, 4, @now);

-- schedule_id=5 (刘伟 @d1 上午)
INSERT IGNORE INTO doctor_schedule_slot (schedule_id, doctor_id, slot_start_time, slot_end_time, max_visit_count, left_visit_count, created_at) VALUES
(5, 2, '08:00', '09:00', 7, 5, @now), (5, 2, '09:00', '10:00', 6, 5, @now),
(5, 2, '10:00', '11:00', 6, 5, @now), (5, 2, '11:00', '12:00', 6, 5, @now);

-- schedule_id=10 (陈芳 @d1 上午)
INSERT IGNORE INTO doctor_schedule_slot (schedule_id, doctor_id, slot_start_time, slot_end_time, max_visit_count, left_visit_count, created_at) VALUES
(10, 3, '08:00', '09:00', 5, 4, @now), (10, 3, '09:00', '10:00', 5, 4, @now),
(10, 3, '10:00', '11:00', 5, 4, @now), (10, 3, '11:00', '12:00', 5, 4, @now);

-- schedule_id=14 (孙丽 @d1 上午)
INSERT IGNORE INTO doctor_schedule_slot (schedule_id, doctor_id, slot_start_time, slot_end_time, max_visit_count, left_visit_count, created_at) VALUES
(14, 5, '08:00', '09:00', 5, 4, @now), (14, 5, '09:00', '10:00', 5, 4, @now),
(14, 5, '10:00', '11:00', 4, 3, @now), (14, 5, '11:00', '12:00', 4, 3, @now);

-- schedule_id=18 (周平 @d1 上午)
INSERT IGNORE INTO doctor_schedule_slot (schedule_id, doctor_id, slot_start_time, slot_end_time, max_visit_count, left_visit_count, created_at) VALUES
(18, 6, '08:00', '09:00', 6, 5, @now), (18, 6, '09:00', '10:00', 6, 5, @now),
(18, 6, '10:00', '11:00', 5, 4, @now), (18, 6, '11:00', '12:00', 5, 4, @now);

-- schedule_id=3 (张明远 @d2 上午)
INSERT IGNORE INTO doctor_schedule_slot (schedule_id, doctor_id, slot_start_time, slot_end_time, max_visit_count, left_visit_count, created_at) VALUES
(3, 1, '08:00', '09:00', 5, 5, @now), (3, 1, '09:00', '10:00', 5, 5, @now),
(3, 1, '10:00', '11:00', 5, 5, @now), (3, 1, '11:00', '12:00', 5, 5, @now);

-- schedule_id=4 (张明远 @d3 上午)
INSERT IGNORE INTO doctor_schedule_slot (schedule_id, doctor_id, slot_start_time, slot_end_time, max_visit_count, left_visit_count, created_at) VALUES
(4, 1, '08:00', '09:00', 5, 5, @now), (4, 1, '09:00', '10:00', 5, 5, @now),
(4, 1, '10:00', '11:00', 5, 5, @now), (4, 1, '11:00', '12:00', 5, 5, @now);

-- schedule_id=6 (刘伟 @d1 下午)
INSERT IGNORE INTO doctor_schedule_slot (schedule_id, doctor_id, slot_start_time, slot_end_time, max_visit_count, left_visit_count, created_at) VALUES
(6, 2, '13:30', '14:30', 7, 6, @now), (6, 2, '14:30', '15:30', 7, 6, @now), (6, 2, '15:30', '16:30', 6, 6, @now);

-- schedule_id=7 (刘伟 @d2 上午)
INSERT IGNORE INTO doctor_schedule_slot (schedule_id, doctor_id, slot_start_time, slot_end_time, max_visit_count, left_visit_count, created_at) VALUES
(7, 2, '08:00', '09:00', 7, 7, @now), (7, 2, '09:00', '10:00', 6, 6, @now),
(7, 2, '10:00', '11:00', 6, 6, @now), (7, 2, '11:00', '12:00', 6, 6, @now);

-- schedule_id=8 (刘伟 @d2 下午)
INSERT IGNORE INTO doctor_schedule_slot (schedule_id, doctor_id, slot_start_time, slot_end_time, max_visit_count, left_visit_count, created_at) VALUES
(8, 2, '13:30', '14:30', 7, 7, @now), (8, 2, '14:30', '15:30', 7, 7, @now), (8, 2, '15:30', '16:30', 6, 6, @now);

-- schedule_id=9 (刘伟 @d3 上午)
INSERT IGNORE INTO doctor_schedule_slot (schedule_id, doctor_id, slot_start_time, slot_end_time, max_visit_count, left_visit_count, created_at) VALUES
(9, 2, '08:00', '09:00', 7, 7, @now), (9, 2, '09:00', '10:00', 6, 6, @now),
(9, 2, '10:00', '11:00', 6, 6, @now), (9, 2, '11:00', '12:00', 6, 6, @now);

-- schedule_id=11 (陈芳 @d1 下午)
INSERT IGNORE INTO doctor_schedule_slot (schedule_id, doctor_id, slot_start_time, slot_end_time, max_visit_count, left_visit_count, created_at) VALUES
(11, 3, '13:30', '14:30', 5, 5, @now), (11, 3, '14:30', '15:30', 5, 5, @now), (11, 3, '15:30', '16:30', 5, 4, @now);

-- schedule_id=12 (陈芳 @d2 上午)
INSERT IGNORE INTO doctor_schedule_slot (schedule_id, doctor_id, slot_start_time, slot_end_time, max_visit_count, left_visit_count, created_at) VALUES
(12, 3, '08:00', '09:00', 5, 5, @now), (12, 3, '09:00', '10:00', 5, 5, @now),
(12, 3, '10:00', '11:00', 5, 5, @now), (12, 3, '11:00', '12:00', 5, 5, @now);

-- schedule_id=13 (陈芳 @d3 上午)
INSERT IGNORE INTO doctor_schedule_slot (schedule_id, doctor_id, slot_start_time, slot_end_time, max_visit_count, left_visit_count, created_at) VALUES
(13, 3, '08:00', '09:00', 5, 5, @now), (13, 3, '09:00', '10:00', 5, 5, @now),
(13, 3, '10:00', '11:00', 5, 5, @now), (13, 3, '11:00', '12:00', 5, 5, @now);

-- schedule_id=15 (孙丽 @d1 下午)
INSERT IGNORE INTO doctor_schedule_slot (schedule_id, doctor_id, slot_start_time, slot_end_time, max_visit_count, left_visit_count, created_at) VALUES
(15, 5, '13:30', '14:30', 5, 4, @now), (15, 5, '14:30', '15:30', 4, 4, @now), (15, 5, '15:30', '16:30', 5, 4, @now);

-- schedule_id=16 (孙丽 @d2 上午)
INSERT IGNORE INTO doctor_schedule_slot (schedule_id, doctor_id, slot_start_time, slot_end_time, max_visit_count, left_visit_count, created_at) VALUES
(16, 5, '08:00', '09:00', 5, 5, @now), (16, 5, '09:00', '10:00', 5, 5, @now),
(16, 5, '10:00', '11:00', 4, 4, @now), (16, 5, '11:00', '12:00', 4, 4, @now);

-- schedule_id=17 (孙丽 @d3 上午)
INSERT IGNORE INTO doctor_schedule_slot (schedule_id, doctor_id, slot_start_time, slot_end_time, max_visit_count, left_visit_count, created_at) VALUES
(17, 5, '08:00', '09:00', 5, 5, @now), (17, 5, '09:00', '10:00', 5, 5, @now),
(17, 5, '10:00', '11:00', 4, 4, @now), (17, 5, '11:00', '12:00', 4, 4, @now);

-- schedule_id=19 (周平 @d2 上午)
INSERT IGNORE INTO doctor_schedule_slot (schedule_id, doctor_id, slot_start_time, slot_end_time, max_visit_count, left_visit_count, created_at) VALUES
(19, 6, '08:00', '09:00', 6, 6, @now), (19, 6, '09:00', '10:00', 6, 6, @now),
(19, 6, '10:00', '11:00', 5, 5, @now), (19, 6, '11:00', '12:00', 5, 5, @now);

-- schedule_id=20 (周平 @d2 下午)
INSERT IGNORE INTO doctor_schedule_slot (schedule_id, doctor_id, slot_start_time, slot_end_time, max_visit_count, left_visit_count, created_at) VALUES
(20, 6, '13:30', '14:30', 5, 5, @now), (20, 6, '14:30', '15:30', 5, 5, @now), (20, 6, '15:30', '16:30', 6, 6, @now);

-- ══════════════════════════════════════════════
-- 5. 挂号记录（3 位患者 × 多个状态）
-- ══════════════════════════════════════════════

-- 5.1 patient001 王小明的挂号记录

-- REG001: 已完成 - 神经内科 × 张明远（昨天上午）
INSERT IGNORE INTO registration (id, registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, queue_no, queue_ahead_count, estimated_wait_minutes, estimated_start_time, status, fee_amount, floor, room, completed_at, created_at)
VALUES (1, @reg_y1, 2, 4, 1, DATE_SUB(@today, INTERVAL 1 DAY), '上午', 'A003', 2, 10, TIMESTAMP(DATE_SUB(@today, INTERVAL 1 DAY), '08:30:00'), 'COMPLETED', 20.00, '3楼', '神经内科诊室1', TIMESTAMP(DATE_SUB(@today, INTERVAL 1 DAY), '09:15:00'), DATE_SUB(@now, INTERVAL 36 HOUR));

-- REG002: 待就诊 - 呼吸内科 × 陈芳（今天上午）
INSERT IGNORE INTO registration (id, registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, queue_no, queue_ahead_count, estimated_wait_minutes, estimated_start_time, status, fee_amount, floor, room, created_at)
VALUES (2, @reg_t1, 2, 2, 3, @d1, '上午', 'A008', 3, 15, TIMESTAMP(@d1, '09:15:00'), 'PENDING', 20.00, '2楼', '呼吸内科诊室3', @now);

-- REG003: 已取消 - 心内科 × 刘伟（前天）
INSERT IGNORE INTO registration (id, registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, queue_no, status, fee_amount, floor, room, cancelled_at, created_at)
VALUES (3, @reg_b1, 2, 1, 2, DATE_SUB(@today, INTERVAL 2 DAY), '下午', 'B012', 'CANCELLED', 20.00, '2楼', '心内科诊室2', TIMESTAMP(DATE_SUB(@today, INTERVAL 2 DAY), '14:00:00'), DATE_SUB(@now, INTERVAL 60 HOUR));

-- 5.2 patient002 李秀英的挂号记录

-- REG004: 已完成 - 心内科 × 刘伟（昨天上午）
INSERT IGNORE INTO registration (id, registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, queue_no, queue_ahead_count, estimated_wait_minutes, estimated_start_time, status, fee_amount, floor, room, completed_at, created_at)
VALUES (4, @reg_y2, 3, 1, 2, DATE_SUB(@today, INTERVAL 1 DAY), '上午', 'A005', 3, 20, TIMESTAMP(DATE_SUB(@today, INTERVAL 1 DAY), '08:45:00'), 'COMPLETED', 20.00, '2楼', '心内科诊室1', TIMESTAMP(DATE_SUB(@today, INTERVAL 1 DAY), '10:20:00'), DATE_SUB(@now, INTERVAL 36 HOUR));

-- REG005: 就诊中 - 心内科 × 刘伟（今天上午）
INSERT IGNORE INTO registration (id, registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, queue_no, queue_ahead_count, estimated_wait_minutes, estimated_start_time, status, fee_amount, floor, room, called_at, created_at)
VALUES (5, @reg_t2, 3, 1, 2, @d1, '上午', 'A002', 0, 5, TIMESTAMP(@d1, '08:10:00'), 'IN_PROGRESS', 20.00, '2楼', '心内科诊室1', TIMESTAMP(@d1, '08:15:00'), @now);

-- REG006: 待就诊 - 神经内科 × 张明远（明天上午）
INSERT IGNORE INTO registration (id, registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, queue_no, queue_ahead_count, estimated_wait_minutes, estimated_start_time, status, fee_amount, floor, room, created_at)
VALUES (6, @reg_tm1, 3, 4, 1, @d2, '上午', 'A006', 5, 25, TIMESTAMP(@d2, '09:00:00'), 'PENDING', 20.00, '3楼', '神经内科诊室1', @now);

-- 5.3 patient003 张国强的挂号记录

-- REG007: 已完成 - 消化内科 × 孙丽（昨天下午）
INSERT IGNORE INTO registration (id, registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, queue_no, queue_ahead_count, estimated_wait_minutes, estimated_start_time, status, fee_amount, floor, room, completed_at, created_at)
VALUES (7, @reg_y3, 4, 3, 5, DATE_SUB(@today, INTERVAL 1 DAY), '下午', 'B003', 2, 10, TIMESTAMP(DATE_SUB(@today, INTERVAL 1 DAY), '14:00:00'), 'COMPLETED', 20.00, '2楼', '消化内科诊室2', TIMESTAMP(DATE_SUB(@today, INTERVAL 1 DAY), '15:00:00'), DATE_SUB(@now, INTERVAL 30 HOUR));

-- REG008: 待就诊 - 全科医学科 × 周平（今天上午）
INSERT IGNORE INTO registration (id, registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, queue_no, queue_ahead_count, estimated_wait_minutes, estimated_start_time, status, fee_amount, floor, room, created_at)
VALUES (8, @reg_t3, 4, 5, 6, @d1, '上午', 'A010', 6, 30, TIMESTAMP(@d1, '09:30:00'), 'PENDING', 20.00, '1楼', '全科诊室1', @now);

-- REG009: 已取消 - 呼吸内科（昨天）
INSERT IGNORE INTO registration (id, registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, queue_no, status, fee_amount, floor, room, cancelled_at, created_at)
VALUES (9, @reg_y4, 4, 2, 3, DATE_SUB(@today, INTERVAL 1 DAY), '上午', 'A009', 'CANCELLED', 20.00, '2楼', '呼吸内科诊室2', TIMESTAMP(DATE_SUB(@today, INTERVAL 1 DAY), '07:50:00'), DATE_SUB(@now, INTERVAL 40 HOUR));

-- 5.4 doctor001 张明远（神经内科）补充挂号
SET @reg_t10 = CONCAT('REG', @d1c, '0010');
SET @reg_t11 = CONCAT('REG', @d1c, '0011');
SET @reg_d2_12 = CONCAT('REG', @d2c, '0012');
SET @reg_d2_13 = CONCAT('REG', @d2c, '0013');
SET @reg_t14 = CONCAT('REG', @d1c, '0014');
SET @reg_y15 = CONCAT('REG', @ydc, '0015');

-- REG010: 待就诊 - 神经内科 × 张明远（今天上午）- 王小明（头痛复诊）
INSERT IGNORE INTO registration (id, registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, queue_no, queue_ahead_count, estimated_wait_minutes, estimated_start_time, status, fee_amount, floor, room, created_at)
VALUES (10, @reg_t10, 2, 4, 1, @d1, '上午', 'A004', 2, 10, TIMESTAMP(@d1, '08:20:00'), 'PENDING', 20.00, '3楼', '神经内科诊室1', @now);

-- REG011: 待就诊 - 神经内科 × 张明远（今天上午）- 李秀英（头晕待查）
INSERT IGNORE INTO registration (id, registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, queue_no, queue_ahead_count, estimated_wait_minutes, estimated_start_time, status, fee_amount, floor, room, created_at)
VALUES (11, @reg_t11, 3, 4, 1, @d1, '上午', 'A005', 3, 15, TIMESTAMP(@d1, '08:40:00'), 'PENDING', 20.00, '3楼', '神经内科诊室1', @now);

-- REG012: 待就诊 - 神经内科 × 张明远（明天上午）- 张国强（复查）
INSERT IGNORE INTO registration (id, registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, queue_no, queue_ahead_count, estimated_wait_minutes, estimated_start_time, status, fee_amount, floor, room, created_at)
VALUES (12, @reg_d2_12, 4, 4, 1, @d2, '上午', 'A007', 4, 20, TIMESTAMP(@d2, '08:30:00'), 'PENDING', 20.00, '3楼', '神经内科诊室1', @now);

-- REG013: 待就诊 - 神经内科 × 张明远（明天上午）- 李秀英（复诊）
INSERT IGNORE INTO registration (id, registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, queue_no, queue_ahead_count, estimated_wait_minutes, estimated_start_time, status, fee_amount, floor, room, created_at)
VALUES (13, @reg_d2_13, 3, 4, 1, @d2, '上午', 'A008', 5, 25, TIMESTAMP(@d2, '09:00:00'), 'PENDING', 20.00, '3楼', '神经内科诊室1', @now);

-- REG014: 就诊中 - 神经内科 × 张明远（今天上午）- 王小明
INSERT IGNORE INTO registration (id, registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, queue_no, queue_ahead_count, estimated_wait_minutes, estimated_start_time, status, fee_amount, floor, room, called_at, created_at)
VALUES (14, @reg_t14, 2, 4, 1, @d1, '上午', 'A001', 0, 0, TIMESTAMP(@d1, '08:00:00'), 'IN_PROGRESS', 20.00, '3楼', '神经内科诊室1', TIMESTAMP(@d1, '08:05:00'), @now);

-- REG015: 已完成 - 神经内科 × 张明远（昨天下午）- 张国强
INSERT IGNORE INTO registration (id, registration_no, patient_id, department_id, doctor_id, visit_date, time_slot, queue_no, queue_ahead_count, estimated_wait_minutes, estimated_start_time, status, fee_amount, floor, room, completed_at, created_at)
VALUES (15, @reg_y15, 4, 4, 1, DATE_SUB(@today, INTERVAL 1 DAY), '下午', 'B005', 2, 10, TIMESTAMP(DATE_SUB(@today, INTERVAL 1 DAY), '14:00:00'), 'COMPLETED', 20.00, '3楼', '神经内科诊室1', TIMESTAMP(DATE_SUB(@today, INTERVAL 1 DAY), '14:45:00'), DATE_SUB(@now, INTERVAL 28 HOUR));

-- 更新排班剩余号数
UPDATE doctor_schedule SET left_visit_count = left_visit_count - 3, left_quota = left_quota - 3 WHERE id = 1;  -- @d1上午 减3
UPDATE doctor_schedule SET left_visit_count = left_visit_count - 1, left_quota = left_quota - 1 WHERE id = 3;  -- @d2上午 减2

-- ══════════════════════════════════════════════
-- 6. 问诊记录
-- ══════════════════════════════════════════════

-- 6.1 王小明 - 神经内科（已完成）
SET @reg1 = (SELECT id FROM registration WHERE registration_no = @reg_y1);
INSERT IGNORE INTO consultation_record (id, registration_id, patient_id, doctor_id, department_id, chief_complaint, present_illness, past_history, physical_exam, initial_diagnosis, status, created_at)
VALUES (1, @reg1, 2, 1, 4,
  '反复头痛1个月，加重3天',
  '患者近1个月无明显诱因出现阵发性头痛，以前额部及颞部为主，呈搏动性疼痛，每次持续约2-3小时。近3天头痛加重，伴有轻微眩晕，无恶心呕吐。',
  '既往体健，否认高血压、糖尿病史，否认药物过敏史。',
  'T 36.5℃，P 78次/分，R 18次/分，BP 125/80mmHg。神清，双瞳孔等大等圆，对光反射灵敏，颈软无抵抗，神经系统检查未见明显阳性体征。',
  '紧张性头痛待查',
  'COMPLETED', DATE_SUB(@now, INTERVAL 35 HOUR));

-- 6.2 李秀英 - 心内科（已完成）
SET @reg4 = (SELECT id FROM registration WHERE registration_no = @reg_y2);
INSERT IGNORE INTO consultation_record (id, registration_id, patient_id, doctor_id, department_id, chief_complaint, present_illness, past_history, physical_exam, initial_diagnosis, status, created_at)
VALUES (2, @reg4, 3, 2, 1,
  '反复胸闷心悸1个月，加重1周',
  '患者近1个月来反复出现胸闷、心悸，活动后加重，休息后可缓解。近1周症状发作频繁，每日约2-3次，每次持续5-10分钟，伴气短、乏力。无胸痛、无晕厥。',
  '高血压病史5年，规律服用硝苯地平控释片30mg qd，血压控制在130-140/80-90mmHg。2型糖尿病史3年，服用二甲双胍0.5g bid，血糖控制尚可。',
  'T 36.3℃，P 88次/分，R 20次/分，BP 145/90mmHg。双肺呼吸音清，心率88次/分，律齐，各瓣膜听诊区未闻及病理性杂音。',
  '冠心病？稳定型心绞痛 高血压病2级 2型糖尿病',
  'COMPLETED', DATE_SUB(@now, INTERVAL 30 HOUR));

-- 6.3 张国强 - 消化内科（已完成）
SET @reg7 = (SELECT id FROM registration WHERE registration_no = @reg_y3);
INSERT IGNORE INTO consultation_record (id, registration_id, patient_id, doctor_id, department_id, chief_complaint, present_illness, past_history, physical_exam, initial_diagnosis, status, created_at)
VALUES (3, @reg7, 4, 5, 3,
  '上腹痛2周，反酸嗳气',
  '患者近2周来无明显诱因出现上腹部隐痛，呈阵发性，餐后明显，伴反酸、嗳气、腹胀。无恶心呕吐，无黑便，体重无明显变化。自服奥美拉唑症状可暂时缓解。',
  '高脂血症史2年，否认高血压、糖尿病史。磺胺类药物过敏。',
  'T 36.6℃，P 76次/分，R 16次/分，BP 125/80mmHg。腹平软，上腹部轻压痛，无反跳痛，肝脾未及，肠鸣音正常。',
  '慢性胃炎急性发作？胃食管反流病',
  'COMPLETED', DATE_SUB(@now, INTERVAL 28 HOUR));

-- 6.4 李秀英 - 心内科（就诊中）
SET @reg5 = (SELECT id FROM registration WHERE registration_no = @reg_t2);
INSERT IGNORE INTO consultation_record (id, registration_id, patient_id, doctor_id, department_id, chief_complaint, present_illness, past_history, physical_exam, initial_diagnosis, status, created_at)
VALUES (4, @reg5, 3, 2, 1,
  '血压控制不佳1周，伴头晕',
  '患者近1周自测血压波动大，收缩压波动在145-165mmHg之间，伴有头晕、头胀感。今晨测血压155/95mmHg。',
  '高血压病史5年，糖尿病史3年。',
  'T 36.5℃，P 82次/分，R 18次/分，BP 158/96mmHg。心肺听诊未见明显异常。',
  '高血压病2级（控制不佳）',
  'IN_PROGRESS', @now);

-- ══════════════════════════════════════════════
-- 7. 病历记录
-- ══════════════════════════════════════════════

-- 7.1 王小明 - 神经内科
SET @consult1 = (SELECT id FROM consultation_record WHERE registration_id = @reg1);
INSERT IGNORE INTO medical_record (id, patient_id, doctor_id, department_id, registration_id, chief_complaint, present_illness, past_history, physical_exam, diagnosis, treatment_advice, ai_generated, doctor_confirmed, visit_time, created_at)
VALUES (1, 2, 1, 4, @reg1,
  '反复头痛1个月，加重3天',
  '患者近1个月无明显诱因出现阵发性头痛，以前额部及颞部为主，呈搏动性疼痛，每次持续约2-3小时。近3天头痛加重，伴轻微眩晕。',
  '既往体健，否认高血压、糖尿病史。',
  'T 36.5℃，P 78次/分，BP 125/80mmHg。神经系统检查未见阳性体征。',
  '紧张性头痛',
  '1. 注意休息，避免劳累和精神紧张。2. 必要时口服布洛芬缓释胶囊 0.3g 每日2次。3. 若症状持续或加重，建议进一步行头颅CT检查。',
  TRUE, TRUE, TIMESTAMP(DATE_SUB(@today, INTERVAL 1 DAY), '09:15:00'), DATE_SUB(@now, INTERVAL 35 HOUR));

-- 7.2 李秀英 - 心内科
SET @consult2 = (SELECT id FROM consultation_record WHERE registration_id = @reg4);
INSERT IGNORE INTO medical_record (id, patient_id, doctor_id, department_id, registration_id, chief_complaint, present_illness, past_history, physical_exam, diagnosis, treatment_advice, ai_generated, doctor_confirmed, visit_time, created_at)
VALUES (2, 3, 2, 1, @reg4,
  '反复胸闷心悸1个月，加重1周',
  '患者近1个月反复胸闷心悸，活动后加重。近1周发作频繁，每日2-3次，伴气短乏力。',
  '高血压病史5年，糖尿病史3年。',
  'BP 145/90mmHg，心率88次/分，律齐，心肺听诊未见异常。',
  '冠心病待查，高血压病2级，2型糖尿病',
  '1. 建议行冠脉CTA或负荷心电图检查。2. 继续降压、降糖治疗。3. 加用阿司匹林肠溶片100mg qd抗血小板。4. 低盐低脂饮食，适量运动。',
  TRUE, TRUE, TIMESTAMP(DATE_SUB(@today, INTERVAL 1 DAY), '10:20:00'), DATE_SUB(@now, INTERVAL 30 HOUR));

-- 7.3 张国强 - 消化内科
SET @consult3 = (SELECT id FROM consultation_record WHERE registration_id = @reg7);
INSERT IGNORE INTO medical_record (id, patient_id, doctor_id, department_id, registration_id, chief_complaint, present_illness, past_history, physical_exam, diagnosis, treatment_advice, ai_generated, doctor_confirmed, visit_time, created_at)
VALUES (3, 4, 5, 3, @reg7,
  '上腹痛2周，伴反酸嗳气',
  '患者近2周上腹部隐痛，餐后明显，伴反酸、嗳气。自服奥美拉唑可缓解。',
  '高脂血症史2年。磺胺类药物过敏。',
  '腹平软，上腹部轻压痛，无反跳痛。',
  '慢性胃炎',
  '1. 建议胃镜检查明确诊断。2. 继续奥美拉唑20mg qd治疗2周。3. 避免辛辣刺激饮食，规律进餐。4. 幽门螺杆菌检测。',
  TRUE, TRUE, TIMESTAMP(DATE_SUB(@today, INTERVAL 1 DAY), '15:00:00'), DATE_SUB(@now, INTERVAL 28 HOUR));

-- ══════════════════════════════════════════════
-- 8. 处方
-- ══════════════════════════════════════════════

-- 8.1 王小明 - 紧张性头痛（待发药）
INSERT IGNORE INTO prescription (id, prescription_no, patient_id, doctor_id, department_id, registration_id, diagnosis, review_risk_level, review_result, review_suggestion, status, created_at)
VALUES (1, @rx_y1, 2, 1, 4, @reg1, '紧张性头痛', '低风险', 'APPROVED', '处方合理，无药物相互作用', 'PENDING_DISPENSE', DATE_SUB(@now, INTERVAL 34 HOUR));

SET @rx1 = (SELECT id FROM prescription WHERE prescription_no = @rx_y1);
INSERT IGNORE INTO prescription_item (id, prescription_id, drug_name, specification, dosage, frequency, usage_method, quantity)
VALUES
(1, @rx1, '布洛芬缓释胶囊', '0.3g*20粒', '0.3g', '每日2次', '口服，饭后服用', 2),
(2, @rx1, '盐酸氨溴索片', '30mg*20片', '30mg', '每日3次', '口服', 1);

-- 8.2 李秀英 - 冠心病待查（审核中）
INSERT IGNORE INTO prescription (id, prescription_no, patient_id, doctor_id, department_id, registration_id, diagnosis, review_risk_level, review_result, review_suggestion, status, created_at)
VALUES (2, @rx_y2, 3, 2, 1, @reg4, '冠心病待查，高血压病2级', '中风险', 'PENDING', '建议确认患者无阿司匹林禁忌症', 'PENDING_REVIEW', DATE_SUB(@now, INTERVAL 29 HOUR));

SET @rx2 = (SELECT id FROM prescription WHERE prescription_no = @rx_y2);
INSERT IGNORE INTO prescription_item (id, prescription_id, drug_name, specification, dosage, frequency, usage_method, quantity)
VALUES
(3, @rx2, '阿司匹林肠溶片', '100mg*30片', '100mg', '每日1次', '口服，饭后服用', 3),
(4, @rx2, '硝苯地平控释片', '30mg*7片', '30mg', '每日1次', '口服', 4);

-- 8.3 张国强 - 慢性胃炎（已发药）
INSERT IGNORE INTO prescription (id, prescription_no, patient_id, doctor_id, department_id, registration_id, diagnosis, status, created_at)
VALUES (3, @rx_y3, 4, 5, 3, @reg7, '慢性胃炎', 'DISPENSED', DATE_SUB(@now, INTERVAL 27 HOUR));

SET @rx3 = (SELECT id FROM prescription WHERE prescription_no = @rx_y3);
INSERT IGNORE INTO prescription_item (id, prescription_id, drug_name, specification, dosage, frequency, usage_method, quantity)
VALUES
(5, @rx3, '奥美拉唑肠溶片', '20mg*14片', '20mg', '每日1次', '口服，空腹服用', 2),
(6, @rx3, '铝碳酸镁咀嚼片', '0.5g*20片', '0.5g', '每日3次', '嚼碎后服用', 2);

-- 8.4 李秀英 - 复诊取药（已发药）
INSERT IGNORE INTO prescription (id, prescription_no, patient_id, doctor_id, department_id, registration_id, diagnosis, status, created_at)
VALUES (4, @rx_t1, 3, 2, 1, @reg5, '高血压病2级', 'DISPENSED', DATE_SUB(@now, INTERVAL 20 HOUR));

SET @rx4 = (SELECT id FROM prescription WHERE prescription_no = @rx_t1);
INSERT IGNORE INTO prescription_item (id, prescription_id, drug_name, specification, dosage, frequency, usage_method, quantity)
VALUES
(7, @rx4, '硝苯地平控释片', '30mg*7片', '30mg', '每日1次', '口服', 4),
(8, @rx4, '盐酸二甲双胍片', '0.5g*20片', '0.5g', '每日2次', '口服，餐后服用', 2);

-- ══════════════════════════════════════════════
-- 9. 检查 + 检验申请
-- ══════════════════════════════════════════════

-- 9.1 王小明 - 检查（已完成）
INSERT IGNORE INTO exam_order (id, order_no, patient_id, doctor_id, department_id, registration_id, exam_item_id, clinical_diagnosis, purpose, status, created_at)
VALUES (1, @eo_y1, 2, 1, 4, @reg1, 4, '紧张性头痛', '排除颅内器质性病变', 'COMPLETED', DATE_SUB(@now, INTERVAL 34 HOUR));

-- 9.2 王小明 - 检验（已完成）
INSERT IGNORE INTO lab_order (id, order_no, patient_id, doctor_id, department_id, registration_id, lab_item_id, clinical_diagnosis, purpose, status, created_at)
VALUES (1, @lo_y1, 2, 1, 4, @reg1, 1, '紧张性头痛', '常规检查评估全身状况', 'COMPLETED', DATE_SUB(@now, INTERVAL 34 HOUR));

-- 9.3 李秀英 - 检查（进行中 - 等待检查）
INSERT IGNORE INTO exam_order (id, order_no, patient_id, doctor_id, department_id, registration_id, exam_item_id, clinical_diagnosis, purpose, status, created_at)
VALUES (2, @eo_y2, 3, 2, 1, @reg4, 1, '冠心病待查', '评估心脏有无缺血改变', 'PENDING', DATE_SUB(@now, INTERVAL 28 HOUR));

-- 9.4 李秀英 - 检验（进行中 - 已采样）
INSERT IGNORE INTO lab_order (id, order_no, patient_id, doctor_id, department_id, registration_id, lab_item_id, clinical_diagnosis, purpose, status, created_at)
VALUES (2, @lo_y2, 3, 2, 1, @reg4, 2, '冠心病待查', '常规检查', 'PENDING', DATE_SUB(@now, INTERVAL 28 HOUR));

INSERT IGNORE INTO lab_order (id, order_no, patient_id, doctor_id, department_id, registration_id, lab_item_id, clinical_diagnosis, purpose, status, created_at)
VALUES (3, @lo_y3, 3, 2, 1, @reg4, 3, '冠心病待查', '评估肝功能基线', 'PENDING', DATE_SUB(@now, INTERVAL 28 HOUR));

-- 9.5 张国强 - 检查（待缴费/待检查）
INSERT IGNORE INTO exam_order (id, order_no, patient_id, doctor_id, department_id, registration_id, exam_item_id, clinical_diagnosis, purpose, status, created_at)
VALUES (3, @eo_y3, 4, 5, 3, @reg7, 3, '慢性胃炎', '排除肝胆疾病', 'PENDING', DATE_SUB(@now, INTERVAL 26 HOUR));

-- 9.6 张国强 - 检验（已完成）
INSERT IGNORE INTO lab_order (id, order_no, patient_id, doctor_id, department_id, registration_id, lab_item_id, clinical_diagnosis, purpose, status, created_at)
VALUES (4, @lo_y4, 4, 5, 3, @reg7, 1, '慢性胃炎', '常规检查', 'COMPLETED', DATE_SUB(@now, INTERVAL 26 HOUR));

INSERT IGNORE INTO lab_order (id, order_no, patient_id, doctor_id, department_id, registration_id, lab_item_id, clinical_diagnosis, purpose, status, created_at)
VALUES (5, @lo_y5, 4, 5, 3, @reg7, 4, '慢性胃炎', '评估肾功能', 'COMPLETED', DATE_SUB(@now, INTERVAL 26 HOUR));

-- 9.7 李秀英（复诊） - 检验（进行中）
INSERT IGNORE INTO lab_order (id, order_no, patient_id, doctor_id, department_id, registration_id, lab_item_id, clinical_diagnosis, purpose, status, created_at)
VALUES (6, @lo_t1, 3, 2, 1, @reg5, 5, '高血压控制不佳', '空腹血糖评估', 'PENDING', @now);

-- ══════════════════════════════════════════════
-- 10. 检查 + 检验结果
-- ══════════════════════════════════════════════

-- 10.1 王小明 - 头颅CT（正常）
SET @eo1 = (SELECT id FROM exam_order WHERE order_no = @eo_y1);
INSERT IGNORE INTO exam_result (id, patient_id, doctor_id, department_id, exam_order_id, exam_no, exam_item, exam_type, exam_time, summary, abnormal_flags, doctor_interpretation, ai_interpretation, created_at)
VALUES (1, 2, 1, 4, @eo1, @ct_y1, '头颅CT', 'CT平扫', DATE_SUB(@now, INTERVAL 33 HOUR),
  '头颅CT平扫显示：脑实质未见明显异常密度影，脑沟、脑裂未见增宽，中线结构居中。',
  '未见明显异常',
  '头颅CT未见明显异常，基本排除颅内出血、占位等器质性病变。',
  'CT影像未见明显异常，符合紧张性头痛的临床诊断。',
  DATE_SUB(@now, INTERVAL 33 HOUR));

-- 10.2 王小明 - 胸部CT（异常发现）
INSERT IGNORE INTO exam_result (id, patient_id, doctor_id, department_id, exam_order_id, exam_no, exam_item, exam_type, exam_time, summary, abnormal_flags, doctor_interpretation, ai_interpretation, created_at)
VALUES (2, 2, 1, 4, @eo1, @ct_y2, '胸部CT', 'CT平扫', DATE_SUB(@now, INTERVAL 33 HOUR),
  '双肺纹理增粗，右肺下叶可见斑片状高密度影，边缘模糊。',
  '右肺下叶斑片影，建议随访复查',
  '右肺下叶炎性改变可能，建议抗炎治疗后复查。',
  '影像表现符合肺部炎性改变，建议临床结合症状进一步评估。',
  DATE_SUB(@now, INTERVAL 33 HOUR));

-- 10.2.1 王小明 - 胸部CT确认病灶定位（演示数据）
INSERT IGNORE INTO exam_lesion (
  exam_result_id, exam_order_id, lesion_id, organ, side, position_label,
  x, y, z, measurement_text, description, doctor_note, source, status,
  source_task_id, source_version, doctor_id, created_at
)
VALUES (
  2, @eo1, 'L-DEMO-2-RLL', 'LUNG', 'RIGHT', '右肺下叶',
  -0.24, -0.18, 0.18, '右肺下叶斑片状高密度影',
  '右肺下叶可见斑片状高密度影，边缘模糊。',
  '建议结合临床情况随访复查。', 'DOCTOR_CONFIRMED', 'CONFIRMED',
  NULL, NULL, 1, DATE_SUB(@now, INTERVAL 33 HOUR)
);

-- 10.3 王小明 - 血常规（正常）
SET @lo1 = (SELECT id FROM lab_order WHERE order_no = @lo_y1);
INSERT IGNORE INTO lab_result (id, patient_id, doctor_id, department_id, lab_order_id, lab_no, lab_item_name, sample_type, lab_time, result_summary, abnormal_flags, doctor_interpretation, created_at)
VALUES (1, 2, 1, 4, @lo1, @lb_y1, '血常规', '静脉血', DATE_SUB(@now, INTERVAL 33 HOUR),
  'WBC 6.5×10^9/L, RBC 4.8×10^12/L, Hb 145g/L, PLT 210×10^9/L, NEUT% 65%',
  '未见明显异常',
  '血常规指标均在正常范围内，无感染或贫血迹象。',
  DATE_SUB(@now, INTERVAL 33 HOUR));

-- 10.4 张国强 - 血常规（正常）
SET @lo4 = (SELECT id FROM lab_order WHERE order_no = @lo_y4);
INSERT IGNORE INTO lab_result (id, patient_id, doctor_id, department_id, lab_order_id, lab_no, lab_item_name, sample_type, lab_time, result_summary, abnormal_flags, doctor_interpretation, created_at)
VALUES (2, 4, 5, 3, @lo4, @lb_y2, '血常规', '静脉血', DATE_SUB(@now, INTERVAL 25 HOUR),
  'WBC 7.2×10^9/L, RBC 5.0×10^12/L, Hb 152g/L, PLT 198×10^9/L',
  '未见明显异常',
  '血常规正常。',
  DATE_SUB(@now, INTERVAL 25 HOUR));

-- 10.5 张国强 - 肾功能（正常）
SET @lo5 = (SELECT id FROM lab_order WHERE order_no = @lo_y5);
INSERT IGNORE INTO lab_result (id, patient_id, doctor_id, department_id, lab_order_id, lab_no, lab_item_name, sample_type, lab_time, result_summary, abnormal_flags, doctor_interpretation, created_at)
VALUES (3, 4, 5, 3, @lo5, @lb_y3, '肾功能', '静脉血', DATE_SUB(@now, INTERVAL 25 HOUR),
  'Cr 72μmol/L, BUN 5.8mmol/L, UA 325μmol/L',
  '未见明显异常',
  '肾功能指标正常。',
  DATE_SUB(@now, INTERVAL 25 HOUR));

-- ══════════════════════════════════════════════
-- 11. 分诊数据
-- ══════════════════════════════════════════════

-- 11.1 王小明 - 头痛分诊（已完成）
INSERT IGNORE INTO triage_session (id, session_id, patient_id, status, started_at, completed_at, created_at)
VALUES (1, 'triage-session-001', 2, 'CONFIRMED', DATE_SUB(@now, INTERVAL 37 HOUR), DATE_SUB(@now, INTERVAL 36 HOUR), DATE_SUB(@now, INTERVAL 37 HOUR));

SET @ts1 = (SELECT id FROM triage_session WHERE session_id = 'triage-session-001');
INSERT IGNORE INTO triage_message (session_id, patient_id, role, question_key, content, created_at)
VALUES
(@ts1, 2, 'system',  NULL, '您好，我是AI智能分诊助手。请问您主要有哪些不适症状？', DATE_SUB(@now, INTERVAL 36 HOUR)),
(@ts1, 2, 'patient', 'main_symptom', '我最近总是头痛，特别是前额和太阳穴附近。', DATE_SUB(@now, INTERVAL 36 HOUR)),
(@ts1, 2, 'system',  NULL, '了解了。请问您的头痛是持续性的还是阵发性的？有没有伴随恶心、呕吐或视力模糊？', DATE_SUB(@now, INTERVAL 36 HOUR)),
(@ts1, 2, 'patient', 'pain_pattern', '阵发性的，一疼就是2-3小时。没有恶心呕吐，就是有点头晕。', DATE_SUB(@now, INTERVAL 36 HOUR)),
(@ts1, 2, 'system',  NULL, '好的，感谢您的回答。根据您的情况，建议您前往神经内科就诊。', DATE_SUB(@now, INTERVAL 36 HOUR));

INSERT IGNORE INTO triage_result (id, session_id, patient_id, symptom_description, risk_level, recommended_department_id, recommended_doctor_id, recommended_department, reason, suggestions_json, created_at)
VALUES (1, @ts1, 2, '阵发性头痛1个月，部位前额及颞部，伴轻度眩晕，无恶心呕吐', '低风险', 4, 1, '神经内科',
  '根据您描述的阵发性头痛、部位在前额和颞部、伴轻度眩晕等症状，初步判断适合神经内科就诊。',
  '["建议神经内科门诊就诊","必要时行头颅CT检查","注意休息，避免劳累"]',
  DATE_SUB(@now, INTERVAL 36 HOUR));

-- 11.2 李秀英 - 胸闷分诊（已完成）
INSERT IGNORE INTO triage_session (id, session_id, patient_id, status, started_at, completed_at, created_at)
VALUES (2, 'triage-session-002', 3, 'CONFIRMED', DATE_SUB(@now, INTERVAL 48 HOUR), DATE_SUB(@now, INTERVAL 47 HOUR), DATE_SUB(@now, INTERVAL 48 HOUR));

SET @ts2 = (SELECT id FROM triage_session WHERE session_id = 'triage-session-002');
INSERT IGNORE INTO triage_message (session_id, patient_id, role, question_key, content, created_at)
VALUES
(@ts2, 3, 'system',  NULL, '您好，我是AI智能分诊助手。请问您主要有哪些不适症状？', DATE_SUB(@now, INTERVAL 47 HOUR)),
(@ts2, 3, 'patient', 'main_symptom', '最近总是胸闷、心慌，走快了就喘不上气。', DATE_SUB(@now, INTERVAL 47 HOUR)),
(@ts2, 3, 'system',  NULL, '请问您有高血压、糖尿病或心脏病史吗？', DATE_SUB(@now, INTERVAL 47 HOUR)),
(@ts2, 3, 'patient', 'past_history', '我有高血压和糖尿病好几年了。', DATE_SUB(@now, INTERVAL 47 HOUR)),
(@ts2, 3, 'system',  NULL, '建议您尽快前往心内科就诊，考虑与心血管相关。', DATE_SUB(@now, INTERVAL 47 HOUR));

INSERT IGNORE INTO triage_result (id, session_id, patient_id, symptom_description, duration, age, gender, past_history, risk_level, recommended_department_id, recommended_doctor_id, recommended_department, reason)
VALUES (2, @ts2, 3, '胸闷心悸1个月，活动后加重，伴气短乏力', '1个月', 58, '女', '高血压病史5年，2型糖尿病史3年', '中风险', 1, 2, '心内科',
  '患者有高血压、糖尿病基础病史，出现胸闷心悸症状，需优先排查冠心病。');

-- 11.3 张国强 - 腹痛分诊（已完成）
INSERT IGNORE INTO triage_session (id, session_id, patient_id, status, started_at, completed_at, created_at)
VALUES (3, 'triage-session-003', 4, 'CONFIRMED', DATE_SUB(@now, INTERVAL 44 HOUR), DATE_SUB(@now, INTERVAL 43 HOUR), DATE_SUB(@now, INTERVAL 44 HOUR));

SET @ts3 = (SELECT id FROM triage_session WHERE session_id = 'triage-session-003');
INSERT IGNORE INTO triage_message (session_id, patient_id, role, question_key, content, created_at)
VALUES
(@ts3, 4, 'system',  NULL, '您好，我是AI智能分诊助手。请问您主要有哪些不适症状？', DATE_SUB(@now, INTERVAL 43 HOUR)),
(@ts3, 4, 'patient', 'main_symptom', '上腹疼了快两周了，吃完饭更明显，还反酸。', DATE_SUB(@now, INTERVAL 43 HOUR)),
(@ts3, 4, 'system',  NULL, '疼痛是隐痛还是剧痛？有没有黑便或呕血的情况？', DATE_SUB(@now, INTERVAL 43 HOUR)),
(@ts3, 4, 'patient', 'pain_type', '隐隐作痛，没有黑便。', DATE_SUB(@now, INTERVAL 43 HOUR)),
(@ts3, 4, 'system',  NULL, '建议您去消化内科就诊，可能需要做胃镜检查。', DATE_SUB(@now, INTERVAL 43 HOUR));

INSERT IGNORE INTO triage_result (id, session_id, patient_id, symptom_description, risk_level, recommended_department_id, recommended_doctor_id, recommended_department, reason, suggestions_json)
VALUES (3, @ts3, 4, '上腹痛2周，餐后明显，伴反酸嗳气', '低风险', 3, 5, '消化内科',
  '餐后上腹痛伴反酸嗳气，符合上消化道疾病特点。',
  '["建议消化内科门诊就诊","建议胃镜检查","幽门螺杆菌检测"]');

-- ══════════════════════════════════════════════
-- 12. 健康趋势（最近30天 × 3位患者）
-- ══════════════════════════════════════════════

-- 辅助：生成30天序列
DROP TEMPORARY TABLE IF EXISTS number_seq;
CREATE TEMPORARY TABLE number_seq (seq INT);
INSERT INTO number_seq
SELECT 0 UNION SELECT 1 UNION SELECT 2 UNION SELECT 3 UNION SELECT 4
UNION SELECT 5 UNION SELECT 6 UNION SELECT 7 UNION SELECT 8 UNION SELECT 9
UNION SELECT 10 UNION SELECT 11 UNION SELECT 12 UNION SELECT 13 UNION SELECT 14
UNION SELECT 15 UNION SELECT 16 UNION SELECT 17 UNION SELECT 18 UNION SELECT 19
UNION SELECT 20 UNION SELECT 21 UNION SELECT 22 UNION SELECT 23 UNION SELECT 24
UNION SELECT 25 UNION SELECT 26 UNION SELECT 27 UNION SELECT 28 UNION SELECT 29;

-- 12.1 王小明（年轻男性，健康）
INSERT IGNORE INTO patient_health_trend (patient_id, record_date, blood_pressure, heart_rate, blood_glucose, weight, summary)
SELECT 2, DATE_SUB(@today, INTERVAL seq DAY),
  CASE seq % 5 WHEN 0 THEN '118/76' WHEN 1 THEN '120/78' WHEN 2 THEN '122/80' WHEN 3 THEN '116/75' ELSE '120/78' END,
  70 + (seq % 6),
  ROUND(4.8 + (seq % 8) * 0.05, 1),
  67.5 + (seq % 4) * 0.3,
  CASE seq % 6
    WHEN 0 THEN '状态良好'
    WHEN 1 THEN '轻微头晕，注意休息'
    WHEN 2 THEN '血压正常'
    WHEN 3 THEN '睡眠质量一般'
    WHEN 4 THEN '适量运动'
    ELSE '饮食规律'
  END
FROM number_seq
WHERE NOT EXISTS (SELECT 1 FROM patient_health_trend WHERE patient_id = 2 AND record_date = DATE_SUB(@today, INTERVAL seq DAY));

-- 12.2 李秀英（中老年女性，高血压+糖尿病）
INSERT IGNORE INTO patient_health_trend (patient_id, record_date, blood_pressure, heart_rate, blood_glucose, weight, summary)
SELECT 3, DATE_SUB(@today, INTERVAL seq DAY),
  CASE
    WHEN seq < 5 THEN CONCAT(150 + (seq % 3) * 5, '/', 90 + (seq % 2) * 5)
    WHEN seq < 15 THEN CONCAT(140 + (seq % 4) * 3, '/', 85 + (seq % 3) * 2)
    ELSE CONCAT(130 + (seq % 5) * 2, '/', 82 + (seq % 3))
  END,
  78 + (seq % 7),
  ROUND(6.5 + (seq % 5) * 0.2 - (seq / 10), 1),
  65.0 + (seq % 5) * 0.4,
  CASE
    WHEN seq < 3 THEN '血压偏高，遵医嘱服药'
    WHEN seq < 10 THEN '血压有所下降'
    WHEN seq < 20 THEN '血糖控制中'
    ELSE '血压趋于平稳'
  END
FROM number_seq
WHERE NOT EXISTS (SELECT 1 FROM patient_health_trend WHERE patient_id = 3 AND record_date = DATE_SUB(@today, INTERVAL seq DAY));

-- 12.3 张国强（中年男性，高脂血症）
INSERT IGNORE INTO patient_health_trend (patient_id, record_date, blood_pressure, heart_rate, blood_glucose, weight, summary)
SELECT 4, DATE_SUB(@today, INTERVAL seq DAY),
  CASE
    WHEN seq % 4 = 0 THEN '128/82' WHEN seq % 4 = 1 THEN '132/84'
    WHEN seq % 4 = 2 THEN '126/80' ELSE '130/82'
  END,
  72 + (seq % 5),
  ROUND(5.0 + (seq % 6) * 0.1, 1),
  76.0 + (seq % 3) * 0.5,
  CASE seq % 4
    WHEN 0 THEN '注意控制饮食'
    WHEN 1 THEN '适量运动'
    WHEN 2 THEN '体重保持'
    ELSE '血脂复查'
  END
FROM number_seq
WHERE NOT EXISTS (SELECT 1 FROM patient_health_trend WHERE patient_id = 4 AND record_date = DATE_SUB(@today, INTERVAL seq DAY));

DROP TEMPORARY TABLE IF EXISTS number_seq;

-- ══════════════════════════════════════════════
-- 13. AI 日志
-- ══════════════════════════════════════════════

INSERT IGNORE INTO ai_call_log (id, scene, model, request_summary, response_summary, duration_millis, created_at) VALUES
(1, 'TRIAGE', 'Qwen/Qwen2.5-72B-Instruct', '{"symptoms":"头痛1个月","department":"神经内科"}', '{"recommendation":"建议神经内科就诊","risk":"低风险","confidence":0.85}', 2340, DATE_SUB(@now, INTERVAL 36 HOUR)),
(2, 'TRIAGE', 'Qwen/Qwen2.5-72B-Instruct', '{"symptoms":"胸闷心悸1个月","department":"心内科"}', '{"recommendation":"建议心内科就诊","risk":"中风险","confidence":0.78}', 2890, DATE_SUB(@now, INTERVAL 47 HOUR)),
(3, 'TRIAGE', 'Qwen/Qwen2.5-72B-Instruct', '{"symptoms":"上腹痛2周","department":"消化内科"}', '{"recommendation":"建议消化内科就诊","risk":"低风险","confidence":0.92}', 1950, DATE_SUB(@now, INTERVAL 43 HOUR)),
(4, 'MEDICAL_RECORD', 'Qwen/Qwen2.5-72B-Instruct', '{"diagnosis":"紧张性头痛","department":"神经内科"}', '{"generated":true,"confidence":0.88}', 4560, DATE_SUB(@now, INTERVAL 35 HOUR)),
(5, 'PRESCRIPTION_REVIEW', 'Qwen/Qwen2.5-72B-Instruct', '{"diagnosis":"冠心病","drugs":["阿司匹林","硝苯地平"]}', '{"risk":"中风险","suggestion":"确认无阿司匹林禁忌症"}', 3210, DATE_SUB(@now, INTERVAL 29 HOUR)),
(6, 'MEDICAL_RECORD', 'Qwen/Qwen2.5-72B-Instruct', '{"diagnosis":"冠心病待查","department":"心内科"}', '{"generated":true,"confidence":0.82}', 5120, DATE_SUB(@now, INTERVAL 30 HOUR)),
(7, 'MEDICAL_RECORD', 'Qwen/Qwen2.5-72B-Instruct', '{"diagnosis":"慢性胃炎","department":"消化内科"}', '{"generated":true,"confidence":0.91}', 3890, DATE_SUB(@now, INTERVAL 28 HOUR));

-- ══════════════════════════════════════════════
-- 14. 通知消息
-- ══════════════════════════════════════════════

INSERT IGNORE INTO notification_message (id, receiver_type, receiver_id, message_type, title, content, status, event_id, created_at) VALUES
(1, 'PATIENT', '2', 'APPOINTMENT_REMINDER', '就诊提醒', '您于明日08:00在神经内科有预约，请提前15分钟到达。', 'UNREAD', UUID(), DATE_SUB(@now, INTERVAL 12 HOUR)),
(2, 'PATIENT', '3', 'APPOINTMENT_REMINDER', '复诊提醒', '您的高血压复诊预约已确认，明日心内科08:00。', 'UNREAD', UUID(), DATE_SUB(@now, INTERVAL 12 HOUR)),
(3, 'PATIENT', '4', 'APPOINTMENT_REMINDER', '就诊提醒', '您于今日在全科医学科有预约，请按时就诊。', 'READ', UUID(), DATE_SUB(@now, INTERVAL 20 HOUR)),
(4, 'PATIENT', '2', 'EXAM_RESULT', '检查报告已出', '您的头颅CT检查报告已生成，请登录查看。', 'UNREAD', UUID(), DATE_SUB(@now, INTERVAL 32 HOUR)),
(5, 'PATIENT', '4', 'PRESCRIPTION_REMINDER', '用药提醒', '您的奥美拉唑肠溶片处方已审核通过，请及时取药。', 'READ', UUID(), DATE_SUB(@now, INTERVAL 26 HOUR)),
(6, 'PATIENT', '3', 'HEALTH_ADVICE', '健康建议', '根据您的健康数据，建议低盐低脂饮食，每日监测血压。', 'UNREAD', UUID(), DATE_SUB(@now, INTERVAL 6 HOUR));

-- ══════════════════════════════════════════════
-- 15. 药房库存 + 交易
-- ══════════════════════════════════════════════

-- 15.1 药房库存（20 味常用药）
INSERT IGNORE INTO pharmacy_inventory (id, drug_name, specification, stock_quantity, warning_threshold, enabled, created_at) VALUES
(1,  '阿莫西林胶囊',       '0.5g*24粒',  500, 50, TRUE, @now),
(2,  '布洛芬缓释胶囊',     '0.3g*20粒',  300, 30, TRUE, @now),
(3,  '硝苯地平控释片',     '30mg*7片',   200, 20, TRUE, @now),
(4,  '头孢克肟分散片',     '50mg*6片',   150, 20, TRUE, @now),
(5,  '奥美拉唑肠溶片',     '20mg*14片',  250, 30, TRUE, @now),
(6,  '阿司匹林肠溶片',     '100mg*30片', 400, 40, TRUE, @now),
(7,  '甲钴胺片',           '0.5mg*20片', 200, 20, TRUE, @now),
(8,  '对乙酰氨基酚片',     '500mg*20片', 350, 30, TRUE, @now),
(9,  '氨氯地平片',         '5mg*7片',    220, 20, TRUE, @now),
(10, '盐酸二甲双胍片',     '0.5g*20片',  260, 30, TRUE, @now),
(11, '氯雷他定片',         '10mg*6片',   180, 20, TRUE, @now),
(12, '蒙脱石散',           '3g*15袋',    140, 15, TRUE, @now),
(13, '盐酸氨溴索片',       '30mg*20片',  190, 20, TRUE, @now),
(14, '铝碳酸镁咀嚼片',     '0.5g*20片',  160, 15, TRUE, @now),
(15, '阿托伐他汀钙片',     '20mg*7片',   180, 20, TRUE, @now),
(16, '硫酸沙丁胺醇片',     '2.4mg*20片', 100, 10, TRUE, @now),
(17, '孟鲁司特钠片',       '10mg*7片',   120, 10, TRUE, @now),
(18, '维生素C片',          '100mg*100片', 300, 30, TRUE, @now),
(19, '复方甘草片',         '100片/瓶',   120, 15, TRUE, @now),
(20, '生理盐水',           '250ml',      500, 50, TRUE, @now);

-- 15.2 库存批次
INSERT IGNORE INTO pharmacy_inventory_batch (inventory_id, batch_no, manufacturer, production_date, expire_date, package_unit, min_unit, conversion_rate, package_quantity, min_unit_quantity, locked_min_unit_quantity)
SELECT id, CONCAT('BATCH', DATE_FORMAT(@now, '%Y%m'), LPAD(id, 3, '0')),
  CASE id % 4
    WHEN 0 THEN '山东齐鲁制药'
    WHEN 1 THEN '上海医药集团'
    WHEN 2 THEN '石家庄以岭药业'
    ELSE '北京同仁堂'
  END,
  DATE_SUB(@now, INTERVAL (id * 30) DAY),
  DATE_ADD(@now, INTERVAL (24 - id MOD 12) MONTH),
  'box', 'piece', 1, 1, stock_quantity, 0
FROM pharmacy_inventory
WHERE NOT EXISTS (SELECT 1 FROM pharmacy_inventory_batch WHERE inventory_id = pharmacy_inventory.id);

-- 15.3 药房交易记录
-- 发药：张国强的慢性胃炎处方（已发药）
SET @rx3_id = (SELECT id FROM prescription WHERE prescription_no = @rx_y3);
INSERT IGNORE INTO pharmacy_transaction (id, prescription_id, patient_id, operator_account_id, transaction_type, drug_name, specification, quantity, before_stock, after_stock, batch_no, remark, created_at)
VALUES (1, @rx3_id, 4, 9, 'DISPENSE', '奥美拉唑肠溶片', '20mg*14片', 2, 252, 250, 'BATCH202607005', '慢性胃炎发药', DATE_SUB(@now, INTERVAL 26 HOUR));

INSERT IGNORE INTO pharmacy_transaction (id, prescription_id, patient_id, operator_account_id, transaction_type, drug_name, specification, quantity, before_stock, after_stock, batch_no, remark, created_at)
VALUES (2, @rx3_id, 4, 9, 'DISPENSE', '铝碳酸镁咀嚼片', '0.5g*20片', 2, 162, 160, 'BATCH202607014', '慢性胃炎发药', DATE_SUB(@now, INTERVAL 26 HOUR));

-- 发药：李秀英的高血压处方（已发药）
SET @rx4_id = (SELECT id FROM prescription WHERE prescription_no = @rx_t1);
INSERT IGNORE INTO pharmacy_transaction (id, prescription_id, patient_id, operator_account_id, transaction_type, drug_name, specification, quantity, before_stock, after_stock, batch_no, remark, created_at)
VALUES (3, @rx4_id, 3, 9, 'DISPENSE', '硝苯地平控释片', '30mg*7片', 4, 204, 200, 'BATCH202607003', '高血压复诊取药', DATE_SUB(@now, INTERVAL 19 HOUR));

INSERT IGNORE INTO pharmacy_transaction (id, prescription_id, patient_id, operator_account_id, transaction_type, drug_name, specification, quantity, before_stock, after_stock, batch_no, remark, created_at)
VALUES (4, @rx4_id, 3, 9, 'DISPENSE', '盐酸二甲双胍片', '0.5g*20片', 2, 262, 260, 'BATCH202607010', '高血压复诊取药', DATE_SUB(@now, INTERVAL 19 HOUR));

-- ══════════════════════════════════════════════
-- 16. 设备管理数据
-- ══════════════════════════════════════════════

-- 16.1 设备分类（补充）
INSERT IGNORE INTO medical_device_category (id, category_code, category_name, remark, enabled, created_at) VALUES
(1, 'IMG',   '影像设备', 'CT、MRI、X光等影像检查设备', TRUE, @now),
(2, 'ULS',   '超声设备', '超声诊断设备', TRUE, @now),
(3, 'LAB',   '检验设备', '血液、尿液等检验分析设备', TRUE, @now),
(4, 'FUNC',  '功能检查设备', '心电图、肺功能等', TRUE, @now);

-- 16.2 设备资产
INSERT IGNORE INTO medical_device (id, device_code, device_name, category_id, department_id, department_name, manufacturer, model, location, status, purchase_date, created_at) VALUES
(1, 'CT-001',  '西门子CT扫描仪',    1, 5, '全科医学科', '西门子医疗',   'SOMATOM go.Up',    '影像科CT室1', 'ENABLED',  DATE_SUB(@now, INTERVAL 2 YEAR), @now),
(2, 'MRI-001', 'GE核磁共振成像仪',  1, 5, '全科医学科', 'GE医疗',       'SIGNA Architect',  '影像科MRI室', 'ENABLED',  DATE_SUB(@now, INTERVAL 3 YEAR), @now),
(3, 'ULS-001', '飞利浦超声诊断仪',  2, 1, '心内科',     '飞利浦医疗',   'EPIQ 7C',          '心内科超声室', 'USING',    DATE_SUB(@now, INTERVAL 1 YEAR), @now),
(4, 'ECG-001', '心电图机',          4, 5, '全科医学科', '迈瑞医疗',     'BeneHeart R12',    '功能检查室1', 'ENABLED',  DATE_SUB(@now, INTERVAL 1 YEAR), @now),
(5, 'LAB-001', '全自动生化分析仪',  3, 5, '全科医学科', '罗氏诊断',     'Cobas c702',       '检验科生化室', 'ENABLED',  DATE_SUB(@now, INTERVAL 4 YEAR), @now),
(6, 'XRAY-001','数字化X光机',       1, 5, '全科医学科', '岛津医疗',     'RADspeed Pro',     '影像科X光室', 'MAINTENANCE', DATE_SUB(@now, INTERVAL 5 YEAR), @now);

-- 16.3 设备维保记录
INSERT IGNORE INTO medical_device_maintenance (device_id, maintenance_type, description, operator_name, maintenance_time, next_maintenance_date, created_at) VALUES
(1, 'ROUTINE', '季度校准及软件更新', '设备科-陈工', DATE_SUB(@now, INTERVAL 30 DAY), DATE_ADD(@now, INTERVAL 60 DAY), @now),
(2, 'ROUTINE', '磁体冷却系统检查', '设备科-陈工', DATE_SUB(@now, INTERVAL 30 DAY), DATE_ADD(@now, INTERVAL 60 DAY), @now),
(3, 'ROUTINE', '探头校准及系统检查', '设备科-陈工', DATE_SUB(@now, INTERVAL 30 DAY), DATE_ADD(@now, INTERVAL 60 DAY), @now),
(4, 'ROUTINE', '电极更换及性能检测', '设备科-陈工', DATE_SUB(@now, INTERVAL 30 DAY), DATE_ADD(@now, INTERVAL 60 DAY), @now),
(5, 'ROUTINE', '光路校准及试剂残留清理', '设备科-陈工', DATE_SUB(@now, INTERVAL 30 DAY), DATE_ADD(@now, INTERVAL 60 DAY), @now),
(6, 'ROUTINE', '球管更换及系统大修', '设备科-陈工', @now, DATE_ADD(@now, INTERVAL 180 DAY), @now);

-- 16.4 设备使用记录
INSERT IGNORE INTO medical_device_usage_record (device_id, patient_name, doctor_name, used_at, created_at)
VALUES
(1, '王小明', '王影像', DATE_SUB(@now, INTERVAL 33 HOUR), DATE_SUB(@now, INTERVAL 33 HOUR)),
(5, '王小明', '李检验', DATE_SUB(@now, INTERVAL 33 HOUR), DATE_SUB(@now, INTERVAL 33 HOUR)),
(5, '张国强', '李检验', DATE_SUB(@now, INTERVAL 25 HOUR), DATE_SUB(@now, INTERVAL 25 HOUR)),
(4, '李秀英', '心电图室-王技师', DATE_SUB(@now, INTERVAL 30 HOUR), DATE_SUB(@now, INTERVAL 30 HOUR));

-- ══════════════════════════════════════════════
-- 实训演示邀请码（仅本地演示）：DEMO1-TRAIN，存 SHA-256(去横线大写后的码)
-- 正式试点请在"实训管理"里按场次新建邀请码，不要沿用本码。不预置学生账号。
-- ══════════════════════════════════════════════
INSERT IGNORE INTO training_invite (id, code_hash, label, max_uses, used_count, expires_at, enabled, created_by, created_at) VALUES
(1, 'bd1a2ed622f6d5c8dfe8c28fae0c0559d271c4a4fe4cb2c10a1bfc850bff5e3b', '本地演示', 50, 0, '2030-12-31 23:59:59', 1, 7, @now);

-- ══════════════════════════════════════════════
-- 验证
-- ══════════════════════════════════════════════
SELECT '种子数据已插入' AS status;
