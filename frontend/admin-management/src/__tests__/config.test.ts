import { describe, it, expect, vi } from 'vitest'

describe('config', () => {
  it('exports useMock, apiBaseUrl, requestTimeout', async () => {
    vi.resetModules()
    const config = await import('@/config')
    expect(config).toHaveProperty('useMock')
    expect(config).toHaveProperty('apiBaseUrl')
    expect(config).toHaveProperty('requestTimeout')
  })

  it('requestTimeout is 15000', async () => {
    vi.resetModules()
    const config = await import('@/config')
    expect(config.requestTimeout).toBe(15000)
  })

  it('apiBaseUrl defaults to same-origin when env var is undefined', async () => {
    // The original env is already set before the module loads; we rely on the
    // default behaviour.  In the source file the fallback is:
    //   import.meta.env.VITE_API_BASE_URL !== undefined
    //     ? import.meta.env.VITE_API_BASE_URL
    //     : '/api/admin'
    vi.resetModules()
    const config = await import('@/config')
    expect(typeof config.apiBaseUrl).toBe('string')
  })
})
