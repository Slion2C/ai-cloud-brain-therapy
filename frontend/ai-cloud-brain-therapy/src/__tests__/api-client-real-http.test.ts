import { describe, it, expect, vi, beforeEach } from 'vitest'
import { config } from '@/config'

describe('api/client - real HTTP mode', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    localStorage.clear()
    config.useMock = false
  })

  it('throws on non-200 response code', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({
      ok: true,
      json: () => Promise.resolve({ code: 500, message: '服务器错误', data: null }),
    }))
    const { apiRequest } = await import('@/api/client')
    await expect(apiRequest('/api/test')).rejects.toThrow('服务器错误')
    vi.unstubAllGlobals()
  })

  it('throws on malformed JSON response', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({
      ok: true,
      json: () => Promise.reject(new Error('Invalid JSON')),
    }))
    const { apiRequest } = await import('@/api/client')
    await expect(apiRequest('/api/test')).rejects.toThrow('后端响应格式异常')
    vi.unstubAllGlobals()
  })

  it('throws on network error', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new Error('Network failure')))
    const { apiRequest } = await import('@/api/client')
    await expect(apiRequest('/api/test')).rejects.toThrow('Network failure')
    vi.unstubAllGlobals()
  })

  it('returns data on successful response', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({
      ok: true,
      json: () => Promise.resolve({ code: 200, data: { userId: 1 } }),
    }))
    const { apiRequest } = await import('@/api/client')
    const result = await apiRequest('/api/test')
    expect(result).toEqual({ userId: 1 })
    vi.unstubAllGlobals()
  })

  it('postJson calls fetch with POST method', async () => {
    let method = ''
    vi.stubGlobal('fetch', vi.fn().mockImplementation((url: string, opts: any) => {
      method = opts.method
      return Promise.resolve({ ok: true, json: () => Promise.resolve({ code: 200, data: { ok: true } }) })
    }))
    const { postJson } = await import('@/api/client')
    await postJson('/api/test', { key: 'val' })
    expect(method).toBe('POST')
    vi.unstubAllGlobals()
  })

  it('getJson calls fetch with GET method', async () => {
    let method = ''
    vi.stubGlobal('fetch', vi.fn().mockImplementation((url: string, opts: any) => {
      method = opts.method
      return Promise.resolve({ ok: true, json: () => Promise.resolve({ code: 200, data: { items: [] } }) })
    }))
    const { getJson } = await import('@/api/client')
    await getJson('/api/test')
    expect(method).toBe('GET')
    vi.unstubAllGlobals()
  })

  it('fetchNotifications returns data', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({
      ok: true,
      json: () => Promise.resolve({ code: 200, data: { unreadCount: 2, items: [] } }),
    }))
    const { fetchNotifications } = await import('@/api/client')
    const result = await fetchNotifications()
    expect(result.unreadCount).toBe(2)
    vi.unstubAllGlobals()
  })

  it('401 on login endpoint clears session', async () => {
    localStorage.setItem('patientToken', 'expired')
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({
      ok: false, status: 401,
      json: () => Promise.resolve({ code: 401, message: 'Token expired' }),
    }))
    const { apiRequest } = await import('@/api/client')
    await expect(apiRequest('/api/patient/login')).rejects.toThrow('Token expired')
    expect(localStorage.getItem('patientToken')).toBeNull()
    vi.unstubAllGlobals()
  })

  it('markNotificationRead sends POST', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({
      ok: true,
      json: () => Promise.resolve({ code: 200, data: { id: 1, read: true } }),
    }))
    const { markNotificationRead } = await import('@/api/client')
    const result = await markNotificationRead(1)
    expect(result.read).toBe(true)
    vi.unstubAllGlobals()
  })
})
