import { config } from '@/config'
import { getMockHandler } from './mockHandlers'
import type { SseEvent } from '@/types'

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
    // Mock 模式：从 streamingMocks 找处理器
    const handler = getStreamingMockHandler(path)
    if (handler) {
      await handler(body, onEvent)
      return
    }
    console.warn(`[Mock] 未注册流式处理器: POST ${path}，退化为同步调用`)
    // 退化：模拟一次 final 事件
    try {
      const data = await apiRequest(path, { method: 'POST', body: JSON.stringify(body) })
      onEvent({ event: 'final', data: JSON.stringify({ code: 200, data }) })
    } catch (e: any) {
      onEvent({ event: 'error', data: e.message || 'Mock 错误' })
      onError?.(e)
    }
    return
  }

  // 真实 HTTP 模式
  const headers: Record<string, string> = { 'Content-Type': 'application/json' }
  const token = getPatientToken()
  if (token) headers.Authorization = `Bearer ${token}`

  try {
    const response = await fetch(`${API_BASE_URL}${path}`, {
      method: 'POST',
      headers,
      body: JSON.stringify(body),
    })

    if (!response.ok) {
      throw new Error(`流式请求失败 (${response.status})`)
    }

    const reader = response.body?.getReader()
    if (!reader) throw new Error('响应体不可读')

    const decoder = new TextDecoder()
    let buffer = ''

    while (true) {
      const { done, value } = await reader.read()
      if (done) break

      buffer += decoder.decode(value, { stream: true })
      const lines = buffer.split('\n')
      buffer = lines.pop() || '' // 保留未完成的行

      let currentEvent = ''
      for (const line of lines) {
        if (line.startsWith('event: ')) {
          currentEvent = line.slice(7).trim()
        } else if (line.startsWith('data: ')) {
          const data = line.slice(6).trim()
          if (currentEvent && data) {
            onEvent({ event: currentEvent as SseEvent['event'], data })
          }
        }
      }
    }
    // 处理 buffer 中残留的最后一个 data
    if (buffer.startsWith('data: ')) {
      const data = buffer.slice(6).trim()
      if (data) onEvent({ event: 'final', data })
    }
  } catch (e: any) {
    onEvent({ event: 'error', data: e.message || '流式请求异常' })
    onError?.(e)
  }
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
