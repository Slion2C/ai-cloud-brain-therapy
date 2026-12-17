/**
 * Consumes the short lived development handoff created by the landing portal.
 * The shared http-core handles the fragment security and removal; this wrapper
 * applies the doctor session keys and role normalization.
 */
import { consumeLandingSessionHandoff as consumeSharedHandoff, normalizeDoctorRoleId } from '@cloud-brain/http-core'

export function consumeLandingSessionHandoff(): boolean {
  return consumeSharedHandoff({
    role: 'doctor',
    restoreHash: false,
    onSession: (payload, token) => {
      const requestedRole = normalizeDoctorRoleId(payload.roleId)
      localStorage.setItem('doctorToken', token)
      localStorage.setItem('doctorRoleId', requestedRole)
      // The landing portal intentionally transfers no profile/PHI. This minimal
      // record lets role guards and the shell resolve the destination safely.
      localStorage.setItem('doctorInfo', JSON.stringify({ roleId: requestedRole }))
    },
  })
}

