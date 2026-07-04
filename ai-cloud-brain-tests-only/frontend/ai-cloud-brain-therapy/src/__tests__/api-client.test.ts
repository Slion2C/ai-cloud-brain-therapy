import { describe, it, expect, vi, beforeEach } from 'vitest'

describe('api/client - token management', () => {
  beforeEach(() => localStorage.clear())

  it('getPatientToken returns null when no token', async () => {
    const { getPatientToken } = await import('@/api/client')
    expect(getPatientToken()).toBeNull()
  })

  it('getPatientToken returns stored token', async () => {
    localStorage.setItem('patientToken', 'test-token')
    const { getPatientToken } = await import('@/api/client')
    expect(getPatientToken()).toBe('test-token')
  })

  it('savePatientSession stores token and patient info', async () => {
    const { savePatientSession } = await import('@/api/client')
    savePatientSession({ token: 'jwt-abc', patient: { id: 1, name: '小明' } })
    expect(localStorage.getItem('patientToken')).toBe('jwt-abc')
    expect(localStorage.getItem('patientInfo')).toBe(JSON.stringify({ id: 1, name: '小明' }))
  })

  it('clearPatientSession removes all session data', async () => {
    localStorage.setItem('patientToken', 'x')
    localStorage.setItem('patientInfo', '{}')
    const { clearPatientSession } = await import('@/api/client')
    clearPatientSession()
    expect(localStorage.getItem('patientToken')).toBeNull()
    expect(localStorage.getItem('patientInfo')).toBeNull()
  })

  it('getPatientToken returns null after clear', async () => {
    const { savePatientSession, clearPatientSession, getPatientToken } = await import('@/api/client')
    savePatientSession({ token: 'x', patient: { id: 1 } })
    clearPatientSession()
    expect(getPatientToken()).toBeNull()
  })
})
