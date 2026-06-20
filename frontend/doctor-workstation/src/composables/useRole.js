import { ref, computed } from 'vue'

export const ROLES = [
  { id: 'doctor', label: '门诊医生' },
  { id: 'exam', label: '检查医生' },
  { id: 'lab', label: '检验医生' },
  { id: 'pharmacy', label: '药房管理员' },
]

const currentRole = ref(localStorage.getItem('doctorRoleId') || 'doctor')

export function setRole(roleId) {
  if (ROLES.find(role => role.id === roleId)) {
    currentRole.value = roleId
    localStorage.setItem('doctorRoleId', roleId)
  }
}

export function useRole() {
  const roleLabel = computed(() => {
    const role = ROLES.find(item => item.id === currentRole.value)
    return role ? role.label : '门诊医生'
  })

  const isRole = roleId => currentRole.value === roleId
  const isOneOf = (...roleIds) => roleIds.includes(currentRole.value)

  return {
    currentRole,
    ROLES,
    setRole,
    roleLabel,
    isRole,
    isOneOf,
  }
}
