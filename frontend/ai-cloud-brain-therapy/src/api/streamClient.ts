/**
 * SSE 流式请求客户端
 *
 * 使用 POST + fetch 实现，支持携带 JWT Header。
 * 参考 前端worker交接文档.md 第 4 节 SSE 流式协议。
 *
 * 事件类型：
 *   start  — 开始生成，开启 loading
 *   delta  — 分段文本，追加显示
 *   final  — 完整结构化结果，填充最终 UI
 *   error  — 错误信息，展示错误
 *   done   — 流结束，关闭 loading
 *
 * 使用示例：
 *   import { streamPost } from '@/api/streamClient'
 *
 *   await streamPost('/api/ai/consult/chat/stream', { sessionId, message }, {
 *     onDelta(text) { chatText.value += text },
 *     onFinal(result) { triageResult.value = result },
 *   })
 */

import { config } from '@/config'
import { getPatientToken } from './client'

export interface StreamCallbacks {
  onStart?: () => void
  onDelta?: (text: string) => void
  onFinal?: (data: any) => void
  onError?: (error: Error) => void
  onDone?: () => void
}

export async function streamPost(
  path: string,
  body: Record<string, any>,
  callbacks: StreamCallbacks,
): Promise<void> {
  const { onStart, onDelta, onFinal, onError, onDone } = callbacks
  const token = getPatientToken()

  // Mock 模式：模拟 SSE 事件流
  if (config.useMock) {
    await simulateMockStream(path, body, callbacks)
    return
  }

  // 真实 HTTP 流式请求
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    Accept: 'text/event-stream',
  }
  if (token) headers.Authorization = `Bearer ${token}`

  try {
    onStart?.()

    const response = await fetch(`${config.apiBaseUrl}${path}`, {
      method: 'POST',
      headers,
      body: JSON.stringify(body),
    })

    if (!response.ok) {
      throw new Error(`SSE 请求失败: ${response.status} ${response.statusText}`)
    }

    const reader = response.body?.getReader()
    if (!reader) {
      throw new Error('响应 body 不可读')
    }

    const decoder = new TextDecoder()
    let buffer = ''

    while (true) {
      const { done, value } = await reader.read()
      if (done) break

      buffer += decoder.decode(value, { stream: true })
      const events = buffer.split('\n\n')
      buffer = events.pop() || '' // 保留不完整的最后一个块

      for (const eventBlock of events) {
        if (!eventBlock.trim()) continue
        processSSEEvent(eventBlock, { onDelta, onFinal, onError })
      }
    }

    // 处理 buffer 中剩余的
    if (buffer.trim()) {
      processSSEEvent(buffer, { onDelta, onFinal, onError })
    }

    onDone?.()
  } catch (err) {
    const error = err instanceof Error ? err : new Error(String(err))
    onError?.(error)
  }
}

function processSSEEvent(
  block: string,
  { onDelta, onFinal, onError }: Pick<StreamCallbacks, 'onDelta' | 'onFinal' | 'onError'>,
) {
  const lines = block.split('\n')
  let eventType = ''
  let dataStr = ''

  for (const line of lines) {
    if (line.startsWith('event:')) {
      eventType = line.slice(6).trim()
    } else if (line.startsWith('data:')) {
      dataStr = line.slice(5).trim()
    }
  }

  if (!dataStr) return

  switch (eventType) {
    case 'delta':
      onDelta?.(dataStr)
      break

    case 'final':
      try {
        const data = JSON.parse(dataStr)
        onFinal?.(data)
      } catch {
        // 如果不是 JSON，直接传递原文
        onFinal?.({ raw: dataStr })
      }
      break

    case 'error':
      onError?.(new Error(dataStr))
      break

    case 'start':
    case 'done':
      // 由外层统一处理开启/关闭 loading
      break

    default:
      // 未知事件类型 — 按 delta 处理
      onDelta?.(dataStr)
      break
  }
}

// ====== Mock SSE 模拟 ======

async function simulateMockStream(
  path: string,
  body: Record<string, any>,
  { onStart, onDelta, onFinal, onError, onDone }: StreamCallbacks,
): Promise<void> {
  onStart?.()

  const mockData = getMockStreamData(path, body)
  if (!mockData) {
    onError?.(new Error('未找到 Mock 流式数据'))
    return
  }

  // 模拟逐步返回 delta 文本
  const deltaChunks = mockData.deltaChunks || []
  for (let i = 0; i < deltaChunks.length; i++) {
    await sleep(300 + Math.random() * 400)
    onDelta?.(deltaChunks[i])
  }

  // final 事件
  await sleep(500)
  onFinal?.(mockData.finalData)

  // done
  await sleep(200)
  onDone?.()
}

function getMockStreamData(path: string, body: Record<string, any>): {
  deltaChunks: string[]
  finalData: any
} | null {
  if (path.includes('/ai/consult/chat/stream')) {
    return {
      deltaChunks: [
        '根据您描述的',
        '胸闷、气短症状，',
        '建议优先选择',
        '呼吸内科进一步评估。',
      ],
      finalData: {
        reply: '根据您描述的胸闷、气短症状，建议优先选择呼吸内科进一步评估。',
        draftTriageId: 1,
        recommendedDepartment: '呼吸内科',
        recommendedDoctor: '张医生',
        riskLevel: '中风险',
        modelUsed: false,
        mockUsed: true,
      },
    }
  }

  if (path.includes('/ai/health-advice/generate/stream')) {
    return {
      deltaChunks: [
        '根据您的健康档案，',
        '建议您保持清淡饮食，',
        '避免高盐高脂食物，',
        '适量进行低强度有氧运动。',
      ],
      finalData: {
        dietAdvice: '清淡饮食，避免高盐高脂。',
        exerciseAdvice: '症状稳定后进行低强度有氧运动。',
        lifestyleAdvice: '规律作息，避免熬夜。',
        followUpReminder: '胸闷加重时及时复诊。',
        modelUsed: false,
        mockUsed: true,
      },
    }
  }

  return null
}

function sleep(ms: number): Promise<void> {
  return new Promise(resolve => setTimeout(resolve, ms))
}
