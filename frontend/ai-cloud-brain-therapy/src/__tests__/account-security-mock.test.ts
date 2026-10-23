import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

describe('account credentials mock contract', () => {
  beforeEach(() => { vi.useFakeTimers(); vi.resetModules() })
  afterEach(() => vi.useRealTimers())

  async function invoke(handler: any, body?: any) {
    const result = handler(body)
    await vi.runAllTimersAsync()
    return result
  }

  it('configures phone-created account once after profile completion without changing patient identity', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const login = await invoke(getMockHandler('POST', '/api/patient/login'), { loginMode: 'PHONE_CODE', username: '13800138001' })
    const initial = await invoke(getMockHandler('GET', '/api/patient/account-security'))
    expect(initial.data.usernameConfigurable).toBe(true)
    expect(initial.data.passwordLoginEnabled).toBe(false)
    await invoke(getMockHandler('PUT', '/api/patient/info'), { name: '测试患者', phone: '13800138001' })
    const saved = await invoke(getMockHandler('POST', '/api/patient/account-credentials'), { username: 'student_patient', password: 'Password123', captchaToken: 'mock-code', captchaCode: '123456' })
    expect(saved.data.patient.id).toBe(login.data.patient.id)
    expect(saved.data.patient.username).toBe('student_patient')
    expect(saved.data.patient.phone).toBe('13800138001')
    const security = await invoke(getMockHandler('GET', '/api/patient/account-security'))
    expect(security.data).toMatchObject({ username: 'student_patient', usernameConfigurable: false, passwordLoginEnabled: true })
  })
})
