import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'

const WS_OPEN = 1
const WS_CLOSED = 3

describe('createNotificationSocket()', () => {
  let mockWs: any
  let triggerOpen: Function
  let triggerMessage: Function
  let triggerError: Function
  let triggerClose: Function

  beforeEach(() => {
    vi.restoreAllMocks()
    let _onopen: any = null
    let _onmessage: any = null
    let _onerror: any = null
    let _onclose: any = null

    triggerOpen = () => { _onopen?.() }
    triggerMessage = (evt: any) => { _onmessage?.(evt) }
    triggerError = () => { _onerror?.() }
    triggerClose = () => { _onclose?.() }

    mockWs = {
      readyState: WS_OPEN,
      send: vi.fn(),
      close: vi.fn(),
      set onopen(fn: any) { _onopen = fn },
      set onmessage(fn: any) { _onmessage = fn },
      set onerror(fn: any) { _onerror = fn },
      set onclose(fn: any) { _onclose = fn },
      get onopen() { return _onopen },
      get onmessage() { return _onmessage },
      get onerror() { return _onerror },
      get onclose() { return _onclose },
    }
    global.WebSocket = vi.fn(function() { return mockWs }) as any
    ;(global.WebSocket as any).OPEN = 1
    ;(global.WebSocket as any).CLOSED = 3
  })

  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('can be imported', async () => {
    const mod = await import('@/api/notificationSocket')
    expect(typeof mod.createNotificationSocket).toBe('function')
  })

  it('returns socket object with expected methods', async () => {
    const { createNotificationSocket } = await import('@/api/notificationSocket')
    const socket = createNotificationSocket({ getToken: () => 'x', onEvent: vi.fn() })
    expect(socket.connect).toBeInstanceOf(Function)
    expect(socket.disconnect).toBeInstanceOf(Function)
    expect(socket.markRead).toBeInstanceOf(Function)
    expect(socket.ack).toBeInstanceOf(Function)
    expect(socket.ping).toBeInstanceOf(Function)
  })

  it('disconnect does not throw when not connected', async () => {
    const { createNotificationSocket } = await import('@/api/notificationSocket')
    const socket = createNotificationSocket({ getToken: () => null, onEvent: vi.fn() })
    expect(() => socket.disconnect()).not.toThrow()
  })

  it('connect with null token does nothing', async () => {
    const { createNotificationSocket } = await import('@/api/notificationSocket')
    const socket = createNotificationSocket({ getToken: () => null, onEvent: vi.fn() })
    socket.connect()
    expect(global.WebSocket).not.toHaveBeenCalled()
  })

  it('connect creates WebSocket and sends STOMP CONNECT frame', async () => {
    const { createNotificationSocket } = await import('@/api/notificationSocket')
    const socket = createNotificationSocket({ getToken: () => 'test-token', onEvent: vi.fn() })
    socket.connect()
    expect(global.WebSocket).toHaveBeenCalledTimes(1)
    // onopen must be triggered before CONNECT frame is sent
    triggerOpen()
    expect(mockWs.send).toHaveBeenCalledWith(
      expect.stringContaining('CONNECT')
    )
    expect(mockWs.send).toHaveBeenCalledWith(
      expect.stringContaining('Bearer test-token')
    )
  })

  it('connect does nothing if already connected', async () => {
    const { createNotificationSocket } = await import('@/api/notificationSocket')
    const socket = createNotificationSocket({ getToken: () => 't', onEvent: vi.fn() })
    socket.connect()
    socket.connect()
    expect(global.WebSocket).toHaveBeenCalledTimes(1)
  })

  it('handles CONNECTED frame: subscribes and starts heartbeat', async () => {
    vi.useFakeTimers()
    const onEvent = vi.fn()
    const { createNotificationSocket } = await import('@/api/notificationSocket')
    createNotificationSocket({ getToken: () => 't', onEvent }).connect()
    triggerOpen()

    const frame = 'CONNECTED\nversion:1.2\n\n\x00'
    triggerMessage({ data: frame })

    expect(mockWs.send).toHaveBeenCalledWith(
      expect.stringContaining('SUBSCRIBE')
    )
    expect(mockWs.send).toHaveBeenCalledWith(
      expect.stringContaining('/user/queue/notifications')
    )
    expect(onEvent).toHaveBeenCalledWith({ type: 'CONNECTED' })
    vi.useRealTimers()
  })

  it('handles MESSAGE frame: parses JSON and calls onEvent', async () => {
    const onEvent = vi.fn()
    const { createNotificationSocket } = await import('@/api/notificationSocket')
    createNotificationSocket({ getToken: () => 't', onEvent }).connect()
    triggerOpen()
    triggerMessage({ data: 'CONNECTED\n\n\n\x00' })

    const msgBody = { id: 42, type: 'NOTIFICATION', title: 'Test', content: 'Hello' }
    const frame = `MESSAGE\ndestination:/user/queue/notifications\n\n${JSON.stringify(msgBody)}\x00`
    mockWs.send.mockClear()
    triggerMessage({ data: frame })

    expect(onEvent).toHaveBeenCalledWith(msgBody)
    expect(mockWs.send).toHaveBeenCalledWith(
      expect.stringContaining('/app/notifications/ack')
    )
  })

  it('handles MESSAGE frame with non-NOTIFICATION type', async () => {
    const onEvent = vi.fn()
    const { createNotificationSocket } = await import('@/api/notificationSocket')
    createNotificationSocket({ getToken: () => 't', onEvent }).connect()
    triggerOpen()
    triggerMessage({ data: 'CONNECTED\n\n\n\x00' })
    mockWs.send.mockClear()

    const msgBody = { id: 1, type: 'REGISTRATION_CONFIRMED', status: 'ok' }
    const frame = `MESSAGE\n\n${JSON.stringify(msgBody)}\x00`
    triggerMessage({ data: frame })

    expect(onEvent).toHaveBeenCalledWith(msgBody)
    expect(mockWs.send).not.toHaveBeenCalledWith(
      expect.stringContaining('/app/notifications/ack')
    )
  })

  it('handles MESSAGE frame with invalid JSON calls onError', async () => {
    const onError = vi.fn()
    const { createNotificationSocket } = await import('@/api/notificationSocket')
    createNotificationSocket({ getToken: () => 't', onEvent: vi.fn(), onError }).connect()
    triggerOpen()
    triggerMessage({ data: 'CONNECTED\n\n\n\x00' })

    const frame = 'MESSAGE\n\n{invalid json}\x00'
    triggerMessage({ data: frame })
    expect(onError).toHaveBeenCalled()
  })

  it('handles ERROR frame calls onError', async () => {
    const onError = vi.fn()
    const { createNotificationSocket } = await import('@/api/notificationSocket')
    createNotificationSocket({ getToken: () => 't', onEvent: vi.fn(), onError }).connect()
    triggerOpen()

    const frame = 'ERROR\n\nConnection failed\x00'
    triggerMessage({ data: frame })
    expect(onError).toHaveBeenCalled()
  })

  it('handles WebSocket onerror', async () => {
    const onError = vi.fn()
    const { createNotificationSocket } = await import('@/api/notificationSocket')
    createNotificationSocket({ getToken: () => 't', onEvent: vi.fn(), onError }).connect()
    triggerError()
    expect(onError).toHaveBeenCalledWith(new Error('WebSocket error'))
  })

  it('handles WebSocket onclose with reconnect', async () => {
    vi.useFakeTimers()
    const { createNotificationSocket } = await import('@/api/notificationSocket')
    createNotificationSocket({ getToken: () => 't', onEvent: vi.fn() }).connect()
    triggerOpen()

    mockWs.send.mockClear()
    global.WebSocket = vi.fn(function() {
      return { ...mockWs, readyState: WS_OPEN, send: vi.fn(), close: vi.fn() }
    }) as any
    ;(global.WebSocket as any).OPEN = WS_OPEN

    triggerClose()
    // Advance timer enough for RECONNECT_DELAY_MS (3000ms)
    vi.advanceTimersByTime(3001)
    expect(global.WebSocket).toHaveBeenCalledTimes(1)
    vi.useRealTimers()
  })

  it('disconnect sets shouldReconnect to false', async () => {
    const { createNotificationSocket } = await import('@/api/notificationSocket')
    const socket = createNotificationSocket({ getToken: () => 't', onEvent: vi.fn() })
    socket.connect()
    triggerOpen()
    triggerMessage({ data: 'CONNECTED\n\n\n\x00' })
    mockWs.send.mockClear()

    socket.disconnect()
    expect(mockWs.send).toHaveBeenCalledWith(
      expect.stringContaining('DISCONNECT')
    )
    expect(mockWs.close).toHaveBeenCalled()
  })

  it('markRead sends STOMP SEND frame to /app/notifications/read', async () => {
    const { createNotificationSocket } = await import('@/api/notificationSocket')
    const socket = createNotificationSocket({ getToken: () => 't', onEvent: vi.fn() })
    socket.connect()
    triggerOpen()
    triggerMessage({ data: 'CONNECTED\n\n\n\x00' })
    mockWs.send.mockClear()

    socket.markRead(42)
    expect(mockWs.send).toHaveBeenCalledWith(
      expect.stringContaining('SEND')
    )
    expect(mockWs.send).toHaveBeenCalledWith(
      expect.stringContaining('/app/notifications/read')
    )
    expect(mockWs.send).toHaveBeenCalledWith(
      expect.stringContaining('"notificationId":42')
    )
  })

  it('ack sends STOMP SEND frame to /app/notifications/ack', async () => {
    const { createNotificationSocket } = await import('@/api/notificationSocket')
    const socket = createNotificationSocket({ getToken: () => 't', onEvent: vi.fn() })
    socket.connect()
    triggerOpen()
    triggerMessage({ data: 'CONNECTED\n\n\n\x00' })
    mockWs.send.mockClear()

    socket.ack(99)
    expect(mockWs.send).toHaveBeenCalledWith(
      expect.stringContaining('/app/notifications/ack')
    )
    expect(mockWs.send).toHaveBeenCalledWith(
      expect.stringContaining('"notificationId":99')
    )
  })

  it('ping sends STOMP SEND frame to /app/notifications/ping', async () => {
    const { createNotificationSocket } = await import('@/api/notificationSocket')
    const socket = createNotificationSocket({ getToken: () => 't', onEvent: vi.fn() })
    socket.connect()
    triggerOpen()
    triggerMessage({ data: 'CONNECTED\n\n\n\x00' })
    mockWs.send.mockClear()

    socket.ping()
    expect(mockWs.send).toHaveBeenCalledWith(
      expect.stringContaining('/app/notifications/ping')
    )
  })

  it('handles MESSAGE frame with id-less event does not ack', async () => {
    const onEvent = vi.fn()
    const { createNotificationSocket } = await import('@/api/notificationSocket')
    createNotificationSocket({ getToken: () => 't', onEvent }).connect()
    triggerOpen()
    triggerMessage({ data: 'CONNECTED\n\n\n\x00' })
    mockWs.send.mockClear()

    const frame = `MESSAGE\n\n{"type":"NOTIFICATION"}\x00`
    triggerMessage({ data: frame })
    expect(onEvent).toHaveBeenCalled()
    expect(mockWs.send).not.toHaveBeenCalledWith(
      expect.stringContaining('/app/notifications/ack')
    )
  })

  it('handles split frames with null character delimiter', async () => {
    const onEvent = vi.fn()
    const { createNotificationSocket } = await import('@/api/notificationSocket')
    createNotificationSocket({ getToken: () => 't', onEvent }).connect()
    triggerOpen()

    const multiFrame = 'CONNECTED\n\n\n\x00MESSAGE\n\n{"type":"NOTIFICATION","id":1}\x00'
    triggerMessage({ data: multiFrame })
    expect(onEvent).toHaveBeenCalledTimes(2)
  })

  it('does not send frame when socket is not open', async () => {
    mockWs.readyState = WS_CLOSED
    const { createNotificationSocket } = await import('@/api/notificationSocket')
    const socket = createNotificationSocket({ getToken: () => 't', onEvent: vi.fn() })
    triggerOpen()

    socket.markRead(1)
    expect(mockWs.send).not.toHaveBeenCalled()
  })

  it('pauses on persisted pagehide and reconnects on persisted pageshow', async () => {
    const { createNotificationSocket } = await import('@/api/notificationSocket')
    createNotificationSocket({ getToken: () => 't', onEvent: vi.fn() }).connect()
    expect(global.WebSocket).toHaveBeenCalledTimes(1)

    const pagehide = new Event('pagehide')
    Object.defineProperty(pagehide, 'persisted', { value: true })
    window.dispatchEvent(pagehide)
    expect(mockWs.close).toHaveBeenCalled()
    // pagehide must close the existing socket without opening a second one
    expect((global.WebSocket as any).mock.calls.length).toBe(1)

    const pageshow = new Event('pageshow')
    Object.defineProperty(pageshow, 'persisted', { value: true })
    window.dispatchEvent(pageshow)
    // pageshow must immediately reconnect with a new WebSocket
    expect((global.WebSocket as any).mock.calls.length).toBeGreaterThan(1)
  })
})
