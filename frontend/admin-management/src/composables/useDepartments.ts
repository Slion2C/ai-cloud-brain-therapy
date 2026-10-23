import { ref } from 'vue'
import { get, post } from '@/api/client'
import type { Department } from '@/types'

export function useDepartments() {
  const items = ref<Department[]>([])
  const loading = ref(false)

  async function fetch() {
    loading.value = true
    try {
      const res = await get<any>('/api/admin/departments')
      items.value = (Array.isArray(res.data) ? res.data : res.items) ?? []
    } finally {
      loading.value = false
    }
  }

  async function save(data: Partial<Department>) {
    return post('/api/admin/department/save', data)
  }

  async function toggleStatus(data: { departmentId: number; enabled: boolean }) {
    return post('/api/admin/department/status', data)
  }

  return { items, loading, fetch, save, toggleStatus }
}
