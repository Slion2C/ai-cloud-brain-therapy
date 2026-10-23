import { describe, it, expect, vi } from 'vitest'

vi.mock('@/api/client', () => ({
  get: vi.fn(),
  post: vi.fn(),
}))

describe('useDrugs', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useDrugs } = await import('@/composables/useDrugs')
    const d = useDrugs()
    expect(d.items.value).toEqual([])
    // useDrugs has no loading ref
  })

  it('fetch() calls GET /api/admin/drugs and sets items from r.data', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDrugs } = await import('@/composables/useDrugs')
    const mockData = [{ drugId: 1, drugName: '阿莫西林' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, data: mockData })

    const d = useDrugs()
    await d.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/drugs')
    expect(d.items.value).toEqual(mockData)
  })

  it('fetch() falls back to r.items when r.data is not an array', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDrugs } = await import('@/composables/useDrugs')
    const mockItems = [{ drugId: 2, drugName: '布洛芬' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: mockItems })

    const d = useDrugs()
    await d.fetch()
    expect(d.items.value).toEqual(mockItems)
  })

  it('fetch() sets items to [] when both missing', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDrugs } = await import('@/composables/useDrugs')
    vi.mocked(get).mockResolvedValueOnce({ code: 200 })

    const d = useDrugs()
    await d.fetch()
    expect(d.items.value).toEqual([])
  })

  it('save() calls POST /api/admin/drug/save', async () => {
    vi.resetModules()
    const { post } = await import('@/api/client')
    const { useDrugs } = await import('@/composables/useDrugs')
    const payload = { drugName: '新药品' }
    vi.mocked(post).mockResolvedValueOnce({ code: 200 })

    const d = useDrugs()
    await d.save(payload)
    expect(post).toHaveBeenCalledWith('/api/admin/drug/save', payload)
  })

  it('toggleStatus() calls POST /api/admin/drug/status', async () => {
    vi.resetModules()
    const { post } = await import('@/api/client')
    const { useDrugs } = await import('@/composables/useDrugs')
    const payload = { drugId: 1, enabled: false }
    vi.mocked(post).mockResolvedValueOnce({ code: 200 })

    const d = useDrugs()
    await d.toggleStatus(payload)
    expect(post).toHaveBeenCalledWith('/api/admin/drug/status', payload)
  })
})
