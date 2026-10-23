import { describe, it, expect, vi, beforeEach } from 'vitest'
import { config } from '@/config'

function streamResponse(chunks: Uint8Array[], status = 200) {
  let index = 0
  const reader = {
    read: vi.fn(async () => {
      if (index >= chunks.length) return { done: true, value: undefined }
      return { done: false, value: chunks[index++] }
    }),
    cancel: vi.fn(async () => undefined),
    releaseLock: vi.fn(),
  }
  return {
    ok: status >= 200 && status < 300,
    status,
    body: { getReader: () => reader },
    reader,
  }
}

describe('api/client - real HTTP mode', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    localStorage.clear()
    config.useMock = false
  })

  it('throws on non-200 response code', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({
      ok: true,
      json: () => Promise.resolve({ code: 500, message: '服务器错误', data: null }),
    }))
    const { apiRequest } = await import('@/api/client')
    await expect(apiRequest('/api/test')).rejects.toThrow('服务器错误')
    vi.unstubAllGlobals()
  })

  it('throws on malformed JSON response', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({
      ok: true,
      json: () => Promise.reject(new Error('Invalid JSON')),
    }))
    const { apiRequest } = await import('@/api/client')
    await expect(apiRequest('/api/test')).rejects.toThrow('后端响应格式异常')
    vi.unstubAllGlobals()
  })

  it('throws on network error', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new Error('Network failure')))
    const { apiRequest } = await import('@/api/client')
    await expect(apiRequest('/api/test')).rejects.toThrow('Network failure')
    vi.unstubAllGlobals()
  })

  it('returns data on successful response', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({
      ok: true,
      json: () => Promise.resolve({ code: 200, data: { userId: 1 } }),
    }))
    const { apiRequest } = await import('@/api/client')
    const result = await apiRequest('/api/test')
    expect(result).toEqual({ userId: 1 })
    vi.unstubAllGlobals()
  })

  it('postJson calls fetch with POST method', async () => {
    let method = ''
    vi.stubGlobal('fetch', vi.fn().mockImplementation((url: string, opts: any) => {
      method = opts.method
      return Promise.resolve({ ok: true, json: () => Promise.resolve({ code: 200, data: { ok: true } }) })
    }))
    const { postJson } = await import('@/api/client')
    await postJson('/api/test', { key: 'val' })
    expect(method).toBe('POST')
    vi.unstubAllGlobals()
  })

  it('getJson calls fetch with GET method', async () => {
    let method = ''
    vi.stubGlobal('fetch', vi.fn().mockImplementation((url: string, opts: any) => {
      method = opts.method
      return Promise.resolve({ ok: true, json: () => Promise.resolve({ code: 200, data: { items: [] } }) })
    }))
    const { getJson } = await import('@/api/client')
    await getJson('/api/test')
    expect(method).toBe('GET')
    vi.unstubAllGlobals()
  })

  it('fetchNotifications returns data', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({
      ok: true,
      json: () => Promise.resolve({ code: 200, data: { unreadCount: 2, items: [] } }),
    }))
    const { fetchNotifications } = await import('@/api/client')
    const result = await fetchNotifications()
    expect(result.unreadCount).toBe(2)
    vi.unstubAllGlobals()
  })

  it('401 on login endpoint clears session', async () => {
    localStorage.setItem('patientToken', 'expired')
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({
      ok: false, status: 401,
      json: () => Promise.resolve({ code: 401, message: 'Token expired' }),
    }))
    const { apiRequest } = await import('@/api/client')
    await expect(apiRequest('/api/patient/login')).rejects.toThrow('登录已过期')
    expect(localStorage.getItem('patientToken')).toBeNull()
    vi.unstubAllGlobals()
  })

  it('markNotificationRead sends POST', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({
      ok: true,
      json: () => Promise.resolve({ code: 200, data: { id: 1, read: true } }),
    }))
    const { markNotificationRead } = await import('@/api/client')
    const result = await markNotificationRead(1)
    expect(result.read).toBe(true)
    vi.unstubAllGlobals()
  })

  it('parses SSE events across chunks and preserves split UTF-8 characters', async () => {
    const payload = 'event: delta\r\ndata: {"content":"中文"}\r\n\r\nevent: done\r\ndata: {"content":"完成"}\r\n\r\n'
    const encoder = new TextEncoder()
    const bytes = encoder.encode(payload)
    const utf8Split = encoder.encode('event: delta\r\ndata: {"content":"中').length - 1
    const response = streamResponse([bytes.slice(0, 5), bytes.slice(5, utf8Split), bytes.slice(utf8Split)])
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(response))
    const events: Array<{ event: string; data: string }> = []
    const { streamJson } = await import('@/api/client')

    await streamJson('/api/ai/consult/chat/stream', { sessionId: 's1', message: '测试' }, event => events.push(event))

    expect(events).toEqual([
      { event: 'delta', data: '{"content":"中文"}' },
      { event: 'done', data: '{"content":"完成"}' },
    ])
    expect(response.reader.releaseLock).toHaveBeenCalledTimes(1)
    const request = vi.mocked(fetch).mock.calls[0][1] as RequestInit
    expect((request.headers as Record<string, string>).Accept).toBe('text/event-stream')
    vi.unstubAllGlobals()
  })

  it('does not turn an EOF data fragment into a fake final event', async () => {
    const encoder = new TextEncoder()
    const response = streamResponse([encoder.encode('event: delta\ndata: {"content":"尾巴"}')])
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(response))
    const events: Array<{ event: string; data: string }> = []
    const { streamJson } = await import('@/api/client')

    await streamJson('/api/ai/consult/chat/stream', {}, event => events.push(event))

    expect(events).toEqual([{ event: 'delta', data: '{"content":"尾巴"}' }])
    vi.unstubAllGlobals()
  })

  it('rethrows network failures with an explicit network error kind', async () => {
    const onError = vi.fn()
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')))
    const { streamJson, StreamRequestError } = await import('@/api/client')

    await expect(streamJson('/api/ai/consult/chat/stream', {}, vi.fn(), onError))
      .rejects.toMatchObject({ name: 'StreamRequestError', kind: 'network' })
    expect(onError).toHaveBeenCalledWith(expect.any(StreamRequestError))
    vi.unstubAllGlobals()
  })

  it('classifies HTTP stream failures and handles expired login sessions', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({
      ok: false,
      status: 503,
      text: () => Promise.resolve(JSON.stringify({ message: 'AI 服务不可用' })),
    }))
    const { streamJson } = await import('@/api/client')
    await expect(streamJson('/api/ai/consult/chat/stream', {}, vi.fn()))
      .rejects.toMatchObject({ kind: 'http', status: 503, message: 'AI 服务不可用' })
    vi.unstubAllGlobals()

    localStorage.setItem('patientToken', 'expired')
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: false, status: 401 }))
    await expect(streamJson('/api/ai/consult/chat/stream', {}, vi.fn()))
      .rejects.toThrow('登录已过期')
    expect(localStorage.getItem('patientToken')).toBeNull()
    vi.unstubAllGlobals()
  })

  it('classifies malformed SSE blocks as protocol errors', async () => {
    const encoder = new TextEncoder()
    const response = streamResponse([encoder.encode('data: {"content":"没有事件名"}\n\n')])
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(response))
    const { streamJson } = await import('@/api/client')

    await expect(streamJson('/api/ai/consult/chat/stream', {}, vi.fn()))
      .rejects.toMatchObject({ kind: 'protocol' })
    vi.unstubAllGlobals()
  })
})
