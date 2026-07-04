import { describe, it, expect, beforeEach, vi } from 'vitest'
import type { RoleId } from '@/types'

describe('useRole()', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  it('defaults to "doctor" when no localStorage value exists', async () => {
    vi.resetModules()
    const { useRole } = await import('@/composables/useRole')
    const { currentRole, roleLabel } = useRole()
    expect(currentRole.value).toBe('doctor')
    expect(roleLabel.value).toBe('门诊医生')
  })

  it('reads persisted role from localStorage', async () => {
    localStorage.setItem('doctorRoleId', 'lab')
    vi.resetModules()
    const { useRole } = await import('@/composables/useRole')
    const { currentRole } = useRole()
    expect(currentRole.value).toBe('lab')
  })

  it('setRole updates currentRole and persists to localStorage', async () => {
    vi.resetModules()
    const { useRole, setRole } = await import('@/composables/useRole')
    setRole('exam')
    const { currentRole } = useRole()
    expect(currentRole.value).toBe('exam')
    expect(localStorage.getItem('doctorRoleId')).toBe('exam')
  })

  it('roleLabel returns correct label for each role', async () => {
    vi.resetModules()
    const { useRole, setRole } = await import('@/composables/useRole')
    const { roleLabel } = useRole()
    setRole('doctor'); expect(roleLabel.value).toBe('门诊医生')
    setRole('exam'); expect(roleLabel.value).toBe('检查医生')
    setRole('lab'); expect(roleLabel.value).toBe('检验医生')
    setRole('pharmacy'); expect(roleLabel.value).toBe('药房管理员')
  })

  it('isRole returns true only for matching roleId', async () => {
    vi.resetModules()
    const { useRole, setRole } = await import('@/composables/useRole')
    setRole('doctor')
    const { isRole } = useRole()
    expect(isRole('doctor')).toBe(true)
    expect(isRole('exam')).toBe(false)
  })

  it('isOneOf returns true when currentRole is in the list', async () => {
    vi.resetModules()
    const { useRole, setRole } = await import('@/composables/useRole')
    setRole('pharmacy')
    const { isOneOf } = useRole()
    expect(isOneOf('doctor', 'pharmacy')).toBe(true)
    expect(isOneOf('exam', 'lab')).toBe(false)
  })

  it('setRole with invalid roleId does NOT change currentRole', async () => {
    vi.resetModules()
    const { useRole, setRole } = await import('@/composables/useRole')
    setRole('invalid-role' as RoleId)
    const { currentRole } = useRole()
    expect(currentRole.value).toBe('doctor')
    expect(localStorage.getItem('doctorRoleId')).toBeNull()
  })

  it('isOneOf with empty args returns false', async () => {
    vi.resetModules()
    const { useRole } = await import('@/composables/useRole')
    const { isOneOf } = useRole()
    expect(isOneOf()).toBe(false)
  })

  it('ROLES constant contains exactly 4 entries', async () => {
    vi.resetModules()
    const { ROLES } = await import('@/composables/useRole')
    expect(ROLES).toHaveLength(4)
  })
})
