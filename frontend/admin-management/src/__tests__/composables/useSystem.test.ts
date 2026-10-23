import { describe, it, expect, vi } from 'vitest'

vi.mock('@/api/client', () => ({
  get: vi.fn(),
}))

describe('useAiPrompts', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useAiPrompts } = await import('@/composables/useSystem')
    const p = useAiPrompts()
    expect(p.items.value).toEqual([])
  })

  it('fetch() calls GET /api/admin/ai-prompts and sets items from res.data', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useAiPrompts } = await import('@/composables/useSystem')
    const mockData = [{ id: 1, name: '分诊提示词', promptText: '你是一个分诊助手' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, data: mockData })

    const p = useAiPrompts()
    await p.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/ai-prompts')
    expect(p.items.value).toEqual(mockData)
  })

  it('fetch() falls back to res.items when res.data is not an array', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useAiPrompts } = await import('@/composables/useSystem')
    const mockItems = [{ id: 2, name: '诊断提示词' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: mockItems })

    const p = useAiPrompts()
    await p.fetch()
    expect(p.items.value).toEqual(mockItems)
  })

  it('fetch() sets items to [] when both missing', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useAiPrompts } = await import('@/composables/useSystem')
    vi.mocked(get).mockResolvedValueOnce({ code: 200 })

    const p = useAiPrompts()
    await p.fetch()
    expect(p.items.value).toEqual([])
  })
})

describe('useDiseaseRules', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useDiseaseRules } = await import('@/composables/useSystem')
    const r = useDiseaseRules()
    expect(r.items.value).toEqual([])
  })

  it('fetch() calls GET /api/admin/disease-rules', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDiseaseRules } = await import('@/composables/useSystem')
    const mockData = [{ id: 1, diseaseName: '高血压', keywords: '头晕' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, data: mockData })

    const r = useDiseaseRules()
    await r.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/disease-rules')
    expect(r.items.value).toEqual(mockData)
  })

  it('fetch() falls back to res.items', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDiseaseRules } = await import('@/composables/useSystem')
    const mockItems = [{ id: 2, diseaseName: '糖尿病' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: mockItems })

    const r = useDiseaseRules()
    await r.fetch()
    expect(r.items.value).toEqual(mockItems)
  })

  it('fetch() sets items to [] when both missing', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDiseaseRules } = await import('@/composables/useSystem')
    vi.mocked(get).mockResolvedValueOnce({ code: 200 })

    const r = useDiseaseRules()
    await r.fetch()
    expect(r.items.value).toEqual([])
  })
})

describe('useIndicatorRules', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useIndicatorRules } = await import('@/composables/useSystem')
    const r = useIndicatorRules()
    expect(r.items.value).toEqual([])
  })

  it('fetch() calls GET /api/admin/indicator-rules', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useIndicatorRules } = await import('@/composables/useSystem')
    const mockData = [{ id: 1, indicatorName: '白细胞', itemType: 'lab' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, data: mockData })

    const r = useIndicatorRules()
    await r.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/indicator-rules')
    expect(r.items.value).toEqual(mockData)
  })

  it('fetch() falls back to res.items', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useIndicatorRules } = await import('@/composables/useSystem')
    const mockItems = [{ id: 2, indicatorName: '红细胞' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: mockItems })

    const r = useIndicatorRules()
    await r.fetch()
    expect(r.items.value).toEqual(mockItems)
  })

  it('fetch() sets items to [] when both missing', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useIndicatorRules } = await import('@/composables/useSystem')
    vi.mocked(get).mockResolvedValueOnce({ code: 200 })

    const r = useIndicatorRules()
    await r.fetch()
    expect(r.items.value).toEqual([])
  })
})
