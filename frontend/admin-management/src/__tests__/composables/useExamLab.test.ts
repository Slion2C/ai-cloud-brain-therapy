import { describe, it, expect, vi } from 'vitest'

vi.mock('@/api/client', () => ({
  get: vi.fn(),
}))

describe('useExamItems', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useExamItems } = await import('@/composables/useExamLab')
    const e = useExamItems()
    expect(e.items.value).toEqual([])
  })

  it('fetch() calls GET /api/admin/exam-items', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useExamItems } = await import('@/composables/useExamLab')
    const mockData = [{ itemId: 1, name: '胸部X光', category: '影像' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, data: mockData })

    const e = useExamItems()
    await e.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/exam-items')
    expect(e.items.value).toEqual(mockData)
  })

  it('fetch() falls back to r.items', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useExamItems } = await import('@/composables/useExamLab')
    const mockItems = [{ itemId: 2, name: 'CT' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: mockItems })

    const e = useExamItems()
    await e.fetch()
    expect(e.items.value).toEqual(mockItems)
  })

  it('fetch() sets items to [] when both missing', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useExamItems } = await import('@/composables/useExamLab')
    vi.mocked(get).mockResolvedValueOnce({ code: 200 })

    const e = useExamItems()
    await e.fetch()
    expect(e.items.value).toEqual([])
  })
})

describe('useLabItems', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useLabItems } = await import('@/composables/useExamLab')
    const l = useLabItems()
    expect(l.items.value).toEqual([])
  })

  it('fetch() calls GET /api/admin/lab-items', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useLabItems } = await import('@/composables/useExamLab')
    const mockData = [{ itemId: 1, name: '血常规', sampleType: '血液' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, data: mockData })

    const l = useLabItems()
    await l.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/lab-items')
    expect(l.items.value).toEqual(mockData)
  })

  it('fetch() falls back to r.items', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useLabItems } = await import('@/composables/useExamLab')
    const mockItems = [{ itemId: 2, name: '肝功能' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: mockItems })

    const l = useLabItems()
    await l.fetch()
    expect(l.items.value).toEqual(mockItems)
  })

  it('fetch() sets items to [] when both missing', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useLabItems } = await import('@/composables/useExamLab')
    vi.mocked(get).mockResolvedValueOnce({ code: 200 })

    const l = useLabItems()
    await l.fetch()
    expect(l.items.value).toEqual([])
  })
})
