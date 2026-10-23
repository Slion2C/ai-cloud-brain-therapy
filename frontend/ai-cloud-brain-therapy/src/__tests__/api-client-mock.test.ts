import { describe, it, expect, vi, beforeEach } from 'vitest'

describe('api/client - mock mode via config mutation', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    localStorage.clear()
  })

  it('returns data from mock handler', async () => {
    const cfg = await import('@/config')
    cfg.config.useMock = true
    const { apiRequest } = await import('@/api/client')
    const result = await apiRequest('/api/patient/login', { method: 'POST', body: '{"username":"test"}' })
    expect(result).toBeDefined()
    expect(result.token).toBeTruthy()
    cfg.config.useMock = false
  })

  it('strips query params and matches handler', async () => {
    const cfg = await import('@/config')
    cfg.config.useMock = true
    const { apiRequest } = await import('@/api/client')
    const result = await apiRequest('/api/doctor/list?departmentId=1')
    expect(result).toBeInstanceOf(Array)
    cfg.config.useMock = false
  })

  it('returns null for unknown endpoint', async () => {
    const cfg = await import('@/config')
    cfg.config.useMock = true
    const { apiRequest } = await import('@/api/client')
    const result = await apiRequest('/api/nonexistent/endpoint')
    expect(result).toBeNull()
    cfg.config.useMock = false
  })
})
