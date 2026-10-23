import { beforeEach, afterEach, describe, expect, it, vi } from 'vitest'
vi.mock('@/config', () => ({ config: { useMock: false, apiBaseUrl: '' } }))
import { examAiRequest } from '@/api/client'
describe('exam workflow API transport', () => {
  beforeEach(() => { localStorage.setItem('doctorToken', 'test-token') })
  afterEach(() => { vi.unstubAllGlobals(); localStorage.clear() })
  it('uses the gateway API route and bearer authentication', async () => {
    const fetch = vi.fn().mockResolvedValue({ ok: true, json: async () => ({ code: 200, data: [] }) }); vi.stubGlobal('fetch', fetch)
    await examAiRequest(8, 'tasks')
    expect(fetch).toHaveBeenCalledWith('/api/exam-order/exam-doctor/ai/8/tasks', expect.objectContaining({ headers: expect.objectContaining({ Authorization: 'Bearer test-token' }) }))
  })
})
