import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import {
  addLocalSessionHandoff,
  consumeLandingSessionHandoff,
  createApiClient,
  createMockRegistry,
  createNotificationSocket,
  parseSseStream,
  redactSensitiveText,
  sanitizeErrorMessage,
} from '../index'

function response(status: number, body: unknown = { ok: true }): Response {
  return {
    status,
    ok: status >= 200 && status < 300,
    json: async () => body,
  } as Response
}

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

describe('@cloud-brain/http-core', () => {
  beforeEach(() => {
    localStorage.clear()
    vi.restoreAllMocks()
    window.history.replaceState({}, '', '/')
  })
  afterEach(() => {
    vi.useRealTimers()
    vi.unstubAllGlobals()
  })

  it('redacts identifiers and credentials from text, errors and sanitized messages', () => {
    const raw = '姓名：张三 手机号 13800138000 身份证 11010119900307123X 邮箱 a@b.com token=abc123456 Authorization: Bearer abcdefgh1234 地址：沈阳市和平区某路1号 password=p@ss'
    const redacted = redactSensitiveText(raw)
    expect(redacted).not.toContain('张三')
    expect(redacted).not.toContain('13800138000')
    expect(redacted).not.toContain('11010119900307123X')
    expect(redacted).not.toContain('a@b.com')
    expect(redacted).not.toContain('abc123456')
    expect(redacted).not.toContain('abcdefgh1234')
    expect(redacted).not.toContain('某路1号')
    expect(redacted).not.toContain('p@ss')
    expect(redacted).toContain('[电话已隐去]')
    expect(redacted).toContain('[患者信息已隐去]')
    expect(redacted).toContain('[令牌已隐去]')
    expect(redacted).toContain('[地址已隐去]')
    expect(sanitizeErrorMessage(new Error('手机号 13900139000 不存在'))).toBe('手机号 [电话已隐去] 不存在')
    expect(sanitizeErrorMessage(undefined, '默认')).toBe('默认')
  })

  it('retries idempotent GET requests after retryable gateway statuses', async () => {
    vi.useFakeTimers()
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(response(502))
      .mockResolvedValueOnce(response(503))
      .mockResolvedValueOnce(response(200))
    const client = createApiClient({ baseUrl: '', fetchImpl: fetchMock as unknown as typeof fetch })
    const pending = client.get('/api/test')
    await vi.advanceTimersByTimeAsync(200)
    await vi.advanceTimersByTimeAsync(400)
    await expect(pending).resolves.toMatchObject({ status: 200 })
    expect(fetchMock).toHaveBeenCalledTimes(3)
  })

  it('never retries mutating requests and attaches bearer tokens', async () => {
    const fetchMock = vi.fn().mockResolvedValue(response(502))
    const client = createApiClient({ baseUrl: '', getToken: () => 'token', fetchImpl: fetchMock as unknown as typeof fetch })
    await expect(client.post('/api/test')).resolves.toMatchObject({ status: 502 })
    expect(fetchMock).toHaveBeenCalledTimes(1)
    expect(fetchMock).toHaveBeenCalledWith('/api/test', expect.objectContaining({
      headers: expect.objectContaining({ Authorization: 'Bearer token' }),
    }))
  })

  it('matches exact, wildcard and parameterized mock routes', () => {
    const registry = createMockRegistry<unknown>()
    registry.registerRoute('GET', '/api/exact', () => 'exact')
    registry.registerRoute('GET', '/api/items/*/read', ({ id }: { id: string }) => id)
    registry.registerRoute('GET', '/api/items/*/read', () => 'wild')
    expect(registry.find('GET', '/api/exact')?.({})).toBe('exact')
    expect(registry.find('GET', '/api/items/9/read')?.({})).toBe('wild')
    registry.clear()
    expect(registry.find('GET', '/api/exact')).toBeUndefined()
  })

  it('parses SSE events across split UTF-8 chunks and releases the reader', async () => {
    const encoder = new TextEncoder()
    const payload = 'event: delta\r\ndata: {"content":"中文"}\r\n\r\nevent: done\ndata: {"content":"完成"}\n\n'
    const bytes = encoder.encode(payload)
    const split = encoder.encode('event: delta\r\ndata: {"content":"中').length - 1
    const responseObj = streamResponse([bytes.slice(0, 5), bytes.slice(5, split), bytes.slice(split)])
    const events: Array<{ event: string; data: string }> = []
    await parseSseStream(responseObj.body as unknown as ReadableStream<Uint8Array>, {
      allowedEvents: ['delta', 'done'],
      onEvent: (event) => events.push(event),
    })
    expect(events).toEqual([
      { event: 'delta', data: '{"content":"中文"}' },
      { event: 'done', data: '{"content":"完成"}' },
    ])
    expect(responseObj.reader.releaseLock).toHaveBeenCalledTimes(1)
  })

  it('rejects SSE blocks missing an event name', async () => {
    const encoder = new TextEncoder()
    const responseObj = streamResponse([encoder.encode('data: {"content":"missing"}\n\n')])
    await expect(parseSseStream(responseObj.body as unknown as ReadableStream<Uint8Array>, {
      onEvent: () => undefined,
    })).rejects.toMatchObject({ kind: 'protocol' })
  })

  it('consumes a valid session handoff and strips the token fragment', () => {
    const payload = encodeURIComponent(JSON.stringify({ role: 'patient', token: 'tok', hash: 'keep' }))
    window.history.replaceState({}, '', `/?x=1#landing_handoff=${payload}`)
    const onSession = vi.fn()
    expect(consumeLandingSessionHandoff({ role: 'patient', restoreHash: true, onSession })).toBe(true)
    expect(onSession).toHaveBeenCalledWith(expect.objectContaining({ role: 'patient' }), 'tok')
    expect(window.location.hash).toBe('#keep')
    expect(onSession).toHaveBeenCalledTimes(1)
  })

  it('bridges loopback session handoff only between different loopback origins', () => {
    const handoff = addLocalSessionHandoff('http://127.0.0.1:5173/triage', {
      role: 'patient', token: 'p-token', roleId: undefined,
    })
    expect(decodeURIComponent(new URL(handoff).hash)).toContain('landing_handoff')
    expect(addLocalSessionHandoff('https://patient.example/triage', {
      role: 'patient', token: 'p-token', roleId: undefined,
    })).toBe('https://patient.example/triage')
  })

  it('creates a typed notification socket wrapper', () => {
    const created: unknown[] = []
    class FakeWebSocket {
      static OPEN = 1
      readyState = 1
      onopen: (() => void) | null = null
      onmessage: ((event: { data: string }) => void) | null = null
      onerror: (() => void) | null = null
      onclose: (() => void) | null = null
      constructor(public url: string) { created.push(url) }
      send = vi.fn()
      close = vi.fn()
    }
    const socket = createNotificationSocket({
      getToken: () => 'tok',
      getUrl: () => 'ws://localhost/ws/notifications',
      WebSocketImpl: FakeWebSocket as unknown as typeof WebSocket,
    })
    socket.connect()
    expect(created).toEqual(['ws://localhost/ws/notifications'])
    socket.disconnect()
  })
})
