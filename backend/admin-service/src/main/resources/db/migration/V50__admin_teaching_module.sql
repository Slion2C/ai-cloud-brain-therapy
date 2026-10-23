-- 管理后台新增「实训教学」域：监督案例、场次邀请码和学生账号，不在管理端出题。
-- 同时新增教学管理员角色，并撤回 V49 把学生账号挂在医生管理权限下的做法。

-- 管理端创建的邀请码记录的是 admin_account id，用 creator_type 区分来源。
ALTER TABLE training_invite ADD COLUMN creator_type VARCHAR(16) NOT NULL DEFAULT 'DOCTOR';

UPDATE rbac_permission
SET api_pattern = 'regex:/api/admin/(users/doctors|doctor-account|doctors)(/.*)?',
    remark = '医生账号和医生资料'
WHERE permission_code = 'admin:doctors:manage';

INSERT INTO rbac_permission (permission_code, permission_name, api_pattern, method, enabled, remark)
VALUES
  ('admin:training:read', '实训教学读取', 'regex:/api/admin/training(/.*)?', 'GET', b'1', '实训总览、案例、场次和学生查询'),
  ('admin:training:manage', '实训教学管理', 'regex:/api/admin/training(/.*)?', '*', b'1', '案例下线、邀请码和学生账号启停')
ON DUPLICATE KEY UPDATE
  permission_name = VALUES(permission_name),
  api_pattern = VALUES(api_pattern),
  method = VALUES(method),
  enabled = VALUES(enabled),
  remark = VALUES(remark);

INSERT INTO rbac_role (role_code, role_name, enabled, remark)
VALUES ('TEACHING_ADMIN', '教学管理员', b'1', '实训教学监督：案例、场次邀请码和学生账号')
ON DUPLICATE KEY UPDATE
  role_name = VALUES(role_name),
  enabled = VALUES(enabled),
  remark = VALUES(remark);

INSERT INTO rbac_menu (parent_id, menu_code, menu_name, path, component, icon, app_code, sort_order, enabled)
VALUES
  (NULL, 'teaching', '教学总览', '/teaching', 'TeachingOverviewView', 'GraduationCap', 'ADMIN', 5, b'1'),
  (NULL, 'teaching-cases', '实训案例', '/teaching/cases', 'TeachingCasesView', 'BookOpen', 'ADMIN', 6, b'1'),
  (NULL, 'teaching-invites', '场次与邀请码', '/teaching/invites', 'TeachingInvitesView', 'Ticket', 'ADMIN', 7, b'1'),
  (NULL, 'teaching-students', '实训学生', '/teaching/students', 'StudentAccountsView', 'Users', 'ADMIN', 8, b'1')
ON DUPLICATE KEY UPDATE
  menu_name = VALUES(menu_name),
  path = VALUES(path),
  component = VALUES(component),
  icon = VALUES(icon),
  sort_order = VALUES(sort_order),
  enabled = VALUES(enabled);

-- 超级管理员拥有全部菜单和权限（包括新增项）。
INSERT IGNORE INTO rbac_role_menu (role_id, menu_id)
SELECT r.id, m.id FROM rbac_role r JOIN rbac_menu m ON m.app_code = 'ADMIN'
WHERE r.role_code = 'SUPER_ADMIN';

INSERT IGNORE INTO rbac_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM rbac_role r JOIN rbac_permission p
WHERE r.role_code = 'SUPER_ADMIN';

INSERT IGNORE INTO rbac_role_menu (role_id, menu_id)
SELECT r.id, m.id FROM rbac_role r JOIN rbac_menu m ON m.app_code = 'ADMIN'
WHERE r.role_code = 'TEACHING_ADMIN'
  AND m.menu_code IN ('home', 'teaching', 'teaching-cases', 'teaching-invites', 'teaching-students');

INSERT IGNORE INTO rbac_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM rbac_role r JOIN rbac_permission p
WHERE r.role_code = 'TEACHING_ADMIN'
  AND p.permission_code IN ('admin:overview:read', 'admin:training:read', 'admin:training:manage');

-- 审计管理员可以只读查看实训情况。
INSERT IGNORE INTO rbac_role_menu (role_id, menu_id)
SELECT r.id, m.id FROM rbac_role r JOIN rbac_menu m ON m.app_code = 'ADMIN'
WHERE r.role_code = 'AUDIT_ADMIN'
  AND m.menu_code IN ('teaching', 'teaching-cases', 'teaching-invites', 'teaching-students');

INSERT IGNORE INTO rbac_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM rbac_role r JOIN rbac_permission p
WHERE r.role_code = 'AUDIT_ADMIN'
  AND p.permission_code = 'admin:training:read';
