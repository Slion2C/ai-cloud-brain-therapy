-- Abdominal ultrasound exams had no free device to register: the only ultrasound unit (ULS-001) is marked USING.
INSERT INTO medical_device (
  device_code, device_name, category_id, department_id, department_name,
  manufacturer, model, location, status, purchase_date, remark, created_at, updated_at
)
SELECT
  'ULS-002', '腹部彩色多普勒超声诊断仪', c.id, COALESCE((SELECT d.id FROM department d WHERE d.name = '全科医学科' LIMIT 1), 1),
  COALESCE((SELECT d.name FROM department d WHERE d.name = '全科医学科' LIMIT 1), '全科医学科'),
  'Mindray', 'Resona 7', '影像科超声1室', 'ENABLED', '2025-06-01',
  '演示设备：腹部超声', CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6)
FROM medical_device_category c
WHERE c.category_code = 'IMG'
  AND NOT EXISTS (SELECT 1 FROM medical_device WHERE device_code = 'ULS-002');

INSERT INTO medical_device (
  device_code, device_name, category_id, department_id, department_name,
  manufacturer, model, location, status, purchase_date, remark, created_at, updated_at
)
SELECT
  'ULS-003', '腹部超声诊断仪', c.id, COALESCE((SELECT d.id FROM department d WHERE d.name = '全科医学科' LIMIT 1), 1),
  COALESCE((SELECT d.name FROM department d WHERE d.name = '全科医学科' LIMIT 1), '全科医学科'),
  'GE HealthCare', 'LOGIQ E10', '影像科超声2室', 'ENABLED', '2025-06-01',
  '演示设备：腹部超声', CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6)
FROM medical_device_category c
WHERE c.category_code = 'IMG'
  AND NOT EXISTS (SELECT 1 FROM medical_device WHERE device_code = 'ULS-003');
