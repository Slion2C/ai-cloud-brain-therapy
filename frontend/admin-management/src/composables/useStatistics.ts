// ================================================================
// 统计相关 API 封装
// ================================================================

import { ref } from 'vue'
import { get } from '@/api/client'
import type {
  StatisticsOverview, DoctorRanking, DepartmentStats, PharmacyStats,
  InspectionStats, PrescriptionStats, DeviceStatistics,
} from '@/types'

function assertStatisticsResponse(res: any, fallbackMessage: string) {
  if (res?.code !== undefined && res.code !== 200) {
    throw new Error(res.code === 0 ? '无法连接统计服务，请检查后端服务后重试' : res.message || fallbackMessage)
  }
}

export function useStatistics() {
  const overview = ref<StatisticsOverview | null>(null)
  const loading = ref(false)

  async function fetchOverview() {
    loading.value = true
    try {
      const res = await get<any>('/api/admin/statistics/overview')
      assertStatisticsResponse(res, '统计概览加载失败')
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
    try {
      const r = await get<{ items: DoctorRanking[] }>('/api/admin/statistics/doctors')
      assertStatisticsResponse(r, '医生统计加载失败')
      // The client also flattens data.items; validate either wire shape before use.
      const rows: unknown = r.data?.items ?? r.items
      if (!Array.isArray(rows)) throw new Error('医生统计返回格式异常，请重试')
      items.value = rows
    }
    finally { loading.value = false }
  }

  return { items, loading, fetch }
}

export function useDepartmentStats() {
  const items = ref<DepartmentStats[]>([])
  async function fetch() {
    const r = await get<any>('/api/admin/statistics/departments')
    assertStatisticsResponse(r, '科室统计加载失败')
    items.value = r.data?.items ?? r.items ?? []
  }
  return { items, fetch }
}

export function usePharmacyStats() {
  const data = ref<PharmacyStats | null>(null)
  async function fetch() {
    const r = await get<any>('/api/admin/statistics/pharmacy')
    assertStatisticsResponse(r, '药房统计加载失败')
    data.value = r.data ?? null
  }
  return { data, fetch }
}

export function useInspectionStats() {
  const data = ref<InspectionStats | null>(null)
  async function fetch() {
    const r = await get<any>('/api/admin/statistics/inspection')
    assertStatisticsResponse(r, '检查检验统计加载失败')
    data.value = r.data ?? null
  }
  return { data, fetch }
}

export function usePrescriptionStats() {
  const data = ref<PrescriptionStats | null>(null)
  async function fetch() {
    const r = await get<any>('/api/admin/statistics/prescriptions')
    assertStatisticsResponse(r, '处方统计加载失败')
    data.value = r.data ?? null
  }
  return { data, fetch }
}

export function useDeviceStats() {
  const data = ref<DeviceStatistics | null>(null)
  async function fetch() {
    const r = await get<any>('/api/admin/statistics/devices')
    assertStatisticsResponse(r, '设备统计加载失败')
    data.value = r.data ?? null
  }
  return { data, fetch }
}
