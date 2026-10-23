import { describe, it, expect, vi } from 'vitest'

vi.mock('@/api/client', () => ({
  get: vi.fn(),
  post: vi.fn(),
}))

describe('useAiConfig', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useAiConfig } = await import('@/composables/useAiConfig')
    const c = useAiConfig()
    expect(c.config.value).toBeNull()
  })

  it('fetch() calls GET /api/admin/ai-config and sets config', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useAiConfig } = await import('@/composables/useAiConfig')
    const mockConfig = {
      rag: { enabled: true, syncOnStartup: false, topK: 5 },
      llm: { enabled: true, baseUrl: 'https://api.siliconflow.cn/v1', apiKeyMasked: 'sk-***', model: 'Qwen/Qwen2.5-72B-Instruct', timeoutSeconds: 60 },
    }
    vi.mocked(get).mockResolvedValueOnce(mockConfig)

    const c = useAiConfig()
    await c.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/ai-config')
    expect(c.config.value).toEqual({
      rag: { enabled: true, syncOnStartup: false, topK: 5 },
      llm: { enabled: true, baseUrl: 'https://api.siliconflow.cn/v1', apiKeyMasked: 'sk-***', model: 'Qwen/Qwen2.5-72B-Instruct', timeoutSeconds: 60 },
      embedding: { baseUrl: '', apiKeyMasked: '', model: '', timeoutSeconds: 60 },
      chroma: { baseUrl: '', collectionName: '' },
      asr: { baseUrl: '', apiKeyMasked: '', model: '' },
    })
  })

  it('save() calls POST /api/admin/ai-config/save', async () => {
    vi.resetModules()
    const { post } = await import('@/api/client')
    const { useAiConfig } = await import('@/composables/useAiConfig')
    const payload = { rag: { enabled: false, topK: 5 }, llm: { enabled: false, baseUrl: '', model: '', timeoutSeconds: 60 }, embedding: { baseUrl: '', model: '', timeoutSeconds: 60 }, chroma: { baseUrl: '', collectionName: '' }, asr: {} }
    vi.mocked(post).mockResolvedValueOnce({ code: 200 })

    const c = useAiConfig()
    await c.save(payload)
    expect(post).toHaveBeenCalledWith('/api/admin/ai-config/save', payload)
  })
})
