const API_BASE_URL = (import.meta as any).env?.VITE_API_BASE_URL || 'http://localhost:8080'

export function getPatientToken(): string | null {
  return localStorage.getItem('patientToken')
}

export function savePatientSession(loginData: Record<string, any>): void {
  localStorage.setItem('patientToken', loginData.token)
  localStorage.setItem('patientInfo', JSON.stringify(loginData.patient))
  window.dispatchEvent(new Event('patient-session-changed'))
}

export function clearPatientSession(): void {
  localStorage.removeItem('patientToken')
  localStorage.removeItem('patientInfo')
  window.dispatchEvent(new Event('patient-session-changed'))
}

export async function apiRequest(path: string, options: Record<string, any> = {}): Promise<any> {
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    ...(options.headers || {}),
  }
  const token = getPatientToken()
  if (token) {
    headers.Authorization = `Bearer ${token}`
  }

  const response = await fetch(`${API_BASE_URL}${path}`, {
    ...options,
    headers,
  })

  let payload: any
  try {
    payload = await response.json()
  } catch {
    throw new Error('后端响应格式异常')
  }

  if (response.status === 401 || payload.code === 401) {
    clearPatientSession()
    if (window.location.pathname !== '/login') {
      window.location.href = '/login'
    }
    throw new Error(payload.message || '登录已失效，请重新登录')
  }

  if (!response.ok || payload.code !== 200) {
    throw new Error(payload.message || '请求失败')
  }

  return payload.data
}

export function postJson(path: string, body?: Record<string, any>): Promise<any> {
  return apiRequest(path, {
    method: 'POST',
    body: JSON.stringify(body),
  })
}

export function getJson(path: string): Promise<any> {
  return apiRequest(path, { method: 'GET' })
}

export function fetchNotifications(): Promise<any> {
  return apiRequest('/api/notifications')
}

export function markNotificationRead(notificationId: string | number): Promise<any> {
  return apiRequest(`/api/notifications/${encodeURIComponent(notificationId)}/read`, {
    method: 'POST',
  })
}
