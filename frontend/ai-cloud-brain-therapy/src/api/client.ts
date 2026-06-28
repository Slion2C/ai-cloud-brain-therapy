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

  let payload: any
  try { payload = await response.json() }
  catch { throw new Error('后端响应格式异常') }

  if (response.status === 401 || payload.code === 401) {
    // 401 仅当是认证相关接口时清除 session 跳登录
    // 业务接口的 401 可能因后端尚未实现，交由调用方 .catch() 处理
    const isAuthEndpoint = ['/login', '/register', '/info', '/captcha'].some(p => path.includes(p))
    if (isAuthEndpoint) {
      clearPatientSession()
      if (window.location.pathname !== '/login') window.location.href = '/login'
    }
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
