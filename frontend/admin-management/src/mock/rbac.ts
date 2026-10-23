// ─── RBAC 角色数据 ───
export const mockRbacRoles = [
  { roleId: 1, roleName: '超级管理员', roleCode: 'super_admin', description: '拥有系统全部权限', enabled: true, userCount: 1, createdAt: '2026-01-01' },
  { roleId: 2, roleName: '系统管理员', roleCode: 'sys_admin', description: '系统配置与用户管理权限', enabled: true, userCount: 2, createdAt: '2026-01-01' },
  { roleId: 3, roleName: '运营管理员', roleCode: 'ops_admin', description: '业务数据管理与统计查看权限', enabled: true, userCount: 3, createdAt: '2026-01-15' },
  { roleId: 4, roleName: '审计管理员', roleCode: 'audit_admin', description: '审计日志与监控查看权限', enabled: true, userCount: 1, createdAt: '2026-02-01' },
  { roleId: 5, roleName: '设备管理员', roleCode: 'device_admin', description: '设备管理相关权限', enabled: false, userCount: 0, createdAt: '2026-06-01' },
]

// ─── RBAC 菜单数据（树形）───
export const mockRbacMenus = [
  { menuId: 1, parentId: null, menuName: '首页概览', path: '/', icon: 'home', sortOrder: 1, enabled: true },
  { menuId: 2, parentId: null, menuName: '用户管理', path: '/users', icon: 'users', sortOrder: 2, enabled: true },
  { menuId: 3, parentId: null, menuName: '医生管理', path: '/doctors', icon: 'doctor', sortOrder: 3, enabled: true },
  { menuId: 4, parentId: null, menuName: '排班管理', path: '/schedules', icon: 'calendar', sortOrder: 4, enabled: true },
  { menuId: 5, parentId: null, menuName: '设备管理', path: '/devices', icon: 'device', sortOrder: 5, enabled: true,
    children: [
      { menuId: 51, parentId: 5, menuName: '设备分类', path: '/device-categories', icon: 'list', sortOrder: 1, enabled: true },
      { menuId: 52, parentId: 5, menuName: '设备列表', path: '/devices', icon: 'table', sortOrder: 2, enabled: true },
    ]
  },
  { menuId: 6, parentId: null, menuName: '系统配置', path: '/system-config', icon: 'settings', sortOrder: 99, enabled: true },
  { menuId: 7, parentId: null, menuName: '权限管理', path: '/rbac/roles', icon: 'shield', sortOrder: 98, enabled: true,
    children: [
      { menuId: 71, parentId: 7, menuName: '角色管理', path: '/rbac/roles', icon: 'role', sortOrder: 1, enabled: true },
      { menuId: 72, parentId: 7, menuName: '菜单管理', path: '/rbac/menus', icon: 'menu', sortOrder: 2, enabled: true },
      { menuId: 73, parentId: 7, menuName: '权限点管理', path: '/rbac/permissions', icon: 'key', sortOrder: 3, enabled: true },
    ]
  },
]

// ─── RBAC 权限点数据 ───
export const mockRbacPermissions = [
  { permissionId: 1, permissionName: '查看首页', permissionCode: 'home:view', module: 'dashboard', method: 'GET', path: '/api/admin/**', enabled: true },
  { permissionId: 2, permissionName: '用户列表', permissionCode: 'users:list', module: 'users', method: 'GET', path: '/api/admin/users/**', enabled: true },
  { permissionId: 3, permissionName: '新增用户', permissionCode: 'users:create', module: 'users', method: 'POST', path: '/api/admin/patient/save', enabled: true },
  { permissionId: 4, permissionName: '用户状态', permissionCode: 'users:status', module: 'users', method: 'POST', path: '/api/admin/patient/status', enabled: true },
  { permissionId: 5, permissionName: '设备列表', permissionCode: 'devices:list', module: 'devices', method: 'GET', path: '/api/admin/devices', enabled: true },
  { permissionId: 6, permissionName: '新增设备', permissionCode: 'devices:create', module: 'devices', method: 'POST', path: '/api/admin/devices/save', enabled: true },
  { permissionId: 7, permissionName: '查看统计', permissionCode: 'statistics:view', module: 'statistics', method: 'GET', path: '/api/admin/statistics/**', enabled: true },
  { permissionId: 8, permissionName: '系统配置', permissionCode: 'config:manage', module: 'config', method: '*', path: '/api/admin/ai-config/**', enabled: true },
]

