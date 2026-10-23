import { config } from '@/config'
import { getMockHandler } from './mockHandlers'
import type { SseEvent, TrainingConsentDetail, TrainingConsentScope, TrainingConsentSummary } from '@/types'

const API_BASE_URL = config.apiBaseUrl

function patientLoginPath(): string {
  const base = String(import.meta.env.BASE_URL || '/').replace(/\/+$/, '')
  return `${base || ''}/login` || '/login'
}

export type StreamErrorKind = 'network' | 'http' | 'protocol' | 'business'

export class StreamRequestError extends Error {
  readonly kind: StreamErrorKind
  readonly status?: number
  readonly cause?: unknown

  constructor(kind: StreamErrorKind, message: string, status?: number, cause?: unknown) {
    super(message)
    this.name = 'StreamRequestError'
    this.kind = kind
    this.status = status
    this.cause = cause
  }
}

// ===== Token / Session 管理 =====

export function getPatientToken(): string | null {
  return localStorage.getItem('patientToken')
}

/**
 * Consume the one-time session handoff created by the development landing
 * page. The patient and landing apps run on different loopback ports, so
 * their localStorage areas are isolated. The handoff carries the already
 * authenticated token in the URL fragment (which is never sent to the
 * gateway), then gets removed from the address bar immediately.
 */
export function consumeLandingSessionHandoff(): boolean {
  if (typeof window === 'undefined' || !window.location.hash) return false

  const params = new URLSearchParams(window.location.hash.slice(1))
  const encoded = params.get('landing_handoff')
  if (!encoded) return false

  let payload: unknown
  try {
    payload = JSON.parse(encoded)
  } catch {
    clearLandingHandoffFragment()
    return false
  }

  const record = payload && typeof payload === 'object' ? payload as Record<string, unknown> : null
  const token = typeof record?.token === 'string' ? record.token.trim() : ''
  if (record?.role !== 'patient' || !token) {
    clearLandingHandoffFragment()
    return false
  }

  localStorage.setItem('patientToken', token)
  // The landing page intentionally does not put profile data in the URL. A
  // safe marker lets the Pinia store recognise the session; normal patient
  // API calls can hydrate the complete profile afterwards.
  const patient = record.patient && typeof record.patient === 'object' ? record.patient : {}
  localStorage.setItem('patientInfo', JSON.stringify(patient))
  window.dispatchEvent(new Event('patient-session-changed'))
  clearLandingHandoffFragment(typeof record.hash === 'string' ? record.hash : '')
  return true
}

function clearLandingHandoffFragment(restoreHash = ''): void {
  if (typeof window === 'undefined') return
  const safeHash = restoreHash ? `#${restoreHash.replace(/^#/, '')}` : ''
  window.history.replaceState(window.history.state, document.title, `${window.location.pathname}${window.location.search}${safeHash}`)
}

export function savePatientSession(loginData: Record<string, any>): void {
  localStorage.setItem('patientToken', loginData.token)
  localStorage.setItem('patientInfo', JSON.stringify(loginData.patient))
  window.dispatchEvent(new Event('patient-session-changed'))
}

