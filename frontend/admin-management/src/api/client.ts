// ================================================================
// Token / Session 管理
// ================================================================

export function getAdminToken(): string | null {
  return localStorage.getItem('adminToken')
}

export function saveAdminSession(loginData: Record<string, any>): void {
  localStorage.setItem('adminToken', loginData.token)
  localStorage.setItem('adminInfo', JSON.stringify(loginData.admin))
}

export function clearAdminSession(): void {
  localStorage.removeItem('adminToken')
  localStorage.removeItem('adminInfo')
}

// ================================================================
// API 请求核心（含 mock 拦截器）
// ================================================================

import { useMock, apiBaseUrl, requestTimeout } from '@/config'
import { getMockHandler } from './mockHandlers'

interface ApiResponse<T> {
  code?: number
  message?: string
  data?: T
  total?: number
  items?: T[]
  [key: string]: any
}

let requestId = 0

/**
 * 核心请求函数
 * - useMock=true 时拦截到 mockHandlers
 * - useMock=false 时发起真实 HTTP 请求
 */
export async function apiRequest<T = any>(
  method: string,
  path: string,
  body?: Record<string, any>,
): Promise<ApiResponse<T>> {
  const id = ++requestId
  const ts = new Date().toLocaleTimeString()

  if (useMock) {
    // Mock 模式：查找 mock handler
    const handler = getMockHandler(method, path)

    if (!handler) {
      console.warn(`[Mock] ⚠️ ${method} ${path} — no handler`)
      return { code: 404, message: `Mock handler not found: ${method} ${path}` }
    }

    // 模拟网络延迟
    await new Promise(r => setTimeout(r, 100 + Math.random() * 200))

    try {
      const result = handler(body || {})
      console.log(`[Mock] ${method} ${path}`, result)
      const merged = { code: 200, message: 'ok', ...result }
      if (merged.code === 401) {
        clearAdminSession()
        if (window.location.pathname !== '/login') window.location.href = '/login'
        return merged
      }
      return merged
    } catch (err) {
      console.error(`[Mock] ❌ ${method} ${path}`, err)
      return { code: 500, message: String(err) }
    }
  }

  // 真实 HTTP 模式
  try {
    const token = localStorage.getItem('adminToken')
    const headers: Record<string, string> = { 'Content-Type': 'application/json' }
    if (token) headers['Authorization'] = `Bearer ${token}`

    const controller = new AbortController()
    const timeout = setTimeout(() => controller.abort(), requestTimeout)

    const res = await fetch(`${apiBaseUrl}${path}`, {
      method,
      headers,
      body: body ? JSON.stringify(body) : undefined,
      signal: controller.signal,
    })
    clearTimeout(timeout)

    if (res.status === 401) {
      clearAdminSession()
      if (window.location.pathname !== '/login') window.location.href = '/login'
      return { code: 401, message: '登录已过期，请重新登录' }
    }

    if (!res.ok) {
      // 优先解析后端 JSON body 中的真实错误信息
      try {
        const errBody = await res.json()
        if (errBody && errBody.message) {
          return { code: errBody.code ?? res.status, message: errBody.message }
        }
      } catch { /* 忽略解析失败，回退到 HTTP 状态文本 */ }
      return { code: res.status, message: `HTTP ${res.status}: ${res.statusText}` }
    }

    const json = await res.json()

    // 后端可能返回 HTTP 200 + body.code === 401（如 token 过期）
    if (json.code === 401) {
      clearAdminSession()
      if (window.location.pathname !== '/login') window.location.href = '/login'
      return { code: 401, message: json.message || '登录已过期，请重新登录' }
    }

    // 后端统一包装: { code, message, data: actualPayload }
    // 展开 data 到顶层，使调用方可用 result.token / result.admin 等
    const payload: Record<string, any> = { code: json.code ?? 200, message: json.message || 'ok' }
    if (json.data !== undefined) {
      payload.data = json.data
      if (json.data !== null && typeof json.data === 'object' && !Array.isArray(json.data)) {
        Object.assign(payload, json.data)
      }
    }
    return payload
  } catch (err: any) {
    return { code: 0, message: err.message || 'Network error' }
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
