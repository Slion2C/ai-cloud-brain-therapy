import { ref } from 'vue'
import type { PatientInfo } from '@/types'
import { clearPatientSession, getPatientToken } from '@/api/client'

const isLoggedIn = ref(Boolean(getPatientToken()))
const currentUser = ref<PatientInfo | null>(loadUser())

function loadUser(): PatientInfo | null {
  const raw = localStorage.getItem('patientInfo')
  if (!raw) return null
  try {
    const patient = JSON.parse(raw) as PatientInfo
    return {
      ...patient,
      avatar: patient.name?.slice(0, 1) || '患',
    }
  } catch {
    return null
  }
}

function refreshAuthState() {
  isLoggedIn.value = Boolean(getPatientToken())
  currentUser.value = loadUser()
}

if (typeof window !== 'undefined') {
  window.addEventListener('patient-session-changed', refreshAuthState)
}

export function useAuth() {
  function logout() {
    clearPatientSession()
    refreshAuthState()
  }

  return {
    isLoggedIn,
    currentUser,
    refreshAuthState,
    logout,
  }
}