export function clearPatientSession(): void {
  localStorage.removeItem('patientToken')
  localStorage.removeItem('patientInfo')
  for (const key of ['latestRegistrationId', 'latestTriageId', 'latestTriageResult', 'triageDept', 'triageDoctor', 'triageBookingId']) sessionStorage.removeItem(key)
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
    // The production patient SPA is mounted at /patient/. Using an absolute
    // root path here sends the user to the landing page instead of the
    // patient login view and looks like a blank/failed mobile redirect.
    if (window.location.pathname !== patientLoginPath()) window.location.href = patientLoginPath()
    throw new Error('登录已过期，请重新登录')
  }

  let payload: any
  try { payload = await response.json() }
  catch { throw new Error('后端响应格式异常') }

  // 再检查 body 中的 code === 401（后端可能返回 HTTP 200 + JSON 内 401）
  if (payload.code === 401) {
    clearPatientSession()
    if (window.location.pathname !== patientLoginPath()) window.location.href = patientLoginPath()
    throw new Error(payload.message || '请先登录')
  }

  if (!response.ok || payload.code !== 200) {
    throw Object.assign(new Error(payload.message || '请求失败'), { status: response.status, code: payload.code })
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

/**
 * SSE 流式 POST 请求
 * 逐事件回调，支持 Mock 模拟和真实 HTTP 流式响应
 */
export async function streamJson(
  path: string,
  body: Record<string, any>,
  onEvent: (event: SseEvent) => void,
  onError?: (err: Error) => void,
): Promise<void> {
  if (config.useMock) {
    try {
      // Mock 模式：从 streamingMocks 找处理器
      const handler = getStreamingMockHandler(path)
      if (handler) {
        await handler(body, onEvent)
        return
      }
      console.warn(`[Mock] 未注册流式处理器: POST ${path}，退化为同步调用`)
      const data = await apiRequest(path, { method: 'POST', body: JSON.stringify(body) })
      onEvent({ event: 'final', data: JSON.stringify({ code: 200, data }) })
    } catch (error) {
      const err = toStreamError(error, 'network', 'Mock 流式请求失败')
      notifyStreamError(onError, err)
      throw err
    }
  }

  // 真实 HTTP 模式
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    Accept: 'text/event-stream',
  }
  const token = getPatientToken()
  if (token) headers.Authorization = `Bearer ${token}`

  let reader: ReadableStreamDefaultReader<Uint8Array> | undefined
  try {
    const response = await fetch(`${API_BASE_URL}${path}`, {
      method: 'POST',
      headers,
      body: JSON.stringify(body),
    })

    if (response.status === 401) {
      clearPatientSession()
      if (window.location.pathname !== patientLoginPath()) window.location.href = patientLoginPath()
      throw new StreamRequestError('http', '登录已过期，请重新登录', 401)
    }

    if (!response.ok) {
      let message = `流式请求失败 (${response.status})`
      if (typeof response.text === 'function') {
        try {
          const text = await response.text()
          if (text) {
            try {
              const payload = JSON.parse(text)
              if (payload?.message) message = payload.message
            } catch {
              // 非 JSON 错误体保留 HTTP 状态信息，避免把 HTML 当成业务消息。
            }
          }
        } catch {
          // 读取错误体失败不影响原始 HTTP 错误。
        }
      }
      throw new StreamRequestError('http', message, response.status)
    }

    reader = response.body?.getReader()
    if (!reader) throw new Error('响应体不可读')

    const decoder = new TextDecoder()
    let buffer = ''
    let currentEvent = ''
    let dataLines: string[] = []

    const dispatchEvent = () => {
      if (!currentEvent && dataLines.length === 0) return
      if (!currentEvent) {
        throw new StreamRequestError('protocol', '流式响应协议异常：事件缺少 event 字段')
      }
      if (!isSseEventName(currentEvent)) {
        throw new StreamRequestError('protocol', `流式响应协议异常：不支持的事件 ${currentEvent}`)
      }
      onEvent({ event: currentEvent, data: dataLines.join('\n') })
      currentEvent = ''
      dataLines = []
    }

    const processLine = (rawLine: string) => {
      const line = rawLine.endsWith('\r') ? rawLine.slice(0, -1) : rawLine
      if (line === '') {
        dispatchEvent()
        return
      }
      if (line.startsWith(':')) return

      const separator = line.indexOf(':')
      const field = separator >= 0 ? line.slice(0, separator) : line
      let value = separator >= 0 ? line.slice(separator + 1) : ''
      if (value.startsWith(' ')) value = value.slice(1)

      if (field === 'event') currentEvent = value.trim()
      if (field === 'data') dataLines.push(value)
      // id/retry 以及未知字段不影响本次业务事件。
    }

    const processText = (text: string) => {
      buffer += text
      let lineEnd = buffer.indexOf('\n')
      while (lineEnd >= 0) {
        processLine(buffer.slice(0, lineEnd))
        buffer = buffer.slice(lineEnd + 1)
        lineEnd = buffer.indexOf('\n')
      }
    }

    while (true) {
      const { done, value } = await reader.read()
      if (done) break
      processText(decoder.decode(value, { stream: true }))
    }

    processText(decoder.decode())
    // SSE 通常以空行结束；若服务端在最后一个空行前关闭连接，只分发
    // 已经完整收到的实际 event，不把残留 data 伪造成 final。
    if (buffer) {
      processLine(buffer)
      buffer = ''
    }
    dispatchEvent()
  } catch (e: any) {
    if (reader) {
      try { await reader.cancel() } catch { /* 连接已经关闭 */ }
    }
    const err = toStreamError(e, 'network', '流式请求连接失败')
    notifyStreamError(onError, err)
    throw err
  } finally {
    reader?.releaseLock()
  }
}

