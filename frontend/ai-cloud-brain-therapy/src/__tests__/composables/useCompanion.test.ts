import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/api/client', () => ({
  postJson: vi.fn(),
}))

import { useCompanion } from '@/composables/useCompanion'
import * as client from '@/api/client'

describe('useCompanion()', () => {
  beforeEach(() => vi.clearAllMocks())

  it('generates a plan from the patient feeling and focus', async () => {
    vi.mocked(client.postJson).mockResolvedValue({
      focus: '睡眠',
      confidence: 88,
      actions: [{ id: 'sleep', title: '提前入睡' }],
    })

    const companion = useCompanion()
    const result = await companion.generatePlan({ feeling: '昨晚睡得不好', focus: '睡眠' })

    expect(client.postJson).toHaveBeenCalledWith('/api/ai/patient/companion/plan', {
      feeling: '昨晚睡得不好',
      focus: '睡眠',
    })
    expect(result?.focus).toBe('睡眠')
    expect(companion.plan.value?.confidence).toBe(88)
    expect(companion.loading.value).toBe(false)
    expect(companion.error.value).toBeNull()
  })

  it('exposes a readable error when generation fails', async () => {
    vi.mocked(client.postJson).mockRejectedValue(new Error('服务暂不可用'))
    const companion = useCompanion()

    await expect(companion.generatePlan()).rejects.toThrow('服务暂不可用')
    expect(companion.error.value).toBe('服务暂不可用')
    expect(companion.loading.value).toBe(false)
  })
})
