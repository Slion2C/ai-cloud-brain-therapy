// ================================================================
// 用户管理相关 API 封装
// ================================================================

import { ref } from 'vue'
import { get, post } from '@/api/client'
import type { AdminUser, AdminAccount, Doctor } from '@/types'

/** 患者管理（普通用户） */
export function useUsers() {
  const users = ref<AdminUser[]>([])
  const loading = ref(false)

  async function fetchUsers() {
    loading.value = true
    try {
      const res = await get<any>('/api/admin/users/patients')
      users.value = res.items ?? (Array.isArray(res.data) ? res.data : [])
    } finally {
      loading.value = false
    }
  }

  async function saveUser(data: Partial<AdminUser>) {
    return post('/api/admin/patient/save', data)
  }

  async function toggleUserStatus(data: { patientId: number; enabled: boolean }) {
    return post('/api/admin/patient/status', data)
  }

  return { users, loading, fetchUsers, saveUser, toggleUserStatus }
}

/** 管理员账号 */
export function useAdminAccounts() {
  const accounts = ref<AdminAccount[]>([])
  const loading = ref(false)

  async function fetchAccounts() {
    loading.value = true
    try {
      const res = await get<any>('/api/admin/users/admins')
      accounts.value = res.items ?? (Array.isArray(res.data) ? res.data : [])
    } finally {
      loading.value = false
    }
  }

  return { accounts, loading, fetchAccounts }
}

/** 医生账号管理 */
export function useDoctorAccounts() {
  const doctors = ref<Doctor[]>([])
  const loading = ref(false)

  async function fetchDoctors() {
    loading.value = true
    try {
      const res = await get<any>('/api/admin/users/doctors')
      doctors.value = res.items ?? (Array.isArray(res.data) ? res.data : [])
    } finally {
      loading.value = false
    }
  }

  async function saveDoctor(data: any) {
    return post('/api/admin/doctor-account/save', data)
  }

  async function toggleDoctorStatus(data: { doctorAccountId: number; enabled: boolean }) {
    return post('/api/admin/doctor-account/status', data)
  }

  return { doctors, loading, fetchDoctors, saveDoctor, toggleDoctorStatus }
}
