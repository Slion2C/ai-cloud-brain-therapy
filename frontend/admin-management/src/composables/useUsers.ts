// ================================================================
// 用户管理相关 API 封装
// ================================================================

import { ref } from 'vue'
import { get, post, put } from '@/api/client'
import type { AdminUser, PatientDetail, PatientRegistration, PatientMedicalRecord, PatientExamOrder, PatientLabOrder, PatientPrescription, PatientStatistics, AdminAccount, Doctor } from '@/types'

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

/** 患者管理增强（多条件查询 + 详情 + 统计数据） */
export function usePatientManagement() {
  const patients = ref<AdminUser[]>([])
  const loading = ref(false)
  const statistics = ref<PatientStatistics>({
    totalPatients: 0, newThisMonth: 0, visitThisMonth: 0,
    maleCount: 0, femaleCount: 0, unknownGenderCount: 0,
  })

  async function fetchPatients(params?: {
    keyword?: string
    gender?: string
    ageMin?: number
    ageMax?: number
    status?: string
    startDate?: string
    endDate?: string
  }) {
    loading.value = true
    try {
      const query = params ? '?' + new URLSearchParams(
        Object.fromEntries(Object.entries(params).filter(([_, v]) => v !== undefined && v !== '' && v !== 'all').map(([k, v]) => [k, String(v)]))
      ).toString() : ''
      const res = await get<any>(`/api/admin/patients${query}`)
      patients.value = res.items ?? (Array.isArray(res.data) ? res.data : [])
    } finally {
      loading.value = false
    }
  }

  async function fetchPatientStatistics() {
    try {
      const res = await get<PatientStatistics>('/api/admin/patients/statistics')
      if (res.data) statistics.value = res.data
    } catch { /* ignore */ }
    return statistics.value
  }

  async function fetchPatientDetail(patientId: number) {
    const res = await get<PatientDetail>(`/api/admin/patients/${patientId}`)
    return res.data ?? null
  }

  async function fetchPatientRegistrations(patientId: number) {
    const res = await get<PatientRegistration>(`/api/admin/patients/${patientId}/registrations`)
    return (res.items as PatientRegistration[]) ?? (Array.isArray(res.data) ? res.data : [])
  }

  async function fetchPatientMedicalRecords(patientId: number) {
    const res = await get<PatientMedicalRecord>(`/api/admin/patients/${patientId}/medical-records`)
    return (res.items as PatientMedicalRecord[]) ?? (Array.isArray(res.data) ? res.data : [])
  }

  async function fetchPatientExamOrders(patientId: number) {
    const res = await get<PatientExamOrder>(`/api/admin/patients/${patientId}/exam-orders`)
    return (res.items as PatientExamOrder[]) ?? (Array.isArray(res.data) ? res.data : [])
  }

  async function fetchPatientLabOrders(patientId: number) {
    const res = await get<PatientLabOrder>(`/api/admin/patients/${patientId}/lab-orders`)
    return (res.items as PatientLabOrder[]) ?? (Array.isArray(res.data) ? res.data : [])
  }

  async function fetchPatientPrescriptions(patientId: number) {
    const res = await get<PatientPrescription>(`/api/admin/patients/${patientId}/prescriptions`)
    // API 返回 { items: PatientPrescription[] }
    const list = (res.items as PatientPrescription[]) ?? (Array.isArray(res.data) ? res.data : [])
    return list.map(p => ({
      ...p,
      items: p.items ?? [],
    }))
  }

  async function fetchPrescriptionDetail(prescriptionId: number) {
    const res = await get<PatientPrescription>(`/api/admin/prescriptions/${prescriptionId}/detail`)
    return res.data ?? null
  }

  async function updatePatient(patientId: number, data: Partial<PatientDetail>) {
    return put(`/api/admin/patients/${patientId}`, data)
  }

  async function togglePatientStatus(patientId: number, enabled: boolean) {
    return post('/api/admin/patient/status', { patientId, enabled })
  }

  return {
    patients, loading, statistics,
    fetchPatients, fetchPatientStatistics, fetchPatientDetail,
    fetchPatientRegistrations, fetchPatientMedicalRecords,
    fetchPatientExamOrders, fetchPatientLabOrders, fetchPatientPrescriptions,
    fetchPrescriptionDetail,
    updatePatient, togglePatientStatus,
  }
}

/** 管理员账号 */
export function useAdminAccounts() {
  const accounts = ref<AdminAccount[]>([])
  const loading = ref(false)

  async function fetchAccounts() {
    loading.value = true
    try {
      const res = await get<any>('/api/admin/admin-accounts')
      accounts.value = res.items ?? (Array.isArray(res.data) ? res.data : [])
    } finally {
      loading.value = false
    }
  }

  async function saveAccount(data: any) {
    return post('/api/admin/admin-accounts/save', data)
  }

  async function toggleAccountStatus(data: { adminAccountId: number; enabled: boolean }) {
    return post('/api/admin/admin-accounts/status', data)
  }

  return { accounts, loading, fetchAccounts, saveAccount, toggleAccountStatus }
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
