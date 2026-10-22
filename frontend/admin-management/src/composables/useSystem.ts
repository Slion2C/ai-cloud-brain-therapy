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

function ruleRows(res: { data?: unknown; items?: unknown } | undefined): any[] {
  if (!res) return []
  if (Array.isArray(res.data)) return res.data
  if (Array.isArray(res.items)) return res.items
  return []
}

export function useIndicatorRules() {
  const items = ref<any[]>([])

  async function fetch() {
    // The service treats an empty resultType as a filter, so an untyped list comes back empty.
    const [lab, exam] = await Promise.all([
      get<any>('/api/admin/indicator-rules?resultType=LAB'),
      get<any>('/api/admin/indicator-rules?resultType=EXAM'),
    ])
    const seen = new Set<number>()
    items.value = [...ruleRows(lab), ...ruleRows(exam)].filter(row => {
      const id = Number(row?.id)
      if (!Number.isFinite(id) || seen.has(id)) return false
      seen.add(id)
      return true
    })
  }

  return { items, fetch }
}
