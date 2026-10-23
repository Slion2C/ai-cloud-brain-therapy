import { ref } from 'vue'
import { get, post, put } from '@/api/client'
import { apiBaseUrl, useMock } from '@/config'

export interface TrainingOverview {
  casesByStatus: Record<string, number>
  casesByType: Record<string, number>
  draftsAwaitingPrivacy: number
  students: number
  enabledStudents: number
  attemptsStarted: number
  attemptsSubmitted: number
  submittedLast7Days: number
  activeInvites: number
}

export interface TrainingCase {
  id: number
  caseCode: string
  title: string
  caseType: 'EXAM_FINDINGS' | 'STAGED'
  category: string
  provenanceType: string | null
  status: 'DRAFT' | 'PUBLISHED' | 'RETIRED'
  createdBy: number
  createdByName: string | null
  publishedAt: string | null
  privacyConfirmedBy: number | null
  privacyConfirmedByName: string | null
  privacyConfirmedAt: string | null
  startedCount: number
  submittedCount: number
  updatedAt: string | null
}

export interface TrainingInvite {
  id: number
  label: string
  maxUses: number
  usedCount: number
  expiresAt: string
  enabled: boolean
  createdAt: string
  /** 只在新建时返回一次 */
  code: string | null
  creatorType: 'DOCTOR' | 'ADMIN'
}

export interface StudentAccount {
  doctorAccountId: number
  username: string
  enabled: boolean
  createdAt: string | null
  trainingInviteId: number | null
  inviteLabel: string | null
  startedCount: number
  submittedCount: number
}

const BASE = '/api/admin/training'

function unwrap<T>(res: any): T {
  return (res.data ?? res) as T
}

function listOf<T>(res: any): T[] {
  return res.items ?? (Array.isArray(res.data) ? res.data : [])
}

export function useTrainingOverview() {
  const overview = ref<TrainingOverview | null>(null)
  const loading = ref(false)
  async function fetchOverview() {
    loading.value = true
    try { overview.value = unwrap<TrainingOverview>(await get(`${BASE}/overview`)) } finally { loading.value = false }
  }
  return { overview, loading, fetchOverview }
}

export function useTrainingCases() {
  const cases = ref<TrainingCase[]>([])
  const loading = ref(false)
  async function fetchCases() {
    loading.value = true
    try { cases.value = listOf<TrainingCase>(await get(`${BASE}/cases`)) } finally { loading.value = false }
  }
  async function retireCase(id: number, reason: string) {
    return unwrap<TrainingCase>(await post(`${BASE}/cases/${id}/retire`, { reason }))
  }
  return { cases, loading, fetchCases, retireCase }
}

export function useTrainingInvites() {
  const invites = ref<TrainingInvite[]>([])
  const loading = ref(false)
  async function fetchInvites() {
    loading.value = true
    try { invites.value = listOf<TrainingInvite>(await get(`${BASE}/invites`)) } finally { loading.value = false }
  }
  async function createInvite(data: { label: string; maxUses: number; expiresAt: string }) {
    return unwrap<TrainingInvite>(await post(`${BASE}/invites`, data))
  }
  async function updateInvite(id: number, data: { label?: string; maxUses?: number; expiresAt?: string; enabled?: boolean }) {
    return unwrap<TrainingInvite>(await put(`${BASE}/invites/${id}`, data))
  }
  return { invites, loading, fetchInvites, createInvite, updateInvite }
}

export function useTrainingStudents() {
  const students = ref<StudentAccount[]>([])
  const loading = ref(false)
  async function fetchStudents() {
    loading.value = true
    try { students.value = listOf<StudentAccount>(await get(`${BASE}/students`)) } finally { loading.value = false }
  }
  // 专用接口会先确认目标是学生账号，不能借此停用医生
  async function toggleStudentStatus(doctorAccountId: number, enabled: boolean) {
    return post(`${BASE}/students/${doctorAccountId}/status`, { enabled })
  }
  return { students, loading, fetchStudents, toggleStudentStatus }
}

/** CSV 是文件流，不走 JSON 客户端。 */
export async function downloadTrainingCsv() {
  if (useMock) throw new Error('导出研究数据需要连接真实后端')
  const token = localStorage.getItem('adminToken')
  const response = await fetch(`${apiBaseUrl}${BASE}/export.csv`, { headers: token ? { Authorization: `Bearer ${token}` } : {} })
  if (!response.ok) throw new Error(response.status === 403 ? '当前角色无权导出' : '导出失败')
  const url = URL.createObjectURL(await response.blob())
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = `training-export-${new Date().toISOString().slice(0, 10)}.csv`
  anchor.click()
  URL.revokeObjectURL(url)
}
