import { describe, it, expect } from 'vitest'

describe('EmptyState.vue', () => {
  it('can be imported', async () => {
    const mod = await import('@/components/EmptyState.vue')
    expect(mod.default).toBeDefined()
  })
})
