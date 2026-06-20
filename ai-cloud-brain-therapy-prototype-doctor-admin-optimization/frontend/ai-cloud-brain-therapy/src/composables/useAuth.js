import { ref } from 'vue'
import { clearPatientSession, getPatientToken } from '@/api/client.js'

const isLoggedIn = ref(Boolean(getPatientToken()))
const currentUser = ref(loadUser())

function loadUser() {
  const raw = localStorage.getItem('patientInfo')
  if (!raw) return null
  try {
    const patient = JSON.parse(raw)
    return {
      ...patient,
      avatar: patient.name?.slice(0, 1) || '患'
    }
  } catch (error) {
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
    logout
  }
}
