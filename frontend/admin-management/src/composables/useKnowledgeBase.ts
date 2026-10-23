import { ref } from 'vue'
import { get } from '@/api/client'

export function useDocuments() {
  const items = ref<any[]>([])
  async function fetch() { const r = await get<any>('/api/admin/rag-documents'); items.value = (Array.isArray(r.data) ? r.data : r.items) ?? [] }
  return { items, fetch }
}
