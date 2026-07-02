import { config } from '@/config'
import { getMockHandler } from './mockHandlers'

const API_BASE_URL = config.apiBaseUrl

// ===== Token / Session 管理 =====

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

// ===== 请求核心（含 Mock 拦截器） =====

export async function apiRequest(path: string, options: Record<string, any> = {}): Promise<any> {
  const method = (options.method || 'GET').toUpperCase()

  // Mock 模式：查找处理器并返回 Mock 数据
  if (config.useMock) {
    const queryParams: Record<string, string> = {}
    const qIdx = path.indexOf('?')
    if (qIdx >= 0) {
      const searchParams = new URLSearchParams(path.slice(qIdx))
      searchParams.forEach((v, k) => { queryParams[k] = v })
      path = path.slice(0, qIdx)  // 去掉 query 再查找 handler
    }
    const handler = getMockHandler(method, path)
    if (handler) {
      const body = options.body ? JSON.parse(options.body) : undefined
      const mockResult = await handler(body || queryParams)
      return mockResult.data
    }
    // 无匹配 handler 时返回空数据，避免连接不上后端导致页面崩溃
    console.warn(`[Mock] 未注册处理器: ${method} ${path}，返回空数据`)
    return null
  }

  // 真实 HTTP 请求
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    ...(options.headers || {}),
  }
  const token = getPatientToken()
  if (token) headers.Authorization = `Bearer ${token}`

  const response = await fetch(`${API_BASE_URL}${path}`, { ...options, headers })

  // 先检查 HTTP 401，确保即使 body 非 JSON 也能跳转
  if (response.status === 401) {
    clearPatientSession()
    if (window.location.pathname !== '/login') window.location.href = '/login'
    throw new Error('登录已过期，请重新登录')
  }

  let payload: any
  try { payload = await response.json() }
  catch { throw new Error('后端响应格式异常') }

  // 再检查 body 中的 code === 401（后端可能返回 HTTP 200 + JSON 内 401）
  if (payload.code === 401) {
    clearPatientSession()
    if (window.location.pathname !== '/login') window.location.href = '/login'
    throw new Error(payload.message || '请先登录')
  }

  if (!response.ok || payload.code !== 200) {
    throw new Error(payload.message || '请求失败')
  }

  return payload.data
}

// ===== 便捷方法 =====

export function postJson(path: string, body?: Record<string, any>): Promise<any> {
  return apiRequest(path, { method: 'POST', body: JSON.stringify(body) })
}

export function getJson(path: string): Promise<any> {
  return apiRequest(path, { method: 'GET' })
}

export function fetchNotifications(): Promise<any> {
  return apiRequest('/api/notifications')
}

export function markNotificationRead(notificationId: string | number): Promise<any> {
  return apiRequest(`/api/notifications/${encodeURIComponent(notificationId)}/read`, { method: 'POST' })
}
