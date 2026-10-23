import { describe, it, expect, vi } from 'vitest'

vi.mock('@/api/client', () => ({
  get: vi.fn(),
  post: vi.fn(),
}))

describe('useSchedules', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useSchedules } = await import('@/composables/useSchedules')
    const s = useSchedules()
    expect(s.items.value).toEqual([])
    expect(s.loading.value).toBe(false)
  })

  it('fetch() calls GET /api/admin/schedules and sets items from r.data', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useSchedules } = await import('@/composables/useSchedules')
    const mockData = [{ scheduleId: 1, scheduleDate: '2026-07-01', doctorName: '张医生' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, data: mockData })

    const s = useSchedules()
    await s.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/schedules')
    expect(s.items.value).toEqual(mockData)
    expect(s.loading.value).toBe(false)
  })

  it('fetch() falls back to r.items when r.data is not an array', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useSchedules } = await import('@/composables/useSchedules')
    const mockItems = [{ scheduleId: 2 }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: mockItems })

    const s = useSchedules()
    await s.fetch()
    expect(s.items.value).toEqual(mockItems)
  })

  it('fetch() sets items to [] when both missing', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useSchedules } = await import('@/composables/useSchedules')
    vi.mocked(get).mockResolvedValueOnce({ code: 200 })

    const s = useSchedules()
    await s.fetch()
    expect(s.items.value).toEqual([])
  })

  it('fetch() sets loading false on error', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useSchedules } = await import('@/composables/useSchedules')
    vi.mocked(get).mockRejectedValueOnce(new Error('Error'))

    const s = useSchedules()
    await expect(s.fetch()).rejects.toThrow('Error')
    expect(s.loading.value).toBe(false)
  })

  it('save() calls POST /api/admin/schedule/save', async () => {
    vi.resetModules()
    const { post } = await import('@/api/client')
    const { useSchedules } = await import('@/composables/useSchedules')
    const payload = { doctorId: 1, scheduleDate: '2026-07-01' }
    vi.mocked(post).mockResolvedValueOnce({ code: 200 })

    const s = useSchedules()
    await s.save(payload)
    expect(post).toHaveBeenCalledWith('/api/admin/schedule/save', payload)
  })

  it('toggleStatus() calls POST /api/admin/schedule/status', async () => {
    vi.resetModules()
    const { post } = await import('@/api/client')
    const { useSchedules } = await import('@/composables/useSchedules')
    const payload = { scheduleId: 1, enabled: false }
    vi.mocked(post).mockResolvedValueOnce({ code: 200 })

    const s = useSchedules()
    await s.toggleStatus(payload)
    expect(post).toHaveBeenCalledWith('/api/admin/schedule/status', payload)
  })
})
