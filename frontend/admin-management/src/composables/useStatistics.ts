// ================================================================
// 统计相关 API 封装
// ================================================================

import { ref } from 'vue'
import { get } from '@/api/client'
import type {
  StatisticsOverview, DoctorRanking, DepartmentStats, PharmacyStats,
  InspectionStats, PrescriptionStats, DeviceStatistics,
} from '@/types'

export function useStatistics() {
  const overview = ref<StatisticsOverview | null>(null)
  const loading = ref(false)

  async function fetchOverview() {
    loading.value = true
    try {
      const res = await get<any>('/api/admin/statistics/overview')
      overview.value = res.data ?? null
    } finally { loading.value = false }
  }

  return { overview, loading, fetchOverview }
}

export function useDoctorRankings() {
  const items = ref<DoctorRanking[]>([])
  const loading = ref(false)

  async function fetch() {
    loading.value = true
    try { const r = await get<any>('/api/admin/statistics/doctors'); items.value = r.items ?? [] }
    finally { loading.value = false }
  }

  return { items, loading, fetch }
}

export function useDepartmentStats() {
  const items = ref<DepartmentStats[]>([])
  async function fetch() { const r = await get<any>('/api/admin/statistics/departments'); items.value = r.items ?? [] }
  return { items, fetch }
}

export function usePharmacyStats() {
  const data = ref<PharmacyStats | null>(null)
  async function fetch() { data.value = (await get<any>('/api/admin/statistics/pharmacy')).data ?? null }
  return { data, fetch }
}

export function useInspectionStats() {
  const data = ref<InspectionStats | null>(null)
  async function fetch() { data.value = (await get<any>('/api/admin/statistics/inspection')).data ?? null }
  return { data, fetch }
}

export function usePrescriptionStats() {
  const data = ref<PrescriptionStats | null>(null)
  async function fetch() { data.value = (await get<any>('/api/admin/statistics/prescriptions')).data ?? null }
  return { data, fetch }
}

export function useDeviceStats() {
  const data = ref<DeviceStatistics | null>(null)
  async function fetch() { data.value = (await get<any>('/api/admin/statistics/devices')).data ?? null }
  return { data, fetch }
}
