-- 管理员角色隔离：角色、菜单和 API 权限的正式种子数据。
-- 内置组合规则使用显式 regex: 前缀，旧路径继续使用 Ant 匹配。

UPDATE rbac_role
SET role_code = 'SUPER_ADMIN',
    role_name = '超级管理员',
    remark = '拥有系统全部管理权限'
WHERE role_code = 'ADMIN';

INSERT INTO rbac_role (role_code, role_name, enabled, remark)
VALUES
  ('SUPER_ADMIN', '超级管理员', b'1', '拥有系统全部管理权限'),
  ('SYSTEM_ADMIN', '系统管理员', b'1', '系统配置、组织和基础账号管理'),
  ('OPS_ADMIN', '运营管理员', b'1', '业务运营、统计和 AI 运营'),
  ('AUDIT_ADMIN', '审计管理员', b'1', '审计、日志和统计只读'),
  ('DEVICE_ADMIN', '设备管理员', b'1', '设备和检查检验工作区')
ON DUPLICATE KEY UPDATE
  role_name = VALUES(role_name),
  enabled = VALUES(enabled),
  remark = VALUES(remark);

UPDATE admin_account
SET role_id = 'SUPER_ADMIN',
    role_name = '超级管理员'
WHERE username = 'admin';

INSERT INTO rbac_menu (parent_id, menu_code, menu_name, path, component, icon, app_code, sort_order, enabled)
VALUES
  (NULL, 'home', '运营总览', '/', 'HomeView', 'Home', 'ADMIN', 1, b'1'),
  (NULL, 'ai', 'AI 管理中心', '/ai', 'ManagementAiCenterView', 'Sparkles', 'ADMIN', 2, b'1'),
  (NULL, 'statistics', '统计报表', '/statistics/visits', 'OperationsAnalyticsView', 'ChartBar', 'ADMIN', 3, b'1'),
  (NULL, 'users', '患者管理', '/users', 'UserManagementView', 'Users', 'ADMIN', 10, b'1'),
  (NULL, 'doctors', '医生管理', '/doctors', 'DoctorManagementView', 'Stethoscope', 'ADMIN', 11, b'1'),
  (NULL, 'departments', '科室管理', '/departments', 'DepartmentManagementView', 'Building', 'ADMIN', 12, b'1'),
  (NULL, 'admin-accounts', '管理员账号', '/admin-accounts', 'AdminAccountsView', 'UserCog', 'ADMIN', 13, b'1'),
  (NULL, 'schedules', '排班管理', '/schedules', 'ScheduleManagementView', 'Calendar', 'ADMIN', 20, b'1'),
  (NULL, 'registrations', '挂号与候诊', '/registrations', 'RegistrationManagementView', 'ListChecks', 'ADMIN', 21, b'1'),
  (NULL, 'pharmacy', '药房工作区', '/pharmacy', 'PharmacyManagementView', 'Pill', 'ADMIN', 22, b'1'),
  (NULL, 'quality', '门诊质控', '/quality', 'OutpatientQualityView', 'ClipboardCheck', 'ADMIN', 23, b'1'),
  (NULL, 'exam-items', '检查项目', '/exam-items', 'ExamItemsView', 'ScanLine', 'ADMIN', 24, b'1'),
  (NULL, 'lab-items', '检验项目', '/lab-items', 'LabItemsView', 'TestTube', 'ADMIN', 25, b'1'),
  (NULL, 'drugs', '药品管理', '/drugs', 'DrugManagementView', 'Pill', 'ADMIN', 26, b'1'),
  (NULL, 'devices', '设备总览', '/devices', 'DevicesView', 'Monitor', 'ADMIN', 30, b'1'),
  (NULL, 'device-categories', '设备分类', '/device-categories', 'DeviceCategoriesView', 'List', 'ADMIN', 31, b'1'),
  (NULL, 'device-maintenance', '维保记录', '/device-maintenance', 'DeviceMaintenanceView', 'Wrench', 'ADMIN', 32, b'1'),
  (NULL, 'device-usage', '使用记录', '/device-usage', 'DeviceUsageView', 'Activity', 'ADMIN', 33, b'1'),
  (NULL, 'inspection', '检查检验工作区', '/inspection', 'InspectionManagementView', 'ClipboardList', 'ADMIN', 34, b'1'),
  (NULL, 'knowledge', '知识库', '/knowledge-base', 'KnowledgeBaseView', 'BookOpen', 'ADMIN', 40, b'1'),
  (NULL, 'notification-templates', '通知模板', '/notification-templates', 'NotificationTemplatesView', 'Bell', 'ADMIN', 41, b'1'),
  (NULL, 'notification-audit', '通知审计', '/notification-audit', 'NotificationAuditView', 'FileSearch', 'ADMIN', 42, b'1'),
  (NULL, 'ai-logs', 'AI 调用日志', '/ai-logs', 'AiLogsView', 'ScrollText', 'ADMIN', 43, b'1'),
  (NULL, 'system-config', '系统配置', '/system-config', 'SystemConfigView', 'Settings', 'ADMIN', 44, b'1'),
  (NULL, 'rbac', '权限管理', '/rbac/roles', 'RbacRolesView', 'ShieldCheck', 'ADMIN', 45, b'1')
