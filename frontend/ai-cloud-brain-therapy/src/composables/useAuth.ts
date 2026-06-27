import { ref } from 'vue'
import type { PatientInfo, LoginResponse, NotificationListResponse, MarkNotificationReadResponse } from '@/types'
import { getPatientToken, savePatientSession, clearPatientSession, postJson, getJson, apiRequest } from '@/api/client'

const isLoggedIn = ref(Boolean(getPatientToken()))
const currentUser = ref<PatientInfo | null>(loadUser())

function loadUser(): PatientInfo | null {
  const raw = localStorage.getItem('patientInfo')
  if (!raw) return null
  try {
    const patient = JSON.parse(raw) as PatientInfo
    return patient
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

  async function login(data: Record<string, any>): Promise<LoginResponse> {
    const loginData = await postJson('/api/patient/login', data)
    savePatientSession(loginData)
    return loginData
  }

  async function register(data: Record<string, any>) {
    return postJson('/api/patient/register', data)
  }

  async function getPatientInfo(): Promise<PatientInfo> {
    return getJson('/api/patient/info')
  }

  async function updatePatientInfo(data: Partial<PatientInfo>) {
    return apiRequest('/api/patient/info', { method: 'PUT', body: JSON.stringify(data) })
  }

  async function fetchNotifications(): Promise<NotificationListResponse> {
    return getJson('/api/notifications')
  }

  async function markNotificationRead(notificationId: string | number): Promise<MarkNotificationReadResponse> {
    return apiRequest(`/api/notifications/${encodeURIComponent(notificationId)}/read`, { method: 'POST' })
  }

  return {
    isLoggedIn, currentUser, refreshAuthState, logout,
    sendCaptcha, login, register,
    getPatientInfo, updatePatientInfo,
    fetchNotifications, markNotificationRead,
    getPatientToken,
  }
}
