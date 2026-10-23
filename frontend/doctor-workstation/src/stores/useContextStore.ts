import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import type { RoleId, RoleDefinition } from '@/types'

export const ROLES: RoleDefinition[] = [
  { id: 'doctor', label: '门诊医生' },
  { id: 'exam', label: '检查医生' },
  { id: 'lab', label: '检验医生' },
  { id: 'pharmacy', label: '药房管理员' },
  { id: 'student', label: '学生' },
]

export const ROLE_LABEL_MAP: Record<RoleId, string> = {
  doctor: '门诊医生',
  exam: '检查医生',
  lab: '检验医生',
  pharmacy: '药房管理员',
  student: '学生',
}

export const ROLE_SHORT_LABEL: Record<string, string> = {
  doctor: '门诊',
  exam: '检查',
  lab: '检验',
  pharmacy: '药房',
  student: '实训',
}

export const useContextStore = defineStore('context', () => {
  // ─── State ───
  const currentRole = ref<RoleId>(
    (localStorage.getItem('doctorRoleId') as RoleId) || 'doctor'
  )

  // ─── Getters ───
  const roleLabel = computed(() => {
    const role = ROLES.find(item => item.id === currentRole.value)
    return role ? role.label : '门诊医生'
  })

  // ─── Actions ───
  function setRole(roleId: RoleId) {
    if (ROLES.find(role => role.id === roleId)) {
      currentRole.value = roleId
      localStorage.setItem('doctorRoleId', roleId)
    }
  }

  function isRole(roleId: RoleId): boolean {
    return currentRole.value === roleId
  }

  function isOneOf(...roleIds: RoleId[]): boolean {
    return roleIds.includes(currentRole.value)
  }

  return {
    currentRole,
    roleLabel,
    setRole,
    isRole,
    isOneOf,
  }
})
