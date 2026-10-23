import { describe, it, expect } from 'vitest'

describe('mock/triage', () => {
  it('exports triageSteps array', async () => {
    const mod = await import('@/mock/triage')
    expect(Array.isArray(mod.triageSteps)).toBe(true)
    expect(mod.triageSteps.length).toBeGreaterThan(0)
    expect(mod.triageSteps[0].id).toBeDefined()
    expect(mod.triageSteps[0].label).toBeDefined()
    expect(mod.triageSteps[0].question).toBeDefined()
  })

  it('each triageStep has required fields', async () => {
    const mod = await import('@/mock/triage')
    for (const step of mod.triageSteps) {
      expect(typeof step.id).toBe('string')
      expect(typeof step.label).toBe('string')
      expect(typeof step.question).toBe('string')
    }
  })

  it('exports mockDoctors array', async () => {
    const mod = await import('@/mock/triage')
    expect(Array.isArray(mod.mockDoctors)).toBe(true)
    expect(mod.mockDoctors.length).toBeGreaterThan(0)
    if (mod.mockDoctors.length > 0) {
      expect(mod.mockDoctors[0].name).toBeDefined()
      expect(mod.mockDoctors[0].title).toBeDefined()
      expect(mod.mockDoctors[0].dept).toBeDefined()
    }
  })
})
