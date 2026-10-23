import { afterEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/config', () => ({ config: { useMock: false, apiBaseUrl: '' } }))

import { doctorLogin, fetchDoctorWorkbench } from '@/api/client'

function response(status: number, data: unknown = {}): Response {
  return {
    status,
    ok: status >= 200 && status < 300,
    json: async () => ({ code: status === 200 ? 200 : status, data }),
  } as Response
}

describe('doctor API startup retry policy', () => {
  afterEach(() => {
    vi.useRealTimers()
    vi.unstubAllGlobals()
    localStorage.clear()
  })

  it('retries an idempotent GET after gateway 502 and returns the recovered response', async () => {
    vi.useFakeTimers()
    const fetch = vi.fn()
      .mockResolvedValueOnce(response(502))
      .mockResolvedValueOnce(response(503))
      .mockResolvedValueOnce(response(200, { pendingCount: 2 }))
    vi.stubGlobal('fetch', fetch)

    const pending = fetchDoctorWorkbench()
    await vi.advanceTimersByTimeAsync(200)
    await vi.advanceTimersByTimeAsync(400)

    await expect(pending).resolves.toEqual({ pendingCount: 2 })
    expect(fetch).toHaveBeenCalledTimes(3)
  })

  it('does not retry a mutating request after a gateway error', async () => {
    const fetch = vi.fn().mockResolvedValue(response(502))
    vi.stubGlobal('fetch', fetch)

    await expect(doctorLogin('doctor001', 'password')).rejects.toThrow('请求失败: 502')
    expect(fetch).toHaveBeenCalledOnce()
  })
})