function isSseEventName(value: string): value is SseEvent['event'] {
  return value === 'start' || value === 'delta' || value === 'final' || value === 'error' || value === 'done'
}

function toStreamError(error: unknown, fallbackKind: StreamErrorKind, fallbackMessage: string): StreamRequestError {
  if (error instanceof StreamRequestError) return error
  const causeMessage = error instanceof Error ? error.message : String(error || '')
  return new StreamRequestError(
    fallbackKind,
    causeMessage ? `${fallbackMessage}: ${causeMessage}` : fallbackMessage,
    undefined,
    error,
  )
}

function notifyStreamError(onError: ((err: Error) => void) | undefined, error: StreamRequestError) {
  try { onError?.(error) } catch { /* 错误回调不能覆盖原始请求错误 */ }
}

// ===== Mock 流式处理器注册表 =====

type StreamingHandler = (
  body: Record<string, any>,
  onEvent: (event: SseEvent) => void,
) => Promise<void>

const streamingHandlers: Record<string, StreamingHandler> = {}

export function registerStreamingMock(path: string, handler: StreamingHandler) {
  streamingHandlers[path] = handler
}

function getStreamingMockHandler(path: string): StreamingHandler | undefined {
  return streamingHandlers[path]
}

// 注册分诊流式 Mock
registerStreamingMock('/api/ai/consult/chat/stream', async (body, onEvent) => {
  await sleep(500)
  onEvent({ event: 'start', data: JSON.stringify({ text: 'AI 正在分析您的症状，请稍候。' }) })

  // 分阶段输出文本
  const segments = [
    '根据您描述的症状"',
    body.message || '',
    '"，我为您进行了初步分析。\n\n',
    '**就诊建议**：建议优先就诊呼吸内科。\n\n',
    '**推荐医生**：张明华医生，呼吸内科副主任医师，擅长呼吸道感染、慢性咳嗽等疾病的诊治。\n\n',
    '**风险等级**：中风险 — 建议近期尽快就医。\n\n',
    '**分诊依据**：您描述的症状与呼吸系统疾病高度相关，建议进一步检查明确诊断。',
  ]

  for (const seg of segments) {
    await sleep(50)
    onEvent({ event: 'delta', data: JSON.stringify({ text: seg }) })
  }

  await sleep(200)
  // final 事件携带完整响应
  onEvent({
    event: 'final',
    data: JSON.stringify({
      code: 200,
      message: 'success',
      data: {
        reply: segments.join(''),
        completed: true,
        draftTriageId: Date.now(),
        recommendedDepartment: '呼吸内科',
        recommendedDoctor: '张明华',
        doctorId: 1,
        riskLevel: '中风险',
        evidence: '根据您描述的"' + (body.message || '') + '"症状，与呼吸内科诊疗范围高度匹配。',
        modelUsed: true,
        mockUsed: true,
        ragHit: true,
      },
    }),
  })
})

function sleep(ms: number) { return new Promise(r => setTimeout(r, ms)) }

export function fetchNotifications(): Promise<any> {
  return apiRequest('/api/notifications')
}

export function markNotificationRead(notificationId: string | number): Promise<any> {
  return apiRequest(`/api/notifications/${encodeURIComponent(notificationId)}/read`, { method: 'POST' })
}

export function fetchTrainingConsents(): Promise<TrainingConsentSummary[]> {
  return getJson('/api/patient/training-consents')
}

export function fetchTrainingConsentDetail(id: number): Promise<TrainingConsentDetail> {
  return getJson(`/api/patient/training-consents/${encodeURIComponent(id)}`)
}

export function decideTrainingConsent(id: number, decision: 'CONSENT' | 'DECLINE', scopes: TrainingConsentScope[]): Promise<TrainingConsentSummary> {
  return apiRequest(`/api/patient/training-consents/${encodeURIComponent(id)}/decision`, {
    method: 'POST', body: JSON.stringify({ decision, scopes }),
  })
}

export function withdrawTrainingConsent(id: number): Promise<TrainingConsentSummary> {
  return apiRequest(`/api/patient/training-consents/${encodeURIComponent(id)}/withdraw`, { method: 'POST' })
}