ON DUPLICATE KEY UPDATE
  menu_name = VALUES(menu_name),
  path = VALUES(path),
  component = VALUES(component),
  icon = VALUES(icon),
  sort_order = VALUES(sort_order),
  enabled = VALUES(enabled);

INSERT INTO rbac_permission (permission_code, permission_name, api_pattern, method, enabled, remark)
VALUES
  ('admin:overview:read', '运营总览读取', 'regex:/api/admin/(statistics|analytics)(/.*)?', 'GET', b'1', '运营总览和聚合统计'),
  ('admin:users:read', '患者数据读取', 'regex:/api/admin/(users/patients|patients|prescriptions)(/.*)?', 'GET', b'1', '患者和处方明细查询'),
  ('admin:users:write', '患者数据维护', 'regex:/api/admin/(patient|patients)(/.*)?', '*', b'1', '患者保存、状态和编辑'),
  ('admin:doctors:manage', '医生管理', 'regex:/api/admin/(users/doctors|doctor-account|doctors)(/.*)?', '*', b'1', '医生账号和医生资料'),
  ('admin:departments:manage', '科室管理', 'regex:/api/admin/(departments|department)(/.*)?', '*', b'1', '科室维护'),
  ('admin:schedules:manage', '排班管理', 'regex:/api/admin/(schedules|schedule)(/.*)?', '*', b'1', '排班维护和生成'),
  ('admin:registrations:manage', '挂号队列管理', 'regex:/api/admin/registrations(/.*)?', '*', b'1', '挂号、叫号和候诊队列'),
  ('admin:quality:manage', '门诊质控管理', 'regex:/api/admin/quality(/.*)?', '*', b'1', '门诊质控处理'),
  ('admin:catalog:manage', '诊疗目录管理', 'regex:/api/admin/(exam-items|lab-items|drugs|drug)(/.*)?', '*', b'1', '检查、检验和药品目录'),
  ('admin:pharmacy:manage', '药房管理', 'regex:/api/admin/pharmacy(/.*)?', '*', b'1', '库存、发药和退药'),
  ('admin:devices:manage', '设备管理', 'regex:/api/admin/devices(/.*)?', '*', b'1', '设备、分类、维保和使用记录'),
  ('admin:inspection:manage', '检查检验工作区', 'regex:/api/admin/inspection(/.*)?', '*', b'1', '检查检验工作区'),
  ('admin:statistics:read', '统计报表读取', 'regex:/api/admin/statistics(/.*)?', 'GET', b'1', '统计报表和图表'),
  ('admin:ai:view', 'AI 管理读取', 'regex:/api/admin/intelligence(/(?!knowledge-updates).*|$)', 'GET', b'1', 'AI 任务、场景和监控查询'),
  ('admin:ai:operate', 'AI 运营操作', 'regex:/api/admin/intelligence(/(?!knowledge-updates).*|$)', 'POST', b'1', 'AI 分析、任务和场景操作'),
  ('admin:ai:logs', 'AI 日志读取', 'regex:/api/admin/ai-logs(/.*)?', 'GET', b'1', 'AI 调用日志'),
  ('admin:ai:config', 'AI 配置管理', 'regex:/api/admin/(ai-config|asr-config)(/.*)?', '*', b'1', '模型和应用配置'),
  ('admin:knowledge:manage', '知识库管理', 'regex:/api/admin/(rag-documents|intelligence/knowledge-updates)(/.*)?', '*', b'1', '知识文档和知识更新'),
  ('admin:notification:manage', '通知模板管理', 'regex:/api/admin/notification-templates(/.*)?', '*', b'1', '通知模板'),
  ('admin:notification:audit', '通知审计读取', 'regex:/api/admin/notification-audit(/.*)?', 'GET', b'1', '通知审计记录'),
  ('admin:system:manage', '系统配置管理', 'regex:/api/admin/(system-config|ai-config|asr-config|ai-prompts|disease-rules|disease-rule|indicator-rules|indicator-rule)(/.*)?', '*', b'1', '系统配置'),
  ('admin:rbac:manage', '权限管理', 'regex:/api/admin/rbac(/.*)?', '*', b'1', '角色、菜单和权限配置'),
  ('admin:accounts:manage', '管理员账号管理', 'regex:/api/admin/admin-accounts(/.*)?', '*', b'1', '管理员账号维护')
ON DUPLICATE KEY UPDATE
  permission_name = VALUES(permission_name),
  api_pattern = VALUES(api_pattern),
  method = VALUES(method),
  enabled = VALUES(enabled),
  remark = VALUES(remark);

