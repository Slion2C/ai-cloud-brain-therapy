import { describe, it, expect, vi } from 'vitest'

vi.mock('@/api/client', () => ({
  get: vi.fn(),
}))

describe('useDoctors', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useDoctors } = await import('@/composables/useDoctors')
    const d = useDoctors()
    expect(d.items.value).toEqual([])
    expect(d.loading.value).toBe(false)
  })

  it('fetch() calls GET /api/admin/doctors and sets items from r.data (array)', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDoctors } = await import('@/composables/useDoctors')
    const mockData = [{ doctorId: 1, name: '张医生' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, data: mockData })

    const d = useDoctors()
    await d.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/doctors')
    expect(d.items.value).toEqual(mockData)
    expect(d.loading.value).toBe(false)
  })

  it('fetch() falls back to r.items when r.data is not an array', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDoctors } = await import('@/composables/useDoctors')
    const mockItems = [{ doctorId: 2, name: '李医生' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: mockItems })

    const d = useDoctors()
    await d.fetch()
    expect(d.items.value).toEqual(mockItems)
  })

  it('fetch() sets items to [] when both data and items are missing', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDoctors } = await import('@/composables/useDoctors')
    vi.mocked(get).mockResolvedValueOnce({ code: 200 })

    const d = useDoctors()
    await d.fetch()
    expect(d.items.value).toEqual([])
  })

  it('fetch() sets loading false on error', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDoctors } = await import('@/composables/useDoctors')
    vi.mocked(get).mockRejectedValueOnce(new Error('Network error'))

    const d = useDoctors()
    await expect(d.fetch()).rejects.toThrow('Network error')
    expect(d.loading.value).toBe(false)
  })
})
