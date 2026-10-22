-- V76__refine_device_categories.sql
-- Refine medical_device_category: split the catch-all IMG / FUNCTION / FUNC
-- buckets into clinically distinct categories and re-home devices by their
-- capability group_code. Nothing is deleted; existing group_code values are
-- only backfilled, never rewritten; DEMO- devices are never disabled.
--
-- Idempotent: every INSERT is guarded by NOT EXISTS (plus the existing unique
-- keys on category_code / category_name / device_code) and every UPDATE is a
-- stable assignment, so re-running this script inserts no duplicates.

SET NAMES utf8mb4;

-- --------------------------------------------------------------------------
-- 1. Insert clinically distinct categories if missing (enabled = 1).
-- --------------------------------------------------------------------------
INSERT INTO medical_device_category (category_code, category_name, enabled, remark, created_at, updated_at)
SELECT 'CT', 'CT 计算机断层设备', 1, 'CT、CTA 等计算机断层扫描设备', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM medical_device_category WHERE category_code = 'CT');

INSERT INTO medical_device_category (category_code, category_name, enabled, remark, created_at, updated_at)
SELECT 'MRI', 'MRI 磁共振设备', 1, '磁共振成像检查设备', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM medical_device_category WHERE category_code = 'MRI');

INSERT INTO medical_device_category (category_code, category_name, enabled, remark, created_at, updated_at)
SELECT 'XRAY', 'XRAY 数字X线设备', 1, 'DR、CR 等数字 X 线摄影设备', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM medical_device_category WHERE category_code = 'XRAY');

INSERT INTO medical_device_category (category_code, category_name, enabled, remark, created_at, updated_at)
SELECT 'US', 'US 超声设备', 1, '腹部、心脏、血管等超声诊断设备', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM medical_device_category WHERE category_code = 'US');

INSERT INTO medical_device_category (category_code, category_name, enabled, remark, created_at, updated_at)
SELECT 'ECG', 'ECG 心电设备', 1, '常规、动态与运动心电检查设备', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM medical_device_category WHERE category_code = 'ECG');

INSERT INTO medical_device_category (category_code, category_name, enabled, remark, created_at, updated_at)
SELECT 'NEURO', 'NEURO 神经电生理设备', 1, '脑电图、肌电图等神经电生理检查设备', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM medical_device_category WHERE category_code = 'NEURO');

INSERT INTO medical_device_category (category_code, category_name, enabled, remark, created_at, updated_at)
SELECT 'ENDO', 'ENDO 内镜设备', 1, '胃镜、肠镜、支气管镜、喉镜等内镜设备', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM medical_device_category WHERE category_code = 'ENDO');

INSERT INTO medical_device_category (category_code, category_name, enabled, remark, created_at, updated_at)
SELECT 'RESP', 'RESP 呼吸与睡眠设备', 1, '肺功能、睡眠监测等呼吸相关检查设备', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM medical_device_category WHERE category_code = 'RESP');

INSERT INTO medical_device_category (category_code, category_name, enabled, remark, created_at, updated_at)
SELECT 'BMD', 'BMD 骨密度设备', 1, '双能 X 线骨密度检测设备', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM medical_device_category WHERE category_code = 'BMD');

-- Rename the existing LAB / PROCEDURE categories (stable, idempotent).
UPDATE medical_device_category
SET category_name = '检验分析设备', remark = '血液、生化、免疫、微生物等分析设备', updated_at = NOW(6)
WHERE category_code = 'LAB';

UPDATE medical_device_category
SET category_name = '操作与穿刺资源', remark = '腰穿、关节穿刺、骨髓穿刺等操作资源', updated_at = NOW(6)
WHERE category_code = 'PROCEDURE';

-- --------------------------------------------------------------------------
-- 2. Backfill group_code/group_name only when empty (never rewrite).
-- --------------------------------------------------------------------------
UPDATE medical_device SET group_code = 'CT', group_name = 'CT 设备', updated_at = NOW(6)
WHERE device_code = 'CT-001' AND group_code IS NULL;

UPDATE medical_device SET group_code = 'ECG_REST', group_name = '常规心电设备', updated_at = NOW(6)
WHERE device_code = 'ECG-001' AND group_code IS NULL;

UPDATE medical_device SET group_code = 'XRAY', group_name = 'X 线设备', updated_at = NOW(6)
WHERE device_code = 'XRAY-001' AND group_code IS NULL;

