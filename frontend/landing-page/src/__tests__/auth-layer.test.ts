import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  clearDoctorSession,
  clearPatientSession,
  continueUrl,
  addLocalSessionHandoff,
  doctorLogin,
  getDoctorToken,
  getPatientToken,
  isLoggedIn,
  patientLogin,
  saveDoctorSession,
  savePatientSession,
  safeRedirect,
  sendCaptcha,
} from '@/api/client'

describe('landing authentication layer', () => {
  beforeEach(() => {
    localStorage.clear()
    vi.restoreAllMocks()
  })

  it('keeps patient and doctor sessions isolated', () => {
    savePatientSession({ token: 'p-token', patient: { id: 1 } })
    saveDoctorSession({ token: 'd-token', doctor: { roleId: 'exam' } })
    expect(getPatientToken()).toBe('p-token')
    expect(getDoctorToken()).toBe('d-token')
    expect(isLoggedIn('patient')).toBe(true)
    expect(isLoggedIn('doctor')).toBe(true)

    clearPatientSession()
    expect(getPatientToken()).toBeNull()
    expect(getDoctorToken()).toBe('d-token')
    clearDoctorSession()
    expect(getDoctorToken()).toBeNull()
  })

  it('uses the project response envelope and saves login sessions', async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(new Response(JSON.stringify({ code: 200, data: { captchaToken: 'captcha' } }), { status: 200 }))
      .mockResolvedValueOnce(new Response(JSON.stringify({ code: 200, data: { token: 'pt', patient: { id: 2 } } }), { status: 200 }))
      .mockResolvedValueOnce(new Response(JSON.stringify({ code: 200, data: { token: 'dt', doctor: { roleId: 'lab' } } }), { status: 200 }))
    vi.stubGlobal('fetch', fetchMock)

    await expect(sendCaptcha('13800138000')).resolves.toMatchObject({ captchaToken: 'captcha' })
    await patientLogin({ username: 'p', password: 'pw', captchaCode: '1234', captchaToken: 'captcha', deviceId: 'landing' })
    await doctorLogin('d', 'pw')

    expect(fetchMock).toHaveBeenNthCalledWith(1, '/api/auth/captcha/send', expect.objectContaining({ method: 'POST' }))
    expect(fetchMock).toHaveBeenNthCalledWith(2, '/api/patient/login', expect.objectContaining({ body: expect.stringContaining('captchaCode') }))
    expect(fetchMock).toHaveBeenNthCalledWith(3, '/api/doctor/login', expect.objectContaining({ body: JSON.stringify({ username: 'd', password: 'pw' }) }))
    expect(getPatientToken()).toBe('pt')
    expect(getDoctorToken()).toBe('dt')
  })

  it('allows only safe relative redirects and applies role homes', () => {
    saveDoctorSession({ token: 'dt', doctor: { roleId: 'exam' } })
    expect(safeRedirect('/records?tab=1#latest')).toBe('/records?tab=1#latest')
    expect(safeRedirect('https://evil.example')).toBeUndefined()
    expect(safeRedirect('//evil.example')).toBeUndefined()
    expect(safeRedirect('/\\\\evil.example')).toBeUndefined()
    expect(continueUrl('doctor', '/outpatient')).toBe('/doctor/exam-workbench')

    saveDoctorSession({ token: 'dt2', doctor: { roleId: 'doctor' } })
    expect(continueUrl('doctor', '/outpatient?from=landing')).toBe('/doctor/outpatient?from=landing')
    expect(continueUrl('patient', 'https://evil.example')).toBe('/patient/')
  })

  it('bridges sessions only between loopback development origins', () => {
    savePatientSession({ token: 'patient-handoff-token', patient: { id: 1 } })
    const handoff = addLocalSessionHandoff('http://127.0.0.1:5173/triage', 'patient')
    expect(handoff).toContain('landing_handoff=')
    expect(decodeURIComponent(new URL(handoff).hash)).toContain('patient-handoff-token')
    expect(addLocalSessionHandoff('https://patient.example/triage', 'patient')).toBe('https://patient.example/triage')
  })
})
