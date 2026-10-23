import { ref } from 'vue'
import { get, post } from '@/api/client'

export interface AiConfig {
  rag: { enabled: boolean; syncOnStartup: boolean; topK: number }
  llm: { enabled: boolean; baseUrl: string; apiKeyMasked: string; model: string; timeoutSeconds: number }
  embedding: { baseUrl: string; apiKeyMasked: string; model: string; timeoutSeconds: number }
  chroma: { baseUrl: string; collectionName: string }
  asr: { baseUrl: string; apiKeyMasked: string; model: string }
}

/** 保存时传给后端的载荷，apiKey 传实际值（非掩码） */
export interface AiConfigSavePayload {
  rag?: { enabled: boolean; topK: number }
  llm?: { enabled: boolean; baseUrl?: string; apiKey?: string; model?: string; timeoutSeconds?: number }
  embedding?: { baseUrl?: string; apiKey?: string; model?: string; timeoutSeconds?: number }
  chroma?: { baseUrl?: string; collectionName?: string }
  asr?: { baseUrl?: string; apiKey?: string; model?: string }
}

export function useAiConfig() {
  const config = ref<AiConfig | null>(null)
  const loading = ref(false)

  async function fetch() {
    loading.value = true
    try {
      const res = await get<any>('/api/admin/ai-config')
      config.value = {
        rag: res.rag || { enabled: true, syncOnStartup: false, topK: 5 },
        llm: res.llm || { enabled: true, baseUrl: '', apiKeyMasked: '', model: '', timeoutSeconds: 60 },
        embedding: res.embedding || { baseUrl: '', apiKeyMasked: '', model: '', timeoutSeconds: 60 },
        chroma: res.chroma || { baseUrl: '', collectionName: '' },
        asr: res.asr || { baseUrl: '', apiKeyMasked: '', model: '' },
      }
    } finally {
      loading.value = false
    }
  }

  async function save(data: AiConfigSavePayload) {
    return post('/api/admin/ai-config/save', data as any)
  }

  return { config, loading, fetch, save }
}
