import { ref } from 'vue'
import { get } from '@/api/client'
import type { ExamItem, LabItem } from '@/types'

export function useExamItems() {
  const items = ref<ExamItem[]>([])
  async function fetch() { const r = await get<any>('/api/admin/exam-items'); items.value = (Array.isArray(r.data) ? r.data : r.items) ?? [] }
  return { items, fetch }
}

export function useLabItems() {
  const items = ref<LabItem[]>([])
  async function fetch() { const r = await get<any>('/api/admin/lab-items'); items.value = (Array.isArray(r.data) ? r.data : r.items) ?? [] }
  return { items, fetch }
}
