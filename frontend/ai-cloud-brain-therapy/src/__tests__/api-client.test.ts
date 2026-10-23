import { describe, it, expect, vi, beforeEach } from 'vitest'

describe('api/client - token management', () => {
  beforeEach(() => {
    localStorage.clear()
    window.history.replaceState({}, '', '/')
  })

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

  it('consumes a patient handoff before routing and removes the token from the URL', async () => {
    const { consumeLandingSessionHandoff, getPatientToken } = await import('@/api/client')
    const payload = encodeURIComponent(JSON.stringify({ role: 'patient', token: 'handoff-token', hash: 'from-landing' }))
    window.history.replaceState({}, '', `/?redirect=%2Ftriage#landing_handoff=${payload}`)

    expect(consumeLandingSessionHandoff()).toBe(true)
    expect(getPatientToken()).toBe('handoff-token')
    expect(localStorage.getItem('patientInfo')).toBe('{}')
    expect(window.location.hash).toBe('#from-landing')
    expect(window.location.href).not.toContain('landing_handoff')
  })

  it('rejects foreign-role or malformed handoffs without writing a session', async () => {
    const { consumeLandingSessionHandoff, getPatientToken } = await import('@/api/client')
    const doctorPayload = encodeURIComponent(JSON.stringify({ role: 'doctor', token: 'doctor-token' }))
    window.history.replaceState({}, '', `/#landing_handoff=${doctorPayload}`)
    expect(consumeLandingSessionHandoff()).toBe(false)
    expect(getPatientToken()).toBeNull()
    expect(window.location.hash).toBe('')

    window.history.replaceState({}, '', '/#landing_handoff=not-json')
    expect(consumeLandingSessionHandoff()).toBe(false)
    expect(getPatientToken()).toBeNull()
    expect(window.location.hash).toBe('')
  })
})
