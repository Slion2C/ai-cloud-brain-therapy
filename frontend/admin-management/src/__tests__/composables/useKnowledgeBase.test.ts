import { describe, it, expect, vi } from 'vitest'

vi.mock('@/api/client', () => ({
  get: vi.fn(),
}))

describe('useDocuments', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useDocuments } = await import('@/composables/useKnowledgeBase')
    const d = useDocuments()
    expect(d.items.value).toEqual([])
  })

  it('fetch() calls GET /api/admin/rag-documents', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDocuments } = await import('@/composables/useKnowledgeBase')
    const mockData = [{ id: 1, title: '知识库文档', docType: 'MD' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, data: mockData })

    const d = useDocuments()
    await d.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/rag-documents')
    expect(d.items.value).toEqual(mockData)
  })

  it('fetch() falls back to r.items when r.data is not an array', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDocuments } = await import('@/composables/useKnowledgeBase')
    const mockItems = [{ id: 2, title: '另一个文档' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: mockItems })

    const d = useDocuments()
    await d.fetch()
    expect(d.items.value).toEqual(mockItems)
  })

  it('fetch() sets items to [] when both missing', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDocuments } = await import('@/composables/useKnowledgeBase')
    vi.mocked(get).mockResolvedValueOnce({ code: 200 })

    const d = useDocuments()
    await d.fetch()
    expect(d.items.value).toEqual([])
  })
})
