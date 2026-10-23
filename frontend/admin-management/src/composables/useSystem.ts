import { ref } from 'vue'
import { get } from '@/api/client'

export function useAiPrompts() {
  const items = ref<any[]>([])

  async function fetch() {
    const res = await get<any>('/api/admin/ai-prompts')
    items.value = (Array.isArray(res.data) ? res.data : res.items) ?? []
  }

  return { items, fetch }
}

export function useDiseaseRules() {
  const items = ref<any[]>([])

  async function fetch() {
    const res = await get<any>('/api/admin/disease-rules')
    items.value = (Array.isArray(res.data) ? res.data : res.items) ?? []
  }

  return { items, fetch }
}

export function useIndicatorRules() {
  const items = ref<any[]>([])

  async function fetch() {
    const res = await get<any>('/api/admin/indicator-rules')
    items.value = (Array.isArray(res.data) ? res.data : res.items) ?? []
  }

  return { items, fetch }
}
