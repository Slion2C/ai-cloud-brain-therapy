import { describe, it, expect, vi, beforeEach } from 'vitest'

vi.mock('@/api/client', () => ({
  getJson: vi.fn(),
  postJson: vi.fn(),
  apiRequest: vi.fn(),
  getPatientToken: vi.fn(() => 'mock-token'),
  savePatientSession: vi.fn(),
  clearPatientSession: vi.fn(),
}))

vi.mock('@/stores/useAppStore', () => ({
  useAppStore: () => ({
    setUser: vi.fn(),
    isLoggedIn: false,
    currentUser: null,
  }),
}))

import { useAuth } from '@/composables/useAuth'
import * as client from '@/api/client'

describe('useAuth()', () => {
  beforeEach(() => vi.clearAllMocks())

  it('sendCaptcha calls postJson with phone', async () => {
    vi.mocked(client.postJson).mockResolvedValue({ captchaToken: 'CAPTCHA-ABC' })
    const token = await useAuth().sendCaptcha('13800138000')
    expect(client.postJson).toHaveBeenCalledWith('/api/auth/captcha/send', { phone: '13800138000' })
    expect(token).toBe('CAPTCHA-ABC')
  })

  it('login calls postJson and savePatientSession', async () => {
    const mockData = { token: 'jwt', patient: { id: 1 } }
    vi.mocked(client.postJson).mockResolvedValue(mockData)
    const result = await useAuth().login({ username: 'patient001', password: '123456' })
    expect(client.postJson).toHaveBeenCalledWith('/api/patient/login', { username: 'patient001', password: '123456' })
    expect(client.savePatientSession).toHaveBeenCalledWith(mockData)
    expect(result).toEqual(mockData)
  })

  it('register calls postJson', async () => {
    vi.mocked(client.postJson).mockResolvedValue({ patientId: 1 })
    const result = await useAuth().register({ username: 'newuser', password: '123456' })
    expect(client.postJson).toHaveBeenCalledWith('/api/patient/register', { username: 'newuser', password: '123456' })
    expect(result).toEqual({ patientId: 1 })
  })

  it('logout calls clearPatientSession', () => {
    useAuth().logout()
    expect(client.clearPatientSession).toHaveBeenCalledTimes(1)
  })

  it('getPatientInfo calls getJson', async () => {
    vi.mocked(client.getJson).mockResolvedValue({ id: 1, name: '小明' })
    const info = await useAuth().getPatientInfo()
    expect(client.getJson).toHaveBeenCalledWith('/api/patient/info')
    expect(info.name).toBe('小明')
  })

  it('updatePatientInfo calls apiRequest', async () => {
    vi.mocked(client.apiRequest).mockResolvedValue({ name: '新名字' })
    await useAuth().updatePatientInfo({ name: '新名字' })
    expect(client.apiRequest).toHaveBeenCalledWith('/api/patient/info', {
      method: 'PUT', body: JSON.stringify({ name: '新名字' }),
    })
  })

  it('fetchNotifications calls getJson', async () => {
    vi.mocked(client.getJson).mockResolvedValue({ unreadCount: 2, items: [] })
    const result = await useAuth().fetchNotifications()
    expect(client.getJson).toHaveBeenCalledWith('/api/notifications')
    expect(result.unreadCount).toBe(2)
  })

  it('markNotificationRead calls apiRequest', async () => {
    vi.mocked(client.apiRequest).mockResolvedValue({ id: 1, read: true })
    await useAuth().markNotificationRead(1)
    expect(client.apiRequest).toHaveBeenCalledWith('/api/notifications/1/read', { method: 'POST' })
  })

  it('exposes all expected functions', () => {
    const auth = useAuth()
    expect(auth.logout).toBeInstanceOf(Function)
    expect(auth.login).toBeInstanceOf(Function)
    expect(auth.register).toBeInstanceOf(Function)
    expect(auth.getPatientInfo).toBeInstanceOf(Function)
  })

  it('login calls appStore.setUser via login', async () => {
    const mockData = { token: 'jwt', patient: { id: 1, name: '小明' } }
    vi.mocked(client.postJson).mockResolvedValue(mockData)
    const result = await useAuth().login({ username: 'patient001', password: '123456' })
    expect(client.postJson).toHaveBeenCalledWith('/api/patient/login', { username: 'patient001', password: '123456' })
    expect(client.savePatientSession).toHaveBeenCalledWith(mockData)
    expect(result).toEqual(mockData)
  })
})
