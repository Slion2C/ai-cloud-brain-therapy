import { ref } from 'vue'
import { get, post } from '@/api/client'
import type { Schedule } from '@/types'

export function useSchedules() {
  const items = ref<Schedule[]>([])
  const loading = ref(false)

  async function fetch() {
    loading.value = true
    try { const r = await get<any>('/api/admin/schedules'); items.value = (Array.isArray(r.data) ? r.data : r.items) ?? [] }
    finally { loading.value = false }
  }

  async function save(data: Partial<Schedule>) { return post('/api/admin/schedule/save', data) }
  async function remove(scheduleId: number) { return post('/api/admin/schedule/delete', { scheduleId }) }
  async function toggleStatus(data: { scheduleId: number; enabled: boolean }) { return post('/api/admin/schedule/status', data) }

  return { items, loading, fetch, save, remove, toggleStatus }
}
