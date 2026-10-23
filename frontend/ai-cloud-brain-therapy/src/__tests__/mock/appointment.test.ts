import { describe, it, expect } from 'vitest'

describe('mock/appointment', () => {
  it('exports data', async () => {
    const mod = await import('@/mock/appointment')
    expect(mod).toBeDefined()
  })
})
