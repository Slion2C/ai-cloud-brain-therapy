import { describe, it, expect } from 'vitest'

describe('ErrorState.vue', () => {
  it('can be imported', async () => {
    const mod = await import('@/components/ErrorState.vue')
    expect(mod.default).toBeDefined()
  })
})
