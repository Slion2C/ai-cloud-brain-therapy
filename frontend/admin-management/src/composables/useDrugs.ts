import { ref } from 'vue'
import { get, post } from '@/api/client'
import type { Drug } from '@/types'

export function useDrugs() {
  const items = ref<Drug[]>([])
  async function fetch() { const r = await get<any>('/api/admin/drugs'); items.value = r.items ?? [] }
  async function save(data: Partial<Drug>) { return post('/api/admin/drug/save', data) }
  return { items, fetch, save }
}
