import type { PatientInfo, LoginResponse, NotificationListResponse, MarkNotificationReadResponse } from '@/types'
import { getPatientToken, savePatientSession, clearPatientSession, postJson, getJson, apiRequest } from '@/api/client'
import { useAppStore } from '@/stores/useAppStore'

export function useAuth() {
  const appStore = useAppStore()

  function normalizePatientInfo(value: any): PatientInfo {
    return { ...value, id: value?.id ?? value?.patientId }
  }

  function logout() {
    clearPatientSession()
    appStore.setUser(null)
  }

  async function sendCaptcha(phone: string) {
    const res = await postJson('/api/auth/captcha/send', { phone })
    return res.captchaToken as string
  }

  async function login(data: Record<string, any>): Promise<LoginResponse> {
    const loginData = await postJson('/api/patient/login', data)
    loginData.patient = normalizePatientInfo(loginData.patient)
    savePatientSession(loginData)
    appStore.setUser(loginData.patient)
    return loginData
  }

  async function register(data: Record<string, any>) {
    return postJson('/api/patient/register', data)
  }

  async function getPatientInfo(): Promise<PatientInfo> {
    return normalizePatientInfo(await getJson('/api/patient/info'))
  }

  async function updatePatientInfo(data: Partial<PatientInfo>) {
    return normalizePatientInfo(await apiRequest('/api/patient/info', { method: 'PUT', body: JSON.stringify(data) }))
  }

  async function fetchNotifications(): Promise<NotificationListResponse> {
    return getJson('/api/notifications')
  }

  async function markNotificationRead(notificationId: string | number): Promise<MarkNotificationReadResponse> {
    return apiRequest(`/api/notifications/${encodeURIComponent(notificationId)}/read`, { method: 'POST' })
  }

  async function acknowledgeNotification(notificationId: string | number) {
    return apiRequest(`/api/notifications/${encodeURIComponent(notificationId)}/ack`, { method: 'POST' })
  }

  return {
    logout,
    sendCaptcha, login, register,
    getPatientInfo, updatePatientInfo,
    fetchNotifications, markNotificationRead, acknowledgeNotification,
    getPatientToken,
  }
}