UPDATE medical_device SET group_code = 'LAB_CHEMISTRY', group_name = '生化分析设备', updated_at = NOW(6)
WHERE device_code = 'LAB-001' AND group_code IS NULL;

UPDATE medical_device SET group_code = 'US_GENERAL', group_name = '通用超声设备', updated_at = NOW(6)
WHERE device_code IN ('ULS-002', 'ULS-003') AND group_code IS NULL;

-- --------------------------------------------------------------------------
-- 3. Re-home category_id by group_code (categories created above).
-- --------------------------------------------------------------------------
UPDATE medical_device d JOIN medical_device_category c ON c.category_code = 'CT'
SET d.category_id = c.id, d.updated_at = NOW(6)
WHERE d.group_code = 'CT';

UPDATE medical_device d JOIN medical_device_category c ON c.category_code = 'MRI'
SET d.category_id = c.id, d.updated_at = NOW(6)
WHERE d.group_code = 'MRI';

UPDATE medical_device d JOIN medical_device_category c ON c.category_code = 'XRAY'
SET d.category_id = c.id, d.updated_at = NOW(6)
WHERE d.group_code = 'XRAY';

UPDATE medical_device d JOIN medical_device_category c ON c.category_code = 'US'
SET d.category_id = c.id, d.updated_at = NOW(6)
WHERE d.group_code IN ('US_GENERAL', 'US_CARDIAC');

UPDATE medical_device d JOIN medical_device_category c ON c.category_code = 'ECG'
SET d.category_id = c.id, d.updated_at = NOW(6)
WHERE d.group_code IN ('ECG_REST', 'ECG_HOLTER');

UPDATE medical_device d JOIN medical_device_category c ON c.category_code = 'NEURO'
SET d.category_id = c.id, d.updated_at = NOW(6)
WHERE d.group_code IN ('EEG', 'EMG');

UPDATE medical_device d JOIN medical_device_category c ON c.category_code = 'ENDO'
SET d.category_id = c.id, d.updated_at = NOW(6)
WHERE d.group_code IN ('ENDOSCOPE_GI', 'ENDOSCOPE_BRONCH', 'LARYNGOSCOPE');

UPDATE medical_device d JOIN medical_device_category c ON c.category_code = 'RESP'
SET d.category_id = c.id, d.updated_at = NOW(6)
WHERE d.group_code IN ('PFT', 'SLEEP');

UPDATE medical_device d JOIN medical_device_category c ON c.category_code = 'BMD'
SET d.category_id = c.id, d.updated_at = NOW(6)
WHERE d.group_code = 'BMD';

UPDATE medical_device d JOIN medical_device_category c ON c.category_code = 'LAB'
SET d.category_id = c.id, d.updated_at = NOW(6)
WHERE d.group_code LIKE 'LAB\_%';

UPDATE medical_device d JOIN medical_device_category c ON c.category_code = 'PROCEDURE'
SET d.category_id = c.id, d.updated_at = NOW(6)
WHERE LEFT(d.group_code, 10) = 'PROCEDURE_' OR d.group_code = 'EXAM_MANUAL';

-- --------------------------------------------------------------------------
-- 4. Localize legacy demo device names (only when still English).
-- --------------------------------------------------------------------------
UPDATE medical_device SET device_name = '胸部 CT 扫描仪', updated_at = NOW(6)
WHERE device_code = 'CT-001' AND device_name = 'Chest CT';

UPDATE medical_device SET device_name = '十二导联心电图机', updated_at = NOW(6)
WHERE device_code = 'ECG-001' AND device_name = '12-lead ECG Machine';

-- --------------------------------------------------------------------------
-- 5. Insert new devices (skip when device_code already exists).
-- --------------------------------------------------------------------------
INSERT INTO medical_device (
  device_code, device_name, category_id, department_id, department_name,
  group_code, group_name, manufacturer, model, location, status, purchase_date,
  remark, created_at, updated_at
)
SELECT
  'CT-002', '头颅 64 排 CT',
  (SELECT id FROM medical_device_category WHERE category_code = 'CT'),
  COALESCE((SELECT id FROM department WHERE name = '神经内科' LIMIT 1), 1), '神经内科',
  'CT', 'CT 设备', '西门子医疗', 'SOMATOM go.Top', '影像科CT室2',
  'ENABLED', '2025-03-01', '头颅 CT', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM medical_device WHERE device_code = 'CT-002');

