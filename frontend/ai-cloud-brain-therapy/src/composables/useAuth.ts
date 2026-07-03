import type { PatientInfo, LoginResponse, NotificationListResponse, MarkNotificationReadResponse } from '@/types'
import { getPatientToken, savePatientSession, clearPatientSession, postJson, getJson, apiRequest } from '@/api/client'
import { useAppStore } from '@/stores/useAppStore'

export function useAuth() {
  const appStore = useAppStore()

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
    savePatientSession(loginData)
    appStore.setUser(loginData.patient)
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
    logout,
    sendCaptcha, login, register,
    getPatientInfo, updatePatientInfo,
    fetchNotifications, markNotificationRead,
    getPatientToken,
  }
}
