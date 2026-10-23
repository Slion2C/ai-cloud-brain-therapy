import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/config', () => ({ config: { useMock: false, apiBaseUrl: '' } }))

import { fetchAsrConfig } from '@/api/client'
import { getMockHandler } from '@/api/mockHandlers'

describe('doctor ASR configuration', () => {
  beforeEach(() => { localStorage.setItem('doctorToken', 'doctor-test-token') })
  afterEach(() => { vi.unstubAllGlobals(); localStorage.clear() })

  it('uses the doctor endpoint and doctor token instead of an administrator API', async () => {
    const data = { baseUrl: 'dashscope.aliyuncs.com', model: '', apiKeyConfigured: false, sessionToken: null }
    const fetch = vi.fn().mockResolvedValue({ ok: true, json: async () => ({ code: 200, data }) })
    vi.stubGlobal('fetch', fetch)

    await expect(fetchAsrConfig()).resolves.toEqual(data)

    expect(fetch).toHaveBeenCalledOnce()
    expect(fetch).toHaveBeenCalledWith('/api/doctor/copilot/asr-config', expect.objectContaining({
      headers: expect.objectContaining({ Authorization: 'Bearer doctor-test-token' }),
    }))
  })

  it('keeps the mock contract on the same doctor route without fabricating a credential', async () => {
    const handler = getMockHandler('GET', '/api/doctor/copilot/asr-config')
    expect(handler).toBeTypeOf('function')
    const response = await handler!()
    expect(response.data.apiKeyConfigured).toBe(false)
    expect(response.data).not.toHaveProperty('apiKey')
    expect(response.data).not.toHaveProperty('sessionToken')
    expect(getMockHandler('GET', '/api/admin/asr-config')).toBeUndefined()
  })
})
