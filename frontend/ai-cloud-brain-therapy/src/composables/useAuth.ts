import { ref } from 'vue'
import type { PatientInfo } from '@/types'
import { getPatientToken, savePatientSession, clearPatientSession, postJson, apiRequest } from '@/api/client'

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

  async function getRememberedPassword() {
    const deviceId = localStorage.getItem('patientDeviceId') || createDeviceId()
    return apiRequest(`/api/patient/remember-password?deviceId=${encodeURIComponent(deviceId)}`, { method: 'GET' })
  }

  async function fetchNotifications() {
    return apiRequest('/api/notifications')
  }

  async function markNotificationRead(notificationId: string | number) {
    return apiRequest(`/api/notifications/${encodeURIComponent(notificationId)}/read`, { method: 'POST' })
  }

  return {
    isLoggedIn, currentUser, refreshAuthState, logout,
    sendCaptcha, login, getRememberedPassword,
    fetchNotifications, markNotificationRead,
    getPatientToken,
  }
}

function createDeviceId(): string {
  const id = `web-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 8)}`
  localStorage.setItem('patientDeviceId', id)
  return id
}
