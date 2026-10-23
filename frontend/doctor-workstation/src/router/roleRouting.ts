import type { RoleId } from '@/types'

export const ROLE_HOME: Record<RoleId, string> = {
  doctor: '/workbench',
  exam: '/exam-workbench',
  lab: '/lab-workbench',
  pharmacy: '/pharmacy-workbench',
  student: '/training',
}

export function resolveLoginRedirect(roleId: string, requestedRedirect: string): string {
  // Non-outpatient roles must never inherit an outpatient page from the
  // previous session or from a stale login redirect query.
  if (roleId !== 'doctor') {
    return ROLE_HOME[roleId as RoleId] || '/profile'
  }
  return requestedRedirect || ROLE_HOME.doctor
}

export function resolveRoleGuardRedirect(roleId: string, requiredRoles?: RoleId[]): string | undefined {
  if (!requiredRoles?.length || requiredRoles.includes(roleId as RoleId)) {
    return undefined
  }
  return ROLE_HOME[roleId as RoleId] || '/profile'
}