INSERT INTO medical_device (
  device_code, device_name, category_id, department_id, department_name,
  group_code, group_name, manufacturer, model, location, status, purchase_date,
  remark, created_at, updated_at
)
SELECT
  'MRI-001', '头部磁共振成像仪',
  (SELECT id FROM medical_device_category WHERE category_code = 'MRI'),
  COALESCE((SELECT id FROM department WHERE name = '神经内科' LIMIT 1), 1), '神经内科',
  'MRI', 'MRI 设备', 'GE医疗', 'SIGNA Architect', '影像科MRI室',
  'ENABLED', '2025-03-01', '头颅 MRI', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM medical_device WHERE device_code = 'MRI-001');

INSERT INTO medical_device (
  device_code, device_name, category_id, department_id, department_name,
  group_code, group_name, manufacturer, model, location, status, purchase_date,
  remark, created_at, updated_at
)
SELECT
  'US-CARD-001', '心脏彩色多普勒超声仪',
  (SELECT id FROM medical_device_category WHERE category_code = 'US'),
  COALESCE((SELECT id FROM department WHERE name = '心内科' LIMIT 1), 1), '心内科',
  'US_CARDIAC', '心脏超声设备', '飞利浦医疗', 'EPIQ CVx', '心内科超声室',
  'ENABLED', '2025-03-01', '心脏超声', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM medical_device WHERE device_code = 'US-CARD-001');

INSERT INTO medical_device (
  device_code, device_name, category_id, department_id, department_name,
  group_code, group_name, manufacturer, model, location, status, purchase_date,
  remark, created_at, updated_at
)
SELECT
  'ECG-002', '动态心电图记录仪',
  (SELECT id FROM medical_device_category WHERE category_code = 'ECG'),
  COALESCE((SELECT id FROM department WHERE name = '心内科' LIMIT 1), 1), '心内科',
  'ECG_HOLTER', '动态心电设备', '迈瑞医疗', 'BeneHeart R12A', '心内科功能室',
  'ENABLED', '2025-03-01', '动态心电', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM medical_device WHERE device_code = 'ECG-002');

INSERT INTO medical_device (
  device_code, device_name, category_id, department_id, department_name,
  group_code, group_name, manufacturer, model, location, status, purchase_date,
  remark, created_at, updated_at
)
SELECT
  'EEG-001', '数字脑电图仪',
  (SELECT id FROM medical_device_category WHERE category_code = 'NEURO'),
  COALESCE((SELECT id FROM department WHERE name = '神经内科' LIMIT 1), 1), '神经内科',
  'EEG', '脑电设备', '日本光电', 'EEG-1200', '神经电生理室',
  'ENABLED', '2025-03-01', '脑电图', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM medical_device WHERE device_code = 'EEG-001');

INSERT INTO medical_device (
  device_code, device_name, category_id, department_id, department_name,
  group_code, group_name, manufacturer, model, location, status, purchase_date,
  remark, created_at, updated_at
)
SELECT
  'EMG-001', '肌电图与诱发电位仪',
  (SELECT id FROM medical_device_category WHERE category_code = 'NEURO'),
  COALESCE((SELECT id FROM department WHERE name = '神经内科' LIMIT 1), 1), '神经内科',
  'EMG', '肌电设备', '尼高力', 'VikingQuest', '神经电生理室',
  'ENABLED', '2025-03-01', '肌电', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM medical_device WHERE device_code = 'EMG-001');

INSERT INTO medical_device (
  device_code, device_name, category_id, department_id, department_name,
  group_code, group_name, manufacturer, model, location, status, purchase_date,
  remark, created_at, updated_at
)
SELECT
  'PFT-001', '肺功能仪',
  (SELECT id FROM medical_device_category WHERE category_code = 'RESP'),
  COALESCE((SELECT id FROM department WHERE name = '呼吸内科' LIMIT 1), 1), '呼吸内科',
  'PFT', '肺功能设备', '耶格', 'Vyntus BODY', '呼吸功能室',
  'ENABLED', '2025-03-01', '肺功能', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM medical_device WHERE device_code = 'PFT-001');

