import { beforeEach, describe, expect, it } from 'vitest'
import { firstAccessiblePath, hasAdminPermission, permissionForPath, resolveAdminRedirect } from '@/auth/access'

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

  it('maps teaching routes to training permissions and lands a teaching admin there', () => {
    expect(permissionForPath('/teaching')).toBe('admin:training:read')
    expect(permissionForPath('/teaching/students')).toBe('admin:training:read')
    expect(permissionForPath('/students')).toBeUndefined()
    localStorage.setItem('adminInfo', JSON.stringify({
      roleCodes: ['TEACHING_ADMIN'],
      permissions: ['admin:overview:read', 'admin:training:read', 'admin:training:manage'],
    }))
    expect(firstAccessiblePath()).toBe('/teaching')
    expect(hasAdminPermission('admin:training:manage', true)).toBe(true)
    expect(hasAdminPermission(permissionForPath('/doctors'))).toBe(false)
  })

  it('gives read-only teaching users no write access', () => {
    localStorage.setItem('adminInfo', JSON.stringify({ permissions: ['admin:training:read'] }))
    expect(hasAdminPermission(permissionForPath('/teaching/cases'))).toBe(true)
    expect(hasAdminPermission('admin:training:manage', true)).toBe(false)
  })

  it('keeps login redirects inside accessible admin routes', () => {
    localStorage.setItem('adminInfo', JSON.stringify({
      permissions: ['admin:users:read'],
    }))

    expect(resolveAdminRedirect('/users?tab=active')).toBe('/users?tab=active')
    expect(resolveAdminRedirect('/')).toBe('/users')
    expect(resolveAdminRedirect('/devices')).toBe('/users')
    expect(resolveAdminRedirect('https://evil.example/phishing')).toBe('/users')
    expect(resolveAdminRedirect('//evil.example/phishing')).toBe('/users')
    expect(resolveAdminRedirect('/unknown')).toBe('/users')
  })
})
