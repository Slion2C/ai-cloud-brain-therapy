// ================================================================
// Token / Session 管理
// ================================================================

export function getAdminToken(): string | null {
  return localStorage.getItem('adminToken')
}

export function saveAdminSession(loginData: Record<string, any>): void {
  localStorage.setItem('adminToken', loginData.token)
  const userInfo = loginData.userInfo || {}
  localStorage.setItem('adminInfo', JSON.stringify({
    ...(loginData.admin || {}),
    accountId: userInfo.accountId ?? loginData.admin?.adminAccountId,
    username: userInfo.username || loginData.admin?.username,
    displayName: userInfo.displayName || loginData.admin?.name,
    roleId: userInfo.roleId || loginData.admin?.roleId,
    roleCodes: userInfo.roleCodes || [],
    permissions: userInfo.permissions || [],
    menus: userInfo.menus || [],
  }))
}

export function clearAdminSession(): void {
  localStorage.removeItem('adminToken')
  localStorage.removeItem('adminInfo')
  localStorage.removeItem('adminUserInfo')
}

export function getAdminInfo(): Record<string, any> {
  try { return JSON.parse(localStorage.getItem('adminInfo') || '{}') } catch { return {} }
}

// ================================================================
// API 请求核心（含 mock 拦截器）
// ================================================================

import { useMock, apiBaseUrl, requestTimeout } from '@/config'
import { createApiClient, redactSensitiveText } from '@cloud-brain/http-core'
import { getMockHandler } from './mockHandlers'

const apiClient = createApiClient({
  baseUrl: apiBaseUrl,
  getToken: getAdminToken,
  timeoutMs: requestTimeout,
  retryDelaysMs: [200, 400, 800],
  retryableStatuses: [502, 503, 504],
})

// 应用部署在子路径下（如 /doctor/），跳转登录页需带上 base
const LOGIN_PATH = `${import.meta.env.BASE_URL.replace(/\/$/, '')}/login`
function redirectToLogin(): void {
  if (window.location.pathname !== LOGIN_PATH) window.location.href = LOGIN_PATH
}


interface ApiResponse<T> {
  code?: number
  message?: string
  data?: T
  total?: number
  items?: T[]
  [key: string]: any
}

/** API 业务异常：携带后端返回的 code / message，会让 Promise reject */
class ApiError extends Error {
  code: number
  constructor(message: string, code: number) {
    super(message)
    this.name = 'ApiError'
    this.code = code
  }
}

let requestId = 0

/**
 * 核心请求函数
 * - useMock=true 时拦截到 mockHandlers
 * - useMock=false 时发起真实 HTTP 请求
 * - code !== 200 且不是 401 时，Promise reject(ApiError)，携带后端 message
 */
export async function apiRequest<T = any>(
  method: string,
  path: string,
  body?: Record<string, any> | FormData,
  timeoutMs = requestTimeout,
): Promise<ApiResponse<T>> {
  const id = ++requestId
  const ts = new Date().toLocaleTimeString()

  if (useMock) {
    if (body instanceof FormData) throw new Error('知识文档上传需要连接真实后端')
    const handler = getMockHandler(method, path)

    if (!handler) {
      console.warn(`[Mock] ⚠️ ${method} ${path.split('?')[0]} — no handler`)
      return { code: 404, message: redactSensitiveText(`Mock handler not found: ${method} ${path.split('?')[0]}`) }
    }

    await new Promise(r => setTimeout(r, 100 + Math.random() * 200))

    try {
      const result = handler(body || {})
      console.debug(`[Mock] ${method} ${path.split('?')[0]}`)
      const merged = { code: 200, message: 'ok', ...result }
      if (merged.code === 401) {
        clearAdminSession()
        redirectToLogin()
        return merged
      }
      // Mock 模拟业务错误
      if (merged.code !== 200) {
        throw new ApiError(redactSensitiveText(merged.message || 'Request failed'), merged.code)
      }
      return merged
    } catch (err) {
      if (err instanceof ApiError) throw err
      console.error(`[Mock] ❌ ${method} ${path.split('?')[0]}`, redactSensitiveText(err instanceof Error ? err.message : String(err)))
      return { code: 500, message: redactSensitiveText(String(err)) }
    }
  }

  // 真实 HTTP 模式
  try {
    const token = localStorage.getItem('adminToken')
    const headers: Record<string, string> = body instanceof FormData ? {} : { 'Content-Type': 'application/json' }
    if (token) headers['Authorization'] = `Bearer ${token}`

    const res = await apiClient.request(path, {
      method,
      headers,
      body: body instanceof FormData ? body : body ? JSON.stringify(body) : undefined,
      timeoutMs,
    })

    // 401 → 登录过期跳转
    if (res.status === 401) {
      clearAdminSession()
      redirectToLogin()
      return { code: 401, message: '登录已过期，请重新登录' }
    }

    // HTTP 错误状态 → 解析后端 message 并 reject
    if (!res.ok) {
      try {
        const errBody = await res.json()
        if (errBody && errBody.message) {
          throw new ApiError(redactSensitiveText(errBody.message), errBody.code ?? res.status)
        }
      } catch (e) { if (e instanceof ApiError) throw e }
      throw new ApiError(`HTTP ${res.status}: ${res.statusText}`, res.status)
    }

    const json = await res.json()

    // body 内 401 → 登录过期跳转
    if (json.code === 401) {
      clearAdminSession()
      redirectToLogin()
      return { code: 401, message: redactSensitiveText(json.message || '登录已过期，请重新登录') }
    }

    // 业务错误 (code !== 200) → reject，携带后端真实消息
    if (json.code !== undefined && json.code !== 200) {
      throw new ApiError(redactSensitiveText(json.message || 'Request failed'), json.code)
    }

    // 成功
    const payload: Record<string, any> = { code: json.code ?? 200, message: json.message || 'ok' }
    if (json.data !== undefined) {
      payload.data = json.data
      if (json.data !== null && typeof json.data === 'object' && !Array.isArray(json.data)) {
        Object.assign(payload, json.data)
      }
    }
    return payload
  } catch (err: any) {
    // ApiError（后端业务错误）继续保持 reject
    if (err instanceof ApiError) throw err
    // 网络/意外错误 → 作为 resolved 返回，向后兼容
    return { code: 0, message: redactSensitiveText(err.message || 'Network error') }
  }
}

// ---- 便捷方法 ----

export function get<T = any>(path: string): Promise<ApiResponse<T>> {
  return apiRequest<T>('GET', path)
}
/** @alias get */
export const getJson = get

export function post<T = any>(path: string, body?: Record<string, any>): Promise<ApiResponse<T>> {
  return apiRequest<T>('POST', path, body)
}
/** @alias post */
export const postJson = post

export function put<T = any>(path: string, body?: Record<string, any>): Promise<ApiResponse<T>> {
  return apiRequest<T>('PUT', path, body)
}

export function del<T = any>(path: string): Promise<ApiResponse<T>> {
  return apiRequest<T>('DELETE', path)
}
