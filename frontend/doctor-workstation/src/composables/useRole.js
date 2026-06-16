import { ref, computed } from 'vue'

const ROLES = [
  { id: 'doctor', label: '门诊医生' },
  { id: 'lab', label: '检验医生' },
  { id: 'imaging', label: '影像医生' },
  { id: 'pharmacy', label: '药房管理员' },
]

const currentRole = ref('doctor')

export function useRole() {
  function setRole(roleId) {
    if (ROLES.find(r => r.id === roleId)) {
      currentRole.value = roleId
    }
  }

  const roleLabel = computed(() => {
    const r = ROLES.find(r => r.id === currentRole.value)
    return r ? r.label : '门诊医生'
  })

  const isRole = (roleId) => currentRole.value === roleId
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
