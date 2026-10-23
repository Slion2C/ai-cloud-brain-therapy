CREATE TABLE IF NOT EXISTS medical_device_category (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  category_code VARCHAR(64) NOT NULL,
  category_name VARCHAR(100) NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  remark VARCHAR(500),
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT uk_medical_device_category_code UNIQUE (category_code),
  CONSTRAINT uk_medical_device_category_name UNIQUE (category_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS medical_device (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  device_code VARCHAR(64) NOT NULL,
  device_name VARCHAR(120) NOT NULL,
  category_id BIGINT NOT NULL,
  department_id BIGINT NOT NULL,
  department_name VARCHAR(100),
  manufacturer VARCHAR(128),
  model VARCHAR(128),
  location VARCHAR(200),
  status VARCHAR(32) NOT NULL DEFAULT 'ENABLED',
  purchase_date DATE,
  remark VARCHAR(1000),
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT uk_medical_device_code UNIQUE (device_code),
  CONSTRAINT fk_medical_device_category FOREIGN KEY (category_id) REFERENCES medical_device_category(id),
  INDEX idx_medical_device_category (category_id),
  INDEX idx_medical_device_department (department_id),
  INDEX idx_medical_device_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS medical_device_maintenance (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  device_id BIGINT NOT NULL,
  maintenance_type VARCHAR(64) NOT NULL,
  description VARCHAR(1000),
  result VARCHAR(1000),
  operator_name VARCHAR(100),
  maintenance_time DATETIME(6) NOT NULL,
  next_maintenance_date DATE,
  remark VARCHAR(1000),
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_medical_device_maintenance_device FOREIGN KEY (device_id) REFERENCES medical_device(id),
  INDEX idx_medical_device_maintenance_device (device_id),
  INDEX idx_medical_device_maintenance_time (maintenance_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS medical_device_usage_record (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  device_id BIGINT NOT NULL,
  exam_order_id BIGINT,
  exam_order_no VARCHAR(64),
  patient_name VARCHAR(100),
  doctor_name VARCHAR(100),
  used_at DATETIME(6) NOT NULL,
  result_status VARCHAR(32),
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_medical_device_usage_device FOREIGN KEY (device_id) REFERENCES medical_device(id),
  INDEX idx_medical_device_usage_device (device_id),
  INDEX idx_medical_device_usage_used_at (used_at),
  INDEX idx_medical_device_usage_patient_name (patient_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO medical_device_category (category_code, category_name, enabled, remark, created_at, updated_at)
SELECT 'IMG', 'Imaging Equipment', TRUE, 'CT and ultrasound devices', CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6)
WHERE NOT EXISTS (SELECT 1 FROM medical_device_category WHERE category_code = 'IMG');

INSERT INTO medical_device_category (category_code, category_name, enabled, remark, created_at, updated_at)
SELECT 'FUNCTION', 'Function Exam Equipment', TRUE, 'ECG and pulmonary function devices', CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6)
WHERE NOT EXISTS (SELECT 1 FROM medical_device_category WHERE category_code = 'FUNCTION');

INSERT INTO medical_device (
  device_code, device_name, category_id, department_id, department_name,
  manufacturer, model, location, status, purchase_date, remark, created_at, updated_at
)
SELECT
  'CT-001', 'Chest CT', c.id, COALESCE((SELECT d.id FROM department d WHERE d.name = 'Imaging' LIMIT 1), 1),
  'Imaging', 'Demo Manufacturer', 'CT-X100', 'Outpatient Building 3F CT Room', 'ENABLED', '2025-01-01',
  'Demo imaging device', CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6)
FROM medical_device_category c
WHERE c.category_code = 'IMG'
  AND NOT EXISTS (SELECT 1 FROM medical_device WHERE device_code = 'CT-001');

INSERT INTO medical_device (
  device_code, device_name, category_id, department_id, department_name,
  manufacturer, model, location, status, purchase_date, remark, created_at, updated_at
)
SELECT
  'ECG-001', '12-lead ECG Machine', c.id, COALESCE((SELECT d.id FROM department d WHERE d.name = 'Cardiology' LIMIT 1), 1),
  'Cardiology', 'Demo Manufacturer', 'ECG-12', 'Outpatient Building 2F ECG Room', 'ENABLED', '2025-03-01',
  'Demo function exam device', CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6)
FROM medical_device_category c
WHERE c.category_code = 'FUNCTION'
  AND NOT EXISTS (SELECT 1 FROM medical_device WHERE device_code = 'ECG-001');

INSERT INTO medical_device_maintenance (
  device_id, maintenance_type, description, result, operator_name, maintenance_time,
  next_maintenance_date, remark, created_at
)
SELECT d.id, 'MAINTENANCE', 'Routine maintenance', 'Normal', 'Device Admin',
       '2026-06-20 10:00:00', '2026-09-20', 'Initial demo maintenance record', CURRENT_TIMESTAMP(6)
FROM medical_device d
WHERE d.device_code = 'CT-001'
  AND NOT EXISTS (SELECT 1 FROM medical_device_maintenance m WHERE m.device_id = d.id);

INSERT INTO medical_device_usage_record (
  device_id, exam_order_id, exam_order_no, patient_name, doctor_name, used_at, result_status, created_at
)
SELECT d.id, 88, 'EXO202606240001', 'Demo Patient', 'Demo Doctor',
       '2026-06-24 12:00:00', 'COMPLETED', CURRENT_TIMESTAMP(6)
FROM medical_device d
WHERE d.device_code = 'CT-001'
  AND NOT EXISTS (SELECT 1 FROM medical_device_usage_record u WHERE u.device_id = d.id AND u.exam_order_no = 'EXO202606240001');