-- 清理旧的 ADMIN 角色关联，随后按五类角色重新生成菜单和权限。
DELETE rm FROM rbac_role_menu rm
JOIN rbac_role r ON r.id = rm.role_id
WHERE r.role_code IN ('SUPER_ADMIN', 'SYSTEM_ADMIN', 'OPS_ADMIN', 'AUDIT_ADMIN', 'DEVICE_ADMIN');

DELETE rp FROM rbac_role_permission rp
JOIN rbac_role r ON r.id = rp.role_id
WHERE r.role_code IN ('SUPER_ADMIN', 'SYSTEM_ADMIN', 'OPS_ADMIN', 'AUDIT_ADMIN', 'DEVICE_ADMIN');

INSERT IGNORE INTO rbac_role_menu (role_id, menu_id)
SELECT r.id, m.id
FROM rbac_role r
JOIN rbac_menu m ON m.app_code = 'ADMIN'
WHERE r.role_code = 'SUPER_ADMIN';

INSERT IGNORE INTO rbac_role_menu (role_id, menu_id)
SELECT r.id, m.id
FROM rbac_role r
JOIN rbac_menu m ON m.app_code = 'ADMIN'
WHERE r.role_code = 'SYSTEM_ADMIN'
  AND m.menu_code IN ('users', 'doctors', 'departments', 'system-config');

INSERT IGNORE INTO rbac_role_menu (role_id, menu_id)
SELECT r.id, m.id
FROM rbac_role r
JOIN rbac_menu m ON m.app_code = 'ADMIN'
WHERE r.role_code = 'OPS_ADMIN'
  AND m.menu_code IN ('home', 'ai', 'statistics', 'users', 'doctors', 'departments', 'schedules',
                      'registrations', 'pharmacy', 'quality', 'exam-items', 'lab-items', 'drugs');

INSERT IGNORE INTO rbac_role_menu (role_id, menu_id)
SELECT r.id, m.id
FROM rbac_role r
JOIN rbac_menu m ON m.app_code = 'ADMIN'
WHERE r.role_code = 'AUDIT_ADMIN'
  AND m.menu_code IN ('home', 'statistics', 'ai', 'notification-audit', 'ai-logs');

INSERT IGNORE INTO rbac_role_menu (role_id, menu_id)
SELECT r.id, m.id
FROM rbac_role r
JOIN rbac_menu m ON m.app_code = 'ADMIN'
WHERE r.role_code = 'DEVICE_ADMIN'
  AND m.menu_code IN ('devices', 'device-categories', 'device-maintenance', 'device-usage', 'inspection');

INSERT IGNORE INTO rbac_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM rbac_role r
JOIN rbac_permission p
WHERE r.role_code = 'SUPER_ADMIN';

INSERT IGNORE INTO rbac_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM rbac_role r
JOIN rbac_permission p
WHERE r.role_code = 'SYSTEM_ADMIN'
  AND p.permission_code IN ('admin:users:read', 'admin:users:write', 'admin:doctors:manage',
                            'admin:departments:manage', 'admin:system:manage');

INSERT IGNORE INTO rbac_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM rbac_role r
JOIN rbac_permission p
WHERE r.role_code = 'OPS_ADMIN'
  AND p.permission_code IN ('admin:overview:read', 'admin:users:read', 'admin:users:write',
                            'admin:doctors:manage', 'admin:departments:manage', 'admin:schedules:manage',
                            'admin:registrations:manage', 'admin:quality:manage', 'admin:catalog:manage',
                            'admin:pharmacy:manage', 'admin:statistics:read', 'admin:ai:view',
                            'admin:ai:operate');

INSERT IGNORE INTO rbac_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM rbac_role r
JOIN rbac_permission p
WHERE r.role_code = 'AUDIT_ADMIN'
  AND p.permission_code IN ('admin:overview:read', 'admin:statistics:read', 'admin:ai:view',
                            'admin:ai:logs', 'admin:notification:audit');

INSERT IGNORE INTO rbac_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM rbac_role r
JOIN rbac_permission p
WHERE r.role_code = 'DEVICE_ADMIN'
  AND p.permission_code IN ('admin:devices:manage', 'admin:inspection:manage');

-- 旧 ADMIN 角色可能曾分配给其他管理员，仅默认 admin 账号保留超级管理员绑定。
DELETE ar FROM rbac_account_role ar
JOIN rbac_role r ON r.id = ar.role_id
JOIN admin_account a ON a.id = ar.account_id
WHERE ar.account_type = 'ADMIN'
  AND r.role_code = 'SUPER_ADMIN'
  AND a.username <> 'admin';

DELETE ar FROM rbac_account_role ar
JOIN rbac_role r ON r.id = ar.role_id
JOIN admin_account a ON a.id = ar.account_id
WHERE ar.account_type = 'ADMIN'
  AND a.username = 'admin'
  AND r.role_code <> 'SUPER_ADMIN';

INSERT IGNORE INTO rbac_account_role (account_type, account_id, role_id)
SELECT 'ADMIN', a.id, r.id
FROM admin_account a
JOIN rbac_role r ON r.role_code = 'SUPER_ADMIN'
WHERE a.username = 'admin';
