CREATE TABLE IF NOT EXISTS rbac_role (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  role_code VARCHAR(64) NOT NULL,
  role_name VARCHAR(100) NOT NULL,
  enabled BIT(1) NOT NULL DEFAULT b'1',
  remark VARCHAR(500),
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_rbac_role_code (role_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS rbac_menu (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  parent_id BIGINT NULL,
  menu_code VARCHAR(100) NOT NULL,
  menu_name VARCHAR(100) NOT NULL,
  path VARCHAR(255),
  component VARCHAR(255),
  icon VARCHAR(100),
  app_code VARCHAR(32) NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  enabled BIT(1) NOT NULL DEFAULT b'1',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_rbac_menu_code_app (menu_code, app_code),
  KEY idx_rbac_menu_parent (parent_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS rbac_permission (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  permission_code VARCHAR(120) NOT NULL,
  permission_name VARCHAR(120) NOT NULL,
  api_pattern VARCHAR(255) NOT NULL,
  method VARCHAR(16) NOT NULL,
  enabled BIT(1) NOT NULL DEFAULT b'1',
  remark VARCHAR(500),
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_rbac_permission_code (permission_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS rbac_role_menu (
  role_id BIGINT NOT NULL,
  menu_id BIGINT NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (role_id, menu_id),
  CONSTRAINT fk_rbac_role_menu_role FOREIGN KEY (role_id) REFERENCES rbac_role (id),
  CONSTRAINT fk_rbac_role_menu_menu FOREIGN KEY (menu_id) REFERENCES rbac_menu (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS rbac_role_permission (
  role_id BIGINT NOT NULL,
  permission_id BIGINT NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (role_id, permission_id),
  CONSTRAINT fk_rbac_role_permission_role FOREIGN KEY (role_id) REFERENCES rbac_role (id),
  CONSTRAINT fk_rbac_role_permission_permission FOREIGN KEY (permission_id) REFERENCES rbac_permission (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS rbac_account_role (
  account_type VARCHAR(32) NOT NULL,
  account_id BIGINT NOT NULL,
  role_id BIGINT NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (account_type, account_id, role_id),
  KEY idx_rbac_account_role_account (account_type, account_id),
  CONSTRAINT fk_rbac_account_role_role FOREIGN KEY (role_id) REFERENCES rbac_role (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO rbac_role (role_code, role_name, enabled, remark)
VALUES
  ('ADMIN', '系统管理员', b'1', '管理全部后台功能'),
  ('PATIENT', '患者', b'1', '患者端基础角色'),
  ('DOCTOR_OUTPATIENT', '门诊医生', b'1', '门诊医生工作站角色'),
  ('DOCTOR_EXAM', '检查医生', b'1', '检查医生角色'),
  ('DOCTOR_LAB', '检验医生', b'1', '检验医生角色'),
  ('DOCTOR_PHARMACY', '药房管理员', b'1', '药房角色')
ON DUPLICATE KEY UPDATE
  role_name = VALUES(role_name),
  enabled = VALUES(enabled),
  remark = VALUES(remark);

INSERT INTO rbac_menu (parent_id, menu_code, menu_name, path, component, icon, app_code, sort_order, enabled)
VALUES
  (NULL, 'dashboard', '工作台', '/', 'HomeView', 'Home', 'ADMIN', 1, b'1'),
  (NULL, 'users', '用户管理', '/users', 'UserManagementView', 'Users', 'ADMIN', 10, b'1'),
  (NULL, 'doctors', '医生管理', '/doctors', 'DoctorManagementView', 'Stethoscope', 'ADMIN', 20, b'1'),
  (NULL, 'departments', '科室管理', '/departments', 'DepartmentManagementView', 'Building', 'ADMIN', 30, b'1'),
  (NULL, 'schedules', '排班管理', '/schedules', 'ScheduleManagementView', 'Calendar', 'ADMIN', 40, b'1'),
  (NULL, 'drugs', '药品管理', '/drugs', 'DrugManagementView', 'Pill', 'ADMIN', 50, b'1'),
  (NULL, 'devices', '医疗设备管理', '/devices', 'DeviceManagementView', 'Monitor', 'ADMIN', 60, b'1'),
  (NULL, 'statistics', '诊疗数据统计', '/statistics', 'StatisticsView', 'ChartBar', 'ADMIN', 70, b'1'),
  (NULL, 'knowledge-base', '知识库管理', '/knowledge-base', 'KnowledgeBaseView', 'BookOpen', 'ADMIN', 80, b'1'),
  (NULL, 'system-config', '系统配置', '/system-config', 'SystemConfigView', 'Settings', 'ADMIN', 90, b'1'),
  (NULL, 'rbac', '权限管理', '/rbac', 'RbacManagementView', 'ShieldCheck', 'ADMIN', 100, b'1')
ON DUPLICATE KEY UPDATE
  menu_name = VALUES(menu_name),
  path = VALUES(path),
  component = VALUES(component),
  icon = VALUES(icon),
  sort_order = VALUES(sort_order),
  enabled = VALUES(enabled);

INSERT INTO rbac_permission (permission_code, permission_name, api_pattern, method, enabled, remark)
VALUES
  ('admin:user:list', '用户列表查询', '/api/admin/users/**', 'GET', b'1', '管理端用户查询'),
  ('admin:user:write', '用户保存启停', '/api/admin/*/save', 'POST', b'1', '管理端用户保存'),
  ('admin:doctor:list', '医生列表查询', '/api/admin/users/doctors', 'GET', b'1', '医生账号查询'),
  ('admin:department:manage', '科室管理', '/api/admin/departments/**', '*', b'1', '科室管理'),
  ('admin:schedule:manage', '排班管理', '/api/admin/schedules/**', '*', b'1', '排班管理'),
  ('admin:drug:manage', '药品管理', '/api/admin/drugs/**', '*', b'1', '药品管理'),
  ('admin:device:manage', '医疗设备管理', '/api/admin/devices/**', '*', b'1', '医疗设备管理'),
  ('admin:statistics:view', '诊疗数据统计', '/api/admin/statistics/**', 'GET', b'1', '统计和图表查询'),
  ('admin:knowledge:manage', '知识库管理', '/api/admin/rag-documents/**', '*', b'1', 'RAG 文档管理'),
  ('admin:ai:manage', 'AI 配置管理', '/api/admin/ai-**', '*', b'1', 'AI 管理'),
  ('admin:notification:manage', '通知模板管理', '/api/admin/notification-**', '*', b'1', '通知模板和审计'),
  ('admin:rbac:manage', '权限管理', '/api/admin/rbac/**', '*', b'1', 'RBAC 管理')
ON DUPLICATE KEY UPDATE
  permission_name = VALUES(permission_name),
  api_pattern = VALUES(api_pattern),
  method = VALUES(method),
  enabled = VALUES(enabled),
  remark = VALUES(remark);

INSERT IGNORE INTO rbac_role_menu (role_id, menu_id)
SELECT r.id, m.id
FROM rbac_role r
JOIN rbac_menu m ON m.app_code = 'ADMIN'
WHERE r.role_code = 'ADMIN';

INSERT IGNORE INTO rbac_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM rbac_role r
JOIN rbac_permission p
WHERE r.role_code = 'ADMIN';

INSERT IGNORE INTO rbac_account_role (account_type, account_id, role_id)
SELECT 'ADMIN', a.id, r.id
FROM admin_account a
JOIN rbac_role r ON r.role_code = 'ADMIN'
WHERE a.username = 'admin';

INSERT IGNORE INTO rbac_account_role (account_type, account_id, role_id)
SELECT 'PATIENT', p.id, r.id
FROM patient p
JOIN rbac_role r ON r.role_code = 'PATIENT';

INSERT IGNORE INTO rbac_account_role (account_type, account_id, role_id)
SELECT 'DOCTOR', d.id,
       CASE d.role_id
         WHEN 'exam' THEN exam_role.id
         WHEN 'lab' THEN lab_role.id
         WHEN 'pharmacy' THEN pharmacy_role.id
         ELSE outpatient_role.id
       END
FROM doctor_account d
JOIN rbac_role outpatient_role ON outpatient_role.role_code = 'DOCTOR_OUTPATIENT'
JOIN rbac_role exam_role ON exam_role.role_code = 'DOCTOR_EXAM'
JOIN rbac_role lab_role ON lab_role.role_code = 'DOCTOR_LAB'
JOIN rbac_role pharmacy_role ON pharmacy_role.role_code = 'DOCTOR_PHARMACY';
