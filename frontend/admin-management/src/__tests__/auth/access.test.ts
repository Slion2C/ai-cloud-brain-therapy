import { beforeEach, describe, expect, it } from 'vitest'
import { firstAccessiblePath, hasAdminPermission, permissionForPath } from '@/auth/access'

describe('admin access mapping', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  it('maps every device sub-route to device permission', () => {
    for (const path of ['/devices', '/device-categories', '/device-maintenance', '/device-usage']) {
      expect(permissionForPath(path)).toBe('admin:devices:manage')
    }
  })

  it('maps operational and audit routes to their backend permissions', () => {
    expect(permissionForPath('/registrations')).toBe('admin:registrations:manage')
    expect(permissionForPath('/quality')).toBe('admin:quality:manage')
    expect(permissionForPath('/inspection')).toBe('admin:inspection:manage')
    expect(permissionForPath('/ai')).toBe('admin:ai:view')
  })

  it('keeps an audit user out of device routes and selects an accessible home', () => {
    localStorage.setItem('adminInfo', JSON.stringify({
      roleCodes: ['AUDIT_ADMIN'],
      permissions: ['admin:statistics:read', 'admin:ai:view', 'admin:ai:logs', 'admin:notification:audit'],
    }))
    expect(hasAdminPermission(permissionForPath('/device-maintenance'))).toBe(false)
    expect(firstAccessiblePath()).toBe('/statistics/visits')
  })
})
