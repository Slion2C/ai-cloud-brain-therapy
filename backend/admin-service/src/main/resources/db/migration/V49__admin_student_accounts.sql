-- 管理端「实训学生」页复用医生管理权限：学生账号也在 doctor_account 表，启用/禁用走 doctor-account/status。
UPDATE rbac_permission
SET api_pattern = 'regex:/api/admin/(users/doctors|users/students|doctor-account|doctors)(/.*)?',
    remark = '医生账号、实训学生账号和医生资料'
WHERE permission_code = 'admin:doctors:manage';
