import { describe, it, expect } from 'vitest'

describe('config', () => {
  it('exports config object with expected keys', async () => {
    const mod = await import('@/config')
    expect(mod.config).toBeDefined()
    expect('useMock' in mod.config).toBe(true)
    expect('apiBaseUrl' in mod.config).toBe(true)
  })
})
