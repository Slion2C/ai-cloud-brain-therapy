import { getAdminInfo } from '@/api/client'

export interface AdminUserInfo {
  permissions?: string[]
  roleCodes?: string[]
  menus?: Array<{ menuCode?: string; path?: string }>
}

export function adminUserInfo(): AdminUserInfo {
  return getAdminInfo() as AdminUserInfo
}

export function hasAdminPermission(permission?: string, write = false): boolean {
  if (!permission) return true
  const info = adminUserInfo()
  const permissions = info.permissions || []
  if (permissions.includes('admin:*') || permissions.includes(permission)) return true
  if (!write && permissions.some(item => item === permission.replace(/:manage$/, ':read'))) return true
  return false
}

// 前缀越具体越靠前，与后端 V44 权限点保持一致
const pathPermissions: Array<[string, string]> = [
  ['/rbac', 'admin:rbac:manage'],
  ['/admin-accounts', 'admin:accounts:manage'],
  ['/system-config', 'admin:system:manage'],
  ['/knowledge-base', 'admin:knowledge:manage'],
  ['/notification-templates', 'admin:notification:manage'],
  ['/notification-audit', 'admin:notification:audit'],
  ['/ai-logs', 'admin:ai:logs'],
  ['/ai/config', 'admin:ai:config'],
  ['/ai', 'admin:ai:view'],
  ['/statistics', 'admin:statistics:read'],
  ['/users', 'admin:users:read'],
  ['/doctors', 'admin:doctors:manage'],
  ['/departments', 'admin:departments:manage'],
  ['/schedules', 'admin:schedules:manage'],
  ['/registrations', 'admin:registrations:manage'],
  ['/pharmacy', 'admin:pharmacy:manage'],
  ['/quality', 'admin:quality:manage'],
  ['/inspection', 'admin:inspection:manage'],
  ['/drugs', 'admin:catalog:manage'],
  ['/exam-items', 'admin:catalog:manage'],
  ['/lab-items', 'admin:catalog:manage'],
  ['/devices', 'admin:devices:manage'],
  ['/device-', 'admin:devices:manage'],
]

export function permissionForPath(path: string): string | undefined {
  if (path === '/') return 'admin:overview:read'
  return pathPermissions.find(([prefix]) => path.startsWith(prefix))?.[1]
}

export function firstAccessiblePath(): string {
  const paths = ['/', '/statistics/visits', '/users', '/devices', '/inspection', '/pharmacy', '/system-config', '/ai-logs']
  return paths.find(path => hasAdminPermission(permissionForPath(path))) || '/forbidden'
}
