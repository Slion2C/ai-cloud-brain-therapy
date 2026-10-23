import { beforeEach, describe, expect, it } from 'vitest'
import { consumeLandingSessionHandoff } from '@/api/sessionHandoff'

function setLocation(path: string): void {
  window.history.replaceState({}, '', path)
}

describe('landing session handoff', () => {
  beforeEach(() => {
    localStorage.clear()
    setLocation('/doctor/workbench')
  })

  it('imports a doctor token and role before the route guard runs', () => {
    const payload = encodeURIComponent(JSON.stringify({ role: 'doctor', token: 'handoff-token', roleId: 'exam' }))
    setLocation(`/doctor/exam-workbench#landing_handoff=${payload}`)

    expect(consumeLandingSessionHandoff()).toBe(true)
    expect(localStorage.getItem('doctorToken')).toBe('handoff-token')
    expect(localStorage.getItem('doctorRoleId')).toBe('exam')
    expect(localStorage.getItem('doctorInfo')).toBe(JSON.stringify({ roleId: 'exam' }))
    expect(window.location.hash).toBe('')
    expect(window.location.pathname).toBe('/doctor/exam-workbench')
  })

  it('defaults a missing or unknown role id to the outpatient doctor', () => {
    const payload = encodeURIComponent(JSON.stringify({ role: 'doctor', token: 'token' }))
    setLocation(`/doctor/workbench#landing_handoff=${payload}`)

    expect(consumeLandingSessionHandoff()).toBe(true)
    expect(localStorage.getItem('doctorRoleId')).toBe('doctor')
  })

  it('rejects a patient handoff and clears its fragment', () => {
    const payload = encodeURIComponent(JSON.stringify({ role: 'patient', token: 'patient-token' }))
    setLocation(`/doctor/login#landing_handoff=${payload}`)

    expect(consumeLandingSessionHandoff()).toBe(false)
    expect(localStorage.getItem('doctorToken')).toBeNull()
    expect(window.location.hash).toBe('')
  })

  it('rejects malformed payloads without throwing', () => {
    setLocation('/doctor/login#landing_handoff=%7Bbroken')

    expect(consumeLandingSessionHandoff()).toBe(false)
    expect(localStorage.getItem('doctorToken')).toBeNull()
    expect(window.location.hash).toBe('')
  })
})

