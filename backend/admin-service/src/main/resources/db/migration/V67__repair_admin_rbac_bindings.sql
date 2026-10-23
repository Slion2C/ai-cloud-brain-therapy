-- Repair administrator RBAC bindings for installations where the account was
-- seeded after V44/V50 ran.  Those migrations created the roles and their
-- permissions, but their one-time INSERT ... SELECT could not see a later
-- admin_account row, leaving loginUserInfo with empty permissions and menus.

-- The built-in demo account is the full administrator account.  Keep the
-- legacy role value compatible with the formal RBAC role code.
UPDATE admin_account
SET role_id = 'SUPER_ADMIN',
    role_name = '超级管理员'
WHERE username = 'admin'
  AND (role_id IS NULL OR LOWER(role_id) IN ('admin', 'super_admin'));

-- Reconcile every administrator whose primary role already names a formal
-- RBAC role.  INSERT IGNORE keeps this safe to run on already-correct data.
INSERT IGNORE INTO rbac_account_role (account_type, account_id, role_id)
SELECT 'ADMIN', a.id, r.id
FROM admin_account a
JOIN rbac_role r ON UPPER(a.role_id) = r.role_code
WHERE a.enabled = b'1';

-- Explicitly guarantee the built-in account remains a SUPER_ADMIN even when
-- its legacy role value was blank or inconsistent before this migration.
INSERT IGNORE INTO rbac_account_role (account_type, account_id, role_id)
SELECT 'ADMIN', a.id, r.id
FROM admin_account a
JOIN rbac_role r ON r.role_code = 'SUPER_ADMIN'
WHERE a.username = 'admin';
