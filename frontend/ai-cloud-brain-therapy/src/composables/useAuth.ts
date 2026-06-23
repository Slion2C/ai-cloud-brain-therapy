import { ref } from 'vue'
import type { PatientInfo } from '@/types'
import { getPatientToken, savePatientSession, clearPatientSession, postJson, getJson, putJson } from '@/api/client'

const isLoggedIn = ref(Boolean(getPatientToken()))
const currentUser = ref<PatientInfo | null>(loadUser())

function loadUser(): PatientInfo | null {
  const raw = localStorage.getItem('patientInfo')
  if (!raw) return null
  try {
    const patient = JSON.parse(raw) as PatientInfo
    return { ...patient, avatar: patient.name?.slice(0, 1) || '患' }
  } catch { return null }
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

  async function sendCaptcha(phone: string) {
    const res = await postJson('/api/auth/captcha/send', { phone })
    return res.captchaToken as string
  }

  async function login(data: Record<string, any>) {
    const loginData = await postJson('/api/patient/login', data)
    savePatientSession(loginData)
    return loginData
  }

  async function register(data: {
    username: string
    password: string
    name: string
    phone: string
    gender?: string
    age?: number
    allergyHistory?: string
    pastHistory?: string
    currentMedication?: string
  }) {
    return postJson('/api/patient/register', data)
  }

  async function fetchPatientInfo() {
    const info = await getJson('/api/patient/info')
    if (info) {
      localStorage.setItem('patientInfo', JSON.stringify(info))
      refreshAuthState()
    }
    return info
  }

  async function updatePatientInfo(data: {
    name?: string
    gender?: string
    age?: number
    phone?: string
    allergyHistory?: string
    pastHistory?: string
    currentMedication?: string
  }) {
    const updated = await putJson('/api/patient/info', data)
    if (updated) {
      localStorage.setItem('patientInfo', JSON.stringify(updated))
      refreshAuthState()
    }
    return updated
  }

  async function getRememberedPassword() {
    const deviceId = localStorage.getItem('patientDeviceId') || createDeviceId()
    return getJson(`/api/patient/remember-password?deviceId=${encodeURIComponent(deviceId)}`)
  }

  async function fetchNotifications() {
    return getJson('/api/notifications')
  }

  async function markNotificationRead(notificationId: string | number) {
    return postJson(`/api/notifications/${encodeURIComponent(notificationId)}/read`)
  }

  return {
    isLoggedIn, currentUser, refreshAuthState, logout,
    sendCaptcha, login, register,
    fetchPatientInfo, updatePatientInfo,
    getRememberedPassword,
    fetchNotifications, markNotificationRead,
    getPatientToken,
  }
}

function createDeviceId(): string {
  const id = `web-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 8)}`
  localStorage.setItem('patientDeviceId', id)
  return id
}
