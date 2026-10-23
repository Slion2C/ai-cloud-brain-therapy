UPDATE rbac_permission SET api_pattern = 'regex:/api/admin/(users/admins|admin-accounts)(/.*)?'
WHERE permission_code = 'admin:accounts:manage';
INSERT IGNORE INTO rbac_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM rbac_role r JOIN rbac_permission p
WHERE r.role_code = 'SYSTEM_ADMIN' AND p.permission_code = 'admin:accounts:manage';
INSERT IGNORE INTO rbac_role_menu (role_id, menu_id)
SELECT r.id, m.id FROM rbac_role r JOIN rbac_menu m
WHERE r.role_code = 'SYSTEM_ADMIN' AND m.app_code = 'ADMIN' AND m.menu_code = 'admin-accounts';
