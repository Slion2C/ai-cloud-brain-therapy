import { ref } from 'vue'
import { get, post } from '@/api/client'

export interface AiConfig {
  rag: { enabled: boolean; syncOnStartup: boolean; topK: number }
  llm: { enabled: boolean; baseUrl: string; apiKeyMasked: string; model: string; timeoutSeconds: number }
  embedding: { baseUrl: string; apiKeyMasked: string; model: string; timeoutSeconds: number }
  chroma: { baseUrl: string; collectionName: string }
}

export function useAiConfig() {
  const config = ref<AiConfig | null>(null)

  async function fetch() {
    const res = await get<any>('/api/admin/ai-config')
    config.value = res
  }

  async function save(data: any) {
    return post('/api/admin/ai-config/save', data)
  }

  return { config, fetch, save }
}
