import { describe, it, expect, vi } from 'vitest'

vi.mock('@/api/client', () => ({
  get: vi.fn(),
}))

describe('useAiLogs', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useAiLogs } = await import('@/composables/useAiLogs')
    const l = useAiLogs()
    expect(l.items.value).toEqual([])
  })

  it('fetch() calls GET /api/admin/ai-logs and sets items from r.data', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useAiLogs } = await import('@/composables/useAiLogs')
    const mockData = [{ id: 1, scene: 'TRIAGE', success: true }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, data: mockData })

    const l = useAiLogs()
    await l.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/ai-logs')
    expect(l.items.value).toEqual(mockData)
  })

  it('fetch() falls back to r.items when r.data is not an array', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useAiLogs } = await import('@/composables/useAiLogs')
    const mockItems = [{ id: 2, scene: 'DIAGNOSIS', success: false }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: mockItems })

    const l = useAiLogs()
    await l.fetch()
    expect(l.items.value).toEqual(mockItems)
  })

  it('fetch() sets items to [] when both missing', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useAiLogs } = await import('@/composables/useAiLogs')
    vi.mocked(get).mockResolvedValueOnce({ code: 200 })

    const l = useAiLogs()
    await l.fetch()
    expect(l.items.value).toEqual([])
  })
})
