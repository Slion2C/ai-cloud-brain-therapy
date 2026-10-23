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
  ['/teaching', 'admin:training:read'],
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
  // 教学管理员也有首页权限，但没有运营统计时直接进教学总览更有用
  if (hasAdminPermission('admin:training:read') && !hasAdminPermission('admin:statistics:read')) return '/teaching'
  const paths = ['/', '/teaching', '/statistics/visits', '/users', '/devices', '/inspection', '/pharmacy', '/system-config', '/ai-logs']
  return paths.find(path => hasAdminPermission(permissionForPath(path))) || '/forbidden'
}

/**
 * Resolve a login redirect only when it is an internal admin route that the
 * current account can actually open. Query-string redirects are user input,
 * so external URLs, protocol-relative URLs and unknown routes are rejected.
 */
export function resolveAdminRedirect(value: unknown): string {
  if (typeof value !== 'string' || !value.startsWith('/') || value.startsWith('//')) {
    return firstAccessiblePath()
  }

  let target: URL
  try {
    target = new URL(value, 'http://admin.local')
  } catch {
    return firstAccessiblePath()
  }

  if (target.origin !== 'http://admin.local') return firstAccessiblePath()

  const path = target.pathname
  const permission = permissionForPath(path)
  // Unknown routes and auth/error pages must not be used as post-login targets.
  if (path === '/login' || path === '/forbidden' || !permission || !hasAdminPermission(permission)) {
    return firstAccessiblePath()
  }

  return `${path}${target.search}${target.hash}`
}
