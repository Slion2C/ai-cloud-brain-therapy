import { ref } from 'vue'
import { get } from '@/api/client'

export interface ClinicalDoctor {
  doctorId: number
  departmentId: number
  departmentName: string
  name: string
  title: string
  specialty: string
  enabled: boolean
}

export function useDoctors() {
  const items = ref<ClinicalDoctor[]>([])
  const loading = ref(false)

  async function fetch() {
    loading.value = true
    try {
      const r = await get<any>('/api/admin/doctors')
      items.value = Array.isArray(r.data) ? r.data : (r.items ?? [])
    } finally {
      loading.value = false
    }
  }

  return { items, loading, fetch }
}
