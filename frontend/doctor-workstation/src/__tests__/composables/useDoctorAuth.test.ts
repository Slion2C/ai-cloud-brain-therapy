import { describe, it, expect, vi, beforeEach } from 'vitest'
import * as client from '@/api/client'

vi.mock('@/api/client', () => ({
  doctorLogin: vi.fn(),
  saveDoctorSession: vi.fn(),
  clearDoctorSession: vi.fn(),
  getDoctorToken: vi.fn(),
  fetchDoctorTodayStatistics: vi.fn(),
}))

vi.mock('@/composables/useRole', () => ({
  setRole: vi.fn(),
}))

import { useDoctorAuth } from '@/composables/useDoctorAuth'

describe('useDoctorAuth()', () => {
  beforeEach(() => vi.clearAllMocks())

  // ── NORMAL ──
  it('delegates doctorLogin to api/client', () => {
    useDoctorAuth().doctorLogin('admin', 'pass123')
    expect(client.doctorLogin).toHaveBeenCalledWith('admin', 'pass123')
  })

  it('delegates saveDoctorSession with payload', () => {
    const payload = { token: 'abc', doctor: { id: 1 } }
    useDoctorAuth().saveDoctorSession(payload as any)
    expect(client.saveDoctorSession).toHaveBeenCalledWith(payload)
  })

  it('delegates clearDoctorSession', () => {
    useDoctorAuth().clearDoctorSession()
    expect(client.clearDoctorSession).toHaveBeenCalledTimes(1)
  })

  it('delegates getDoctorToken', () => {
    useDoctorAuth().getDoctorToken()
    expect(client.getDoctorToken).toHaveBeenCalledTimes(1)
  })

  it('delegates fetchDoctorTodayStatistics', () => {
    useDoctorAuth().fetchDoctorTodayStatistics()
    expect(client.fetchDoctorTodayStatistics).toHaveBeenCalledTimes(1)
  })

  it('returns all expected keys', () => {
    const keys = Object.keys(useDoctorAuth()).sort()
    expect(keys).toEqual([
      'clearDoctorSession', 'doctorLogin', 'fetchDoctorTodayStatistics',
      'getDoctorToken', 'saveDoctorSession', 'setRole',
    ])
  })

  // ── BOUNDARY ──
  it('calling functions with no arguments does not throw', () => {
    const auth = useDoctorAuth()
    expect(() => auth.clearDoctorSession()).not.toThrow()
    expect(() => auth.getDoctorToken()).not.toThrow()
    expect(() => auth.fetchDoctorTodayStatistics()).not.toThrow()
  })
})
