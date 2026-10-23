import { computed } from 'vue'
import { useContextStore, ROLES } from '@/stores/useContextStore'
import type { RoleId } from '@/types'

// Re-export constants so existing import paths still work
export { ROLES }

// Module-level named export for useDoctorAuth.ts backward compatibility
export function setRole(roleId: RoleId): void {
  useContextStore().setRole(roleId)
}

export function useRole() {
  const contextStore = useContextStore()

  const currentRole = computed(() => contextStore.currentRole)
  const roleLabel = computed(() => contextStore.roleLabel)
  const isRole = (roleId: RoleId): boolean => contextStore.isRole(roleId)
  const isOneOf = (...roleIds: RoleId[]): boolean => contextStore.isOneOf(...roleIds)

  return {
    currentRole,
    ROLES,
    roleLabel,
    setRole: contextStore.setRole,
    isRole,
    isOneOf,
  }
}
