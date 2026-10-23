-- Explicit capability groups keep CT, MRI, X-ray, ultrasound and laboratory
-- resources from being presented as interchangeable equipment.  The tables are
-- intentionally shared by inspection-service and business-service.
CREATE TABLE IF NOT EXISTS diagnostic_device_group (
  group_code VARCHAR(64) NOT NULL PRIMARY KEY,
  group_name VARCHAR(120) NOT NULL,
  resource_kind VARCHAR(16) NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  required_device_count INT NOT NULL DEFAULT 1,
  remark VARCHAR(500),
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS diagnostic_exam_device_requirement (
  exam_item_id BIGINT NOT NULL PRIMARY KEY,
  group_code VARCHAR(64) NOT NULL,
  required_device_count INT NOT NULL DEFAULT 1,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_exam_device_requirement_item FOREIGN KEY (exam_item_id) REFERENCES exam_item(id),
  CONSTRAINT fk_exam_device_requirement_group FOREIGN KEY (group_code) REFERENCES diagnostic_device_group(group_code),
  INDEX idx_exam_device_requirement_group (group_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS diagnostic_lab_device_requirement (
  lab_item_id BIGINT NOT NULL PRIMARY KEY,
  group_code VARCHAR(64) NOT NULL,
  required_device_count INT NOT NULL DEFAULT 1,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_lab_device_requirement_item FOREIGN KEY (lab_item_id) REFERENCES lab_item(id),
  CONSTRAINT fk_lab_device_requirement_group FOREIGN KEY (group_code) REFERENCES diagnostic_device_group(group_code),
  INDEX idx_lab_device_requirement_group (group_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- This migration is applied once by Flyway.  Keep the ALTER syntax compatible
-- with the MySQL 8.0 versions used by the demo image (some older 8.0 builds do
-- not accept IF NOT EXISTS on ADD COLUMN/ADD INDEX).
ALTER TABLE medical_device ADD COLUMN group_code VARCHAR(64) NULL;
ALTER TABLE medical_device ADD COLUMN group_name VARCHAR(120) NULL;
ALTER TABLE medical_device ADD INDEX idx_medical_device_group (group_code);

ALTER TABLE medical_device_usage_record ADD COLUMN lab_order_id BIGINT NULL;
ALTER TABLE medical_device_usage_record ADD INDEX idx_medical_device_usage_lab (lab_order_id, source);

INSERT IGNORE INTO medical_device_category (category_code, category_name, enabled, remark, created_at, updated_at)
VALUES ('LAB', 'Laboratory Equipment', TRUE, 'Laboratory analyser and manual review resources', NOW(6), NOW(6)),
       ('PROCEDURE', 'Procedure Equipment', TRUE, 'Procedure instruments and operating resources', NOW(6), NOW(6));

INSERT IGNORE INTO diagnostic_device_group (group_code, group_name, resource_kind, required_device_count, remark)
VALUES
 ('CT','CT 设备','EXAM',1,'多排螺旋 CT；CTA 还需要造影剂及注射泵等资源'),
 ('MRI','MRI 设备','EXAM',1,'磁共振设备'),
 ('XRAY','X 线设备','EXAM',1,'DR/数字 X 线设备'),
 ('US_GENERAL','通用超声设备','EXAM',1,'通用彩色多普勒超声'),
 ('US_CARDIAC','心脏超声设备','EXAM',1,'心脏探头及专用预设'),
 ('ECG_REST','常规心电设备','EXAM',1,'12 导联心电图'),
 ('ECG_HOLTER','动态心电设备','EXAM',1,'动态心电记录系统'),
 ('EEG','脑电设备','EXAM',1,'脑电采集设备'),
 ('EMG','肌电设备','EXAM',1,'肌电/神经传导仪'),
 ('PFT','肺功能设备','EXAM',1,'肺功能仪'),
 ('BMD','骨密度设备','EXAM',1,'双能 X 线骨密度仪'),
 ('SLEEP','睡眠监测设备','EXAM',1,'多导睡眠监测系统'),
 ('ENDOSCOPE_GI','消化内镜设备','EXAM',1,'胃镜/结肠镜系统'),
 ('ENDOSCOPE_BRONCH','支气管镜设备','EXAM',1,'支气管镜系统'),
 ('LARYNGOSCOPE','喉镜设备','EXAM',1,'喉镜系统'),
 ('PROCEDURE_LP','腰穿操作资源','EXAM',1,'腰穿操作台/器械包'),
 ('PROCEDURE_JOINT','关节穿刺操作资源','EXAM',1,'关节穿刺操作台/器械包'),
 ('PROCEDURE_BM','骨髓穿刺操作资源','EXAM',1,'骨髓穿刺操作台/器械包'),
 ('LAB_CBC','血液分析设备','LAB',1,'全自动血液分析仪'),
 ('LAB_COAG','凝血分析设备','LAB',1,'凝血分析仪'),
 ('LAB_ESR','血沉设备','LAB',1,'血沉仪'),
 ('LAB_CHEMISTRY','生化分析设备','LAB',1,'生化分析仪'),
 ('LAB_HBA1C','糖化血红蛋白设备','LAB',1,'糖化血红蛋白分析仪'),
 ('LAB_INFLAMMATION','炎症分析设备','LAB',1,'炎症指标分析平台；具体试剂/判读按项目配置'),
 ('LAB_IMMUNOLOGY','免疫分析设备','LAB',1,'化学发光免疫分析仪'),
 ('LAB_URINALYSIS','尿液分析设备','LAB',1,'尿液分析/尿沉渣系统'),
 ('LAB_FECAL','粪便镜检资源','LAB',1,'粪便镜检工作站'),
 ('LAB_MICROBIOLOGY','微生物培养设备','LAB',1,'培养与药敏系统'),
 ('LAB_PATHOLOGY','病理制片阅片资源','LAB',1,'病理制片/阅片工作站'),
 ('LAB_SEMEN','精液分析资源','LAB',1,'精液分析工作站'),
 ('LAB_BREATH','呼气检测设备','LAB',1,'13C 呼气检测仪'),
 ('LAB_RAPID_ANTIGEN','快检判读资源','LAB',1,'快检判读工作站'),
 ('LAB_MANUAL','手工判读资源','LAB',1,'无结构化分析设备时的记录和复核资源'),
 ('EXAM_MANUAL','其他检查操作资源','EXAM',1,'未纳入目录的检查项目必须由管理员确认，不得替代专用设备');

-- Existing demo assets retain their identity but receive an explicit capability.
UPDATE medical_device SET group_code = CASE
  WHEN device_code LIKE 'CT-%' OR device_name LIKE '%CT%' THEN 'CT'
  WHEN device_code LIKE 'ECG-%' OR device_name LIKE '%心电图%' THEN 'ECG_REST'
  WHEN device_code LIKE 'ULS-%' OR device_name LIKE '%超声%' THEN 'US_GENERAL'
  ELSE group_code END,
 group_name = CASE
  WHEN device_code LIKE 'CT-%' OR device_name LIKE '%CT%' THEN 'CT 设备'
  WHEN device_code LIKE 'ECG-%' OR device_name LIKE '%心电图%' THEN '常规心电设备'
  WHEN device_code LIKE 'ULS-%' OR device_name LIKE '%超声%' THEN '通用超声设备'
  ELSE group_name END
 WHERE group_code IS NULL;

-- One enabled, clearly synthetic resource per capability group.  These are only
-- for the demo workflow; real hospital assets are entered by an administrator.
INSERT IGNORE INTO medical_device
 (device_code, device_name, group_code, group_name, category_id, department_id, department_name,
  manufacturer, model, location, status, remark, created_at, updated_at)
SELECT CONCAT('DEMO-', g.group_code, '-001'), CONCAT('演示·', g.group_name), g.group_code, g.group_name,
       c.id, COALESCE((SELECT id FROM department ORDER BY id LIMIT 1), 1), '演示检查检验区',
       'CloudBrain Demo', 'DEMO-1', '演示资源区', 'ENABLED', '演示虚拟设备/操作资源，仅用于教学和流程演示', NOW(6), NOW(6)
FROM diagnostic_device_group g
JOIN medical_device_category c ON c.category_code = CASE
  WHEN g.resource_kind = 'LAB' THEN 'LAB'
  WHEN g.group_code LIKE 'PROCEDURE_%' THEN 'PROCEDURE'
  WHEN g.group_code IN ('CT','MRI','XRAY','US_GENERAL','US_CARDIAC') THEN 'IMG'
  ELSE 'FUNCTION' END
WHERE NOT EXISTS (SELECT 1 FROM medical_device d WHERE d.device_code = CONCAT('DEMO-', g.group_code, '-001'));

-- Exam item capability mapping. The profile code is used where available;
-- names cover legacy and newly seeded catalog entries.
INSERT IGNORE INTO diagnostic_exam_device_requirement (exam_item_id, group_code, required_device_count)
SELECT id, CASE
 WHEN name REGEXP 'CT|冠脉 CTA' THEN 'CT'
 WHEN name LIKE '%MRI%' THEN 'MRI'
 WHEN name LIKE '%X 线%' OR name LIKE '%X线%' THEN 'XRAY'
 WHEN name = '心脏彩超' THEN 'US_CARDIAC'
 WHEN name LIKE '%超声%' THEN 'US_GENERAL'
 WHEN name = '心电图' THEN 'ECG_REST'
 WHEN name LIKE '%动态心电%' THEN 'ECG_HOLTER'
 WHEN name = '脑电图' THEN 'EEG'
 WHEN name = '肌电图' THEN 'EMG'
 WHEN name LIKE '%肺功能%' THEN 'PFT'
 WHEN name LIKE '%骨密度%' THEN 'BMD'
 WHEN name LIKE '%睡眠呼吸%' THEN 'SLEEP'
 WHEN name IN ('胃镜检查','结肠镜检查') THEN 'ENDOSCOPE_GI'
 WHEN name = '支气管镜检查' THEN 'ENDOSCOPE_BRONCH'
 WHEN name = '喉镜检查' THEN 'LARYNGOSCOPE'
 WHEN name = '腰椎穿刺' THEN 'PROCEDURE_LP'
 WHEN name = '关节腔穿刺' THEN 'PROCEDURE_JOINT'
 WHEN name = '骨髓穿刺' THEN 'PROCEDURE_BM'
 ELSE 'EXAM_MANUAL' END, 1
FROM exam_item WHERE enabled = TRUE;

INSERT IGNORE INTO diagnostic_lab_device_requirement (lab_item_id, group_code, required_device_count)
SELECT id, CASE
 WHEN name IN ('血常规','网织红细胞计数') THEN 'LAB_CBC'
 WHEN name = '凝血四项' THEN 'LAB_COAG'
 WHEN name = '红细胞沉降率' THEN 'LAB_ESR'
 WHEN name IN ('肝功能','肝功能全套','肾功能','肾功能三项','血糖','血脂四项','心肌酶谱','血清电解质','淀粉酶','脂肪酶','尿酸','同型半胱氨酸') THEN 'LAB_CHEMISTRY'
 WHEN name = '糖化血红蛋白' THEN 'LAB_HBA1C'
 WHEN name IN ('C 反应蛋白','高敏 C 反应蛋白','降钙素原','白介素-6') THEN 'LAB_INFLAMMATION'
 WHEN category LIKE '%免疫%' THEN 'LAB_IMMUNOLOGY'
 WHEN category LIKE '%尿%' THEN 'LAB_URINALYSIS'
 WHEN category LIKE '%粪便%' THEN 'LAB_FECAL'
 WHEN name LIKE '%抗原%' THEN 'LAB_RAPID_ANTIGEN'
 WHEN category LIKE '%微生物%' OR name LIKE '%培养%' THEN 'LAB_MICROBIOLOGY'
 WHEN category LIKE '%病理%' THEN 'LAB_PATHOLOGY'
 WHEN name = '精液常规' THEN 'LAB_SEMEN'
 WHEN name LIKE '%呼气%' OR name LIKE '%幽门螺杆菌%' THEN 'LAB_BREATH'
 ELSE 'LAB_MANUAL' END, 1
FROM lab_item WHERE enabled = TRUE;
