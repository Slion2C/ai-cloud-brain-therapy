/**
 * Consumes the short lived development handoff created by the landing portal.
 *
 * The landing page and the workstation are served from different ports, so
 * their localStorage buckets are isolated. The handoff puts the already
 * authenticated token in the URL fragment (which is not sent to the server).
 * It is consumed before the router starts its auth guard and removed from the
 * address bar immediately afterwards.
 */

const LANDING_HANDOFF_KEY = 'landing_handoff'
const DOCTOR_ROLES = new Set(['doctor', 'exam', 'lab', 'pharmacy', 'student'])

type HandoffPayload = {
  role?: unknown
  token?: unknown
  roleId?: unknown
}

function clearHandoffFragment(): void {
  // Keep the path and query (which select the destination page), while making
  // sure the token cannot remain visible in browser history or be copied.
  const cleanUrl = `${window.location.pathname}${window.location.search}`
  window.history.replaceState(window.history.state, document.title, cleanUrl)
}

/**
 * Import a doctor session from a landing-page URL fragment.
 *
 * Returns true only when a valid doctor handoff was imported. Invalid or
 * already-consumed handoffs are still removed from the URL and ignored.
 */
export function consumeLandingSessionHandoff(): boolean {
  if (typeof window === 'undefined' || !window.location.hash) return false

  const encoded = new URLSearchParams(window.location.hash.slice(1)).get(LANDING_HANDOFF_KEY)
  if (!encoded) return false

  let payload: HandoffPayload
  try {
    const parsed: unknown = JSON.parse(encoded)
    payload = parsed && typeof parsed === 'object' ? parsed as HandoffPayload : {}
  } catch {
    clearHandoffFragment()
    return false
  }

  const token = typeof payload.token === 'string' ? payload.token.trim() : ''
  const role = payload.role === 'doctor'
  const requestedRole = typeof payload.roleId === 'string' && DOCTOR_ROLES.has(payload.roleId)
    ? payload.roleId
    : 'doctor'

  if (!role || !token) {
    clearHandoffFragment()
    return false
  }

  localStorage.setItem('doctorToken', token)
  localStorage.setItem('doctorRoleId', requestedRole)
  // The landing portal intentionally transfers no profile/PHI. This minimal
  // record lets role guards and the shell resolve the destination safely.
  localStorage.setItem('doctorInfo', JSON.stringify({ roleId: requestedRole }))
  clearHandoffFragment()
  return true
}

