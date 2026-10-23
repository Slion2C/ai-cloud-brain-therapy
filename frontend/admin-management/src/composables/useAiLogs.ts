import { ref } from 'vue'
import { get } from '@/api/client'
import type { AiLog } from '@/types'

export function useAiLogs() {
  const items = ref<AiLog[]>([])
  async function fetch() { const r = await get<any>('/api/admin/ai-logs'); items.value = (Array.isArray(r.data) ? r.data : r.items) ?? [] }
  return { items, fetch }
}
