import { describe, it, expect, beforeEach, vi } from 'vitest'

describe('config', () => {
  const ORIGINAL_VITE_USE_MOCK = import.meta.env.VITE_USE_MOCK
  const ORIGINAL_VITE_API_BASE_URL = import.meta.env.VITE_API_BASE_URL

  beforeEach(() => {
    vi.resetModules()
  })

  // ── NORMAL ──

  it('returns the apiBaseUrl from VITE_API_BASE_URL env var when set', async () => {
    import.meta.env.VITE_API_BASE_URL = 'https://api.example.com'
    const { config } = await import('@/config')
    expect(config.apiBaseUrl).toBe('https://api.example.com')
  })

  it('returns useMock true when VITE_USE_MOCK is "true"', async () => {
    import.meta.env.VITE_USE_MOCK = 'true'
    const { config } = await import('@/config')
    expect(config.useMock).toBe(true)
  })

  it('returns useMock false when VITE_USE_MOCK is "false"', async () => {
    import.meta.env.VITE_USE_MOCK = 'false'
    const { config } = await import('@/config')
    expect(config.useMock).toBe(false)
  })

  // ── BOUNDARY / DEFAULT ──

  it('falls back to same-origin requests when VITE_API_BASE_URL is undefined', async () => {
    delete import.meta.env.VITE_API_BASE_URL
    const { config } = await import('@/config')
    expect(config.apiBaseUrl).toBe('')
  })

  it('falls back when VITE_API_BASE_URL is deleted (undefined)', async () => {
    delete import.meta.env.VITE_API_BASE_URL
    const { config } = await import('@/config')
    expect(config.apiBaseUrl).toBe('')
  })

  it('defaults useMock to false when env var is not "true"', async () => {
    import.meta.env.VITE_USE_MOCK = undefined
    const { config } = await import('@/config')
    expect(config.useMock).toBe(false)
  })

  it('useMock is false for a non-"true" string like "yes"', async () => {
    import.meta.env.VITE_USE_MOCK = 'yes'
    const { config } = await import('@/config')
    expect(config.useMock).toBe(false)
  })

  // ── EXCEPTION ──

  it('handles empty string VITE_API_BASE_URL by falling back', async () => {
    import.meta.env.VITE_API_BASE_URL = ''
    const { config } = await import('@/config')
    // The envStr function returns '' because it is defined, not null/undefined
    expect(config.apiBaseUrl).toBe('')
  })

  // ── STRUCTURE ──

  it('config object has exactly 2 keys', async () => {
    const { config } = await import('@/config')
    expect(Object.keys(config).sort()).toEqual(['apiBaseUrl', 'useMock'])
  })
})
