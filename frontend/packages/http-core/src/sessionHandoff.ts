import type { DoctorRoleId, LandingRole, SessionHandoffPayload } from './types'

export const DOCTOR_ROLES: ReadonlySet<DoctorRoleId> = new Set<DoctorRoleId>([
  'doctor',
  'exam',
  'lab',
  'pharmacy',
  'student',
])

const LANDING_HANDOFF_KEY = 'landing_handoff'

export interface ConsumeHandoffOptions {
  role: LandingRole
  restoreHash?: boolean
  onSession: (payload: SessionHandoffPayload, token: string) => void
}

function clearHandoffFragment(restoreHash = ''): void {
  if (typeof window === 'undefined') return
  const safeHash = restoreHash ? `#${restoreHash.replace(/^#/, '')}` : ''
  window.history.replaceState(
    window.history.state,
    document.title,
    `${window.location.pathname}${window.location.search}${safeHash}`,
  )
}

/**
 * Consume the one-time dev handoff from a landing-page URL fragment and remove
 * the token from browser history before the app mounts.
 */
export function consumeLandingSessionHandoff(options: ConsumeHandoffOptions): boolean {
  if (typeof window === 'undefined' || !window.location.hash) return false

  const encoded = new URLSearchParams(window.location.hash.slice(1)).get(LANDING_HANDOFF_KEY)
  if (!encoded) return false

  let payload: SessionHandoffPayload
  try {
    const parsed: unknown = JSON.parse(encoded)
    payload = parsed && typeof parsed === 'object' ? parsed as SessionHandoffPayload : {}
  } catch {
    clearHandoffFragment()
    return false
  }

  const token = typeof payload.token === 'string' ? payload.token.trim() : ''
  if (payload.role !== options.role || !token) {
    clearHandoffFragment()
    return false
  }

  options.onSession(payload, token)
  const restoreHash = options.restoreHash && typeof payload.hash === 'string' ? payload.hash : ''
  clearHandoffFragment(restoreHash)
  return true
}

export interface LocalHandoffOptions {
  role: LandingRole
  token: string | null
  roleId?: string | null
}

/**
 * Bridge sessions only between loopback origins where localStorage is isolated
 * by port. Non-loopback and same-origin targets are returned unchanged.
 */
export function addLocalSessionHandoff(target: string, options: LocalHandoffOptions): string {
  if (!options.token) return target
  let url: URL
  try {
    url = new URL(target, window.location.origin)
  } catch {
    return target
  }
  const loopback = ['localhost', '127.0.0.1', '[::1]'].includes(url.hostname)
  if (!loopback || url.origin === window.location.origin) return target
  const payload: SessionHandoffPayload = {
    role: options.role,
    token: options.token,
    roleId: options.role === 'doctor' ? options.roleId : undefined,
    hash: url.hash.replace(/^#/, ''),
  }
  url.hash = `${LANDING_HANDOFF_KEY}=${encodeURIComponent(JSON.stringify(payload))}`
  return url.toString()
}

export function normalizeDoctorRoleId(value: unknown): DoctorRoleId {
  return typeof value === 'string' && DOCTOR_ROLES.has(value as DoctorRoleId)
    ? value as DoctorRoleId
    : 'doctor'
}