INSERT INTO medical_device (
  device_code, device_name, category_id, department_id, department_name,
  group_code, group_name, manufacturer, model, location, status, purchase_date,
  remark, created_at, updated_at
)
SELECT
  'SLEEP-001', '多导睡眠监测仪',
  (SELECT id FROM medical_device_category WHERE category_code = 'RESP'),
  COALESCE((SELECT id FROM department WHERE name = '呼吸内科' LIMIT 1), 1), '呼吸内科',
  'SLEEP', '睡眠监测设备', '飞利浦医疗', 'Alice 6', '睡眠监测室',
  'ENABLED', '2025-03-01', '睡眠监测', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM medical_device WHERE device_code = 'SLEEP-001');

INSERT INTO medical_device (
  device_code, device_name, category_id, department_id, department_name,
  group_code, group_name, manufacturer, model, location, status, purchase_date,
  remark, created_at, updated_at
)
SELECT
  'LAB-002', '全自动血液分析仪',
  (SELECT id FROM medical_device_category WHERE category_code = 'LAB'),
  COALESCE((SELECT id FROM department WHERE name = '全科医学科' LIMIT 1), 1), '全科医学科',
  'LAB_CBC', '血液分析设备', '希森美康', 'XN-1000', '检验科血液室',
  'ENABLED', '2025-03-01', '血常规', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM medical_device WHERE device_code = 'LAB-002');

INSERT INTO medical_device (
  device_code, device_name, category_id, department_id, department_name,
  group_code, group_name, manufacturer, model, location, status, purchase_date,
  remark, created_at, updated_at
)
SELECT
  'LAB-003', '化学发光免疫分析仪',
  (SELECT id FROM medical_device_category WHERE category_code = 'LAB'),
  COALESCE((SELECT id FROM department WHERE name = '全科医学科' LIMIT 1), 1), '全科医学科',
  'LAB_IMMUNOLOGY', '免疫分析设备', '罗氏诊断', 'Cobas e801', '检验科免疫室',
  'ENABLED', '2025-03-01', '免疫发光', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM medical_device WHERE device_code = 'LAB-003');

INSERT INTO medical_device (
  device_code, device_name, category_id, department_id, department_name,
  group_code, group_name, manufacturer, model, location, status, purchase_date,
  remark, created_at, updated_at
)
SELECT
  'LAB-004', '尿液分析流水线',
  (SELECT id FROM medical_device_category WHERE category_code = 'LAB'),
  COALESCE((SELECT id FROM department WHERE name = '全科医学科' LIMIT 1), 1), '全科医学科',
  'LAB_URINALYSIS', '尿液分析设备', '希森美康', 'UN-9000', '检验科尿液室',
  'ENABLED', '2025-03-01', '尿常规', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM medical_device WHERE device_code = 'LAB-004');

INSERT INTO medical_device (
  device_code, device_name, category_id, department_id, department_name,
  group_code, group_name, manufacturer, model, location, status, purchase_date,
  remark, created_at, updated_at
)
SELECT
  'LAB-005', '凝血分析仪',
  (SELECT id FROM medical_device_category WHERE category_code = 'LAB'),
  COALESCE((SELECT id FROM department WHERE name = '全科医学科' LIMIT 1), 1), '全科医学科',
  'LAB_COAG', '凝血分析设备', '思塔高', 'STA-R Max', '检验科凝血室',
  'ENABLED', '2025-03-01', '凝血', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM medical_device WHERE device_code = 'LAB-005');

INSERT INTO medical_device (
  device_code, device_name, category_id, department_id, department_name,
  group_code, group_name, manufacturer, model, location, status, purchase_date,
  remark, created_at, updated_at
)
SELECT
  'ENDO-001', '电子胃镜系统',
  (SELECT id FROM medical_device_category WHERE category_code = 'ENDO'),
  COALESCE((SELECT id FROM department WHERE name = '消化内科' LIMIT 1), 1), '消化内科',
  'ENDOSCOPE_GI', '消化内镜设备', '奥林巴斯', 'EVIS X1', '内镜中心胃镜室',
  'ENABLED', '2025-03-01', '胃镜', NOW(6), NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM medical_device WHERE device_code = 'ENDO-001');

-- --------------------------------------------------------------------------
-- 6. Disable the legacy catch-all categories only when no device still
--    references them (never delete, never disable a referenced bucket).
-- --------------------------------------------------------------------------
UPDATE medical_device_category c
SET c.enabled = 0, c.remark = '已停用，设备已划入细分分类', c.updated_at = NOW(6)
WHERE c.category_code IN ('IMG', 'FUNCTION', 'FUNC')
  AND NOT EXISTS (SELECT 1 FROM medical_device d WHERE d.category_id = c.id);
