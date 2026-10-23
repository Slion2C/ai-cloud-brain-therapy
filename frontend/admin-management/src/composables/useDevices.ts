import { ref } from 'vue'
import { get, post } from '@/api/client'
import type { DeviceCategory, Device, DeviceGroup, DeviceMaintenanceRecord, DeviceUsageRecord } from '@/types'

function responseItems<T>(response: any): T[] {
  if (Array.isArray(response?.data)) return response.data
  if (Array.isArray(response?.items)) return response.items
  if (Array.isArray(response?.data?.items)) return response.data.items
  return []
}

export function useDeviceCategories() {
  const items = ref<DeviceCategory[]>([])
  const loading = ref(false)

  async function fetch() {
    loading.value = true
    try {
      const res = await get<any>('/api/admin/devices/categories')
      items.value = responseItems<DeviceCategory>(res)
    } finally { loading.value = false }
  }

  async function save(data: any) {
    return post('/api/admin/devices/category/save', data)
  }

  async function toggleStatus(data: { categoryId: number; enabled: boolean }) {
    return post('/api/admin/devices/category/status', data)
  }

  return { items, loading, fetch, save, toggleStatus }
}

export function useDevices() {
  const items = ref<Device[]>([])
  const loading = ref(false)

  async function fetch(params?: { keyword?: string; categoryId?: number; departmentId?: number | string; status?: string; groupCode?: string; page?: number; pageSize?: number }) {
    loading.value = true
    try {
      const query = new URLSearchParams()
      if (params?.keyword) query.set('keyword', params.keyword)
      if (params?.categoryId) query.set('categoryId', String(params.categoryId))
      if (params?.departmentId) query.set('departmentId', String(params.departmentId))
      if (params?.status) query.set('status', params.status)
      if (params?.groupCode) query.set('groupCode', params.groupCode)
      if (params?.page) query.set('page', String(params.page))
      if (params?.pageSize) query.set('pageSize', String(params.pageSize))
      const qs = query.toString()
      const res = await get<any>('/api/admin/devices' + (qs ? '?' + qs : ''))
      items.value = responseItems<Device>(res)
    } finally { loading.value = false }
  }

  async function save(data: any) {
    return post('/api/admin/devices/save', data)
  }

  async function changeStatus(data: { deviceId: number; status: string }) {
    return post('/api/admin/devices/status', data)
  }

  return { items, loading, fetch, save, changeStatus }
}

export function useDeviceGroups() {
  const items = ref<DeviceGroup[]>([])
  const loading = ref(false)
  async function fetch(kind?: 'EXAM' | 'LAB') {
    loading.value = true
    try {
      const suffix = kind ? `?kind=${kind}` : ''
      const res = await get<any>(`/api/admin/devices/groups${suffix}`)
      items.value = responseItems<DeviceGroup>(res)
    } finally { loading.value = false }
  }
  return { items, loading, fetch }
}

export function useDeviceMaintenance() {
  const items = ref<DeviceMaintenanceRecord[]>([])

  async function fetch(params?: { deviceId?: number; page?: number; pageSize?: number }) {
    const query = new URLSearchParams()
    if (params?.deviceId) query.set('deviceId', String(params.deviceId))
    if (params?.page) query.set('page', String(params.page))
    if (params?.pageSize) query.set('pageSize', String(params.pageSize))
    const suffix = query.toString() ? `?${query}` : ''
    const res = await get<any>('/api/admin/devices/maintenance/list' + suffix)
    items.value = responseItems<DeviceMaintenanceRecord>(res)
  }

  async function save(data: any) {
    return post('/api/admin/devices/maintenance/save', data)
  }

  return { items, fetch, save }
}

export function useDeviceUsage() {
  const items = ref<DeviceUsageRecord[]>([])
  const total = ref(0)
  const loading = ref(false)
  const error = ref('')
  let requestVersion = 0

  async function fetch(params?: { deviceId?: number; patientName?: string; startDate?: string; endDate?: string; page?: number; pageSize?: number }) {
    const version = ++requestVersion
    loading.value = true
    error.value = ''
    try {
      const query = new URLSearchParams()
      Object.entries(params || {}).forEach(([key, value]) => { if (value !== undefined && value !== '') query.set(key, String(value)) })
      const res = await get<any>('/api/admin/devices/usage-records' + (query.size ? '?' + query : ''))
      if (res.code !== undefined && res.code !== 200) throw new Error(res.message || '设备使用记录加载失败')
      if (version !== requestVersion) return
      items.value = (Array.isArray(res.data) ? res.data : res.data?.items ?? res.items) ?? []
      total.value = res.data?.total ?? res.total ?? items.value.length
    } catch (e: any) {
      if (version !== requestVersion) return
      items.value = []
      total.value = 0
      error.value = e.message || '设备使用记录加载失败，请重试'
    } finally { if (version === requestVersion) loading.value = false }
  }

  return { items, total, loading, error, fetch }
}
