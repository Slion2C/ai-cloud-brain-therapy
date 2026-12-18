import type { NotificationEvent } from './types'
import { redactSensitiveText } from './redaction'

const HEARTBEAT_INTERVAL_MS = 25000
const RECONNECT_DELAY_MS = 3000

export interface NotificationSocketOptions<TEvent extends NotificationEvent = NotificationEvent> {
  getToken: () => string | null | undefined
  onEvent?: (event: TEvent | ({ type: 'CONNECTED' } & Record<string, unknown>)) => void
  onError?: (error: unknown) => void
  getUrl?: () => string
  heartbeatIntervalMs?: number
  reconnectDelayMs?: number
  WebSocketImpl?: typeof WebSocket
}

export interface NotificationSocket {
  connect: () => void
  disconnect: () => void
  markRead: (notificationId: string | number) => void
  ack: (notificationId: string | number) => void
  ping: () => void
}

function defaultWsUrl(): string {
  const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
  return `${protocol}//${window.location.host}/ws/notifications`
}

export function createNotificationSocket<TEvent extends NotificationEvent = NotificationEvent>(
  options: NotificationSocketOptions<TEvent>,
): NotificationSocket {
  const heartbeatMs = options.heartbeatIntervalMs ?? HEARTBEAT_INTERVAL_MS
  const reconnectMs = options.reconnectDelayMs ?? RECONNECT_DELAY_MS
  const resolveUrl = options.getUrl ?? defaultWsUrl
  const getWebSocketCtor = (): typeof WebSocket => options.WebSocketImpl ?? WebSocket

  let socket: WebSocket | null = null
  let connected = false
  let reconnectTimer: ReturnType<typeof setTimeout> | null = null
  let heartbeatTimer: ReturnType<typeof setInterval> | null = null
  let subscriptionId = 1
  let shouldReconnect = true
  let pausedForCache = false

  function connect(): void {
    const token = options.getToken?.()
    if (!token || socket || pausedForCache) return
    shouldReconnect = true
    socket = new (getWebSocketCtor())(resolveUrl())
    socket.onopen = () => {
      sendFrame('CONNECT', {
        Authorization: `Bearer ${token}`,
        'accept-version': '1.2',
        'heart-beat': '10000,10000',
      })
    }
    socket.onmessage = (event: MessageEvent) => handleData(event.data)
    socket.onerror = () => options.onError?.(new Error('WebSocket error'))
    socket.onclose = () => {
      socket = null
      connected = false
      stopHeartbeat()
      if (shouldReconnect) scheduleReconnect()
    }
  }

  function disconnect(): void {
    shouldReconnect = false
    pausedForCache = false
    if (reconnectTimer) clearTimeout(reconnectTimer)
    reconnectTimer = null
    stopHeartbeat()
    window.removeEventListener('pagehide', handlePageHide)
    window.removeEventListener('pageshow', handlePageShow)
    if (socket && connected) sendFrame('DISCONNECT')
    socket?.close()
    socket = null
    connected = false
  }

  function scheduleReconnect(): void {
    if (reconnectTimer) clearTimeout(reconnectTimer)
    reconnectTimer = setTimeout(connect, reconnectMs)
  }

  function sendFrame(command: string, headers: Record<string, string> = {}, body = ''): void {
    if (!socket || socket.readyState !== getWebSocketCtor().OPEN) return
    const headerLines = Object.entries(headers).map(([key, value]) => `${key}:${value}`)
    socket.send(`${command}\n${headerLines.join('\n')}\n\n${body}\u0000`)
  }

  function send(destination: string, payload: Record<string, unknown> = {}): void {
    sendFrame('SEND', {
      destination,
      'content-type': 'application/json',
    }, JSON.stringify(payload))
  }

  function markRead(notificationId: string | number): void {
    send('/app/notifications/read', { notificationId })
  }

  function ack(notificationId: string | number): void {
    send('/app/notifications/ack', { notificationId })
  }

  function ping(): void {
    send('/app/notifications/ping', {})
  }

  function startHeartbeat(): void {
    stopHeartbeat()
    heartbeatTimer = setInterval(ping, heartbeatMs)
  }

  function stopHeartbeat(): void {
    if (heartbeatTimer) clearInterval(heartbeatTimer)
    heartbeatTimer = null
  }

  function handleData(data: unknown): void {
    String(data).split('\u0000').filter(Boolean).forEach(handleFrame)
  }

  function handleFrame(rawFrame: string): void {
    const [headerPart, body = ''] = rawFrame.split('\n\n')
    const lines = headerPart.split('\n')
    const command = lines.shift()
    if (command === 'CONNECTED') {
      connected = true
      sendFrame('SUBSCRIBE', {
        id: `notifications-${subscriptionId++}`,
        destination: '/user/queue/notifications',
        ack: 'auto',
      })
      startHeartbeat()
      options.onEvent?.({ type: 'CONNECTED' })
      return
    }
    if (command === 'MESSAGE') {
      try {
        const event = JSON.parse(body) as TEvent
        options.onEvent?.(event)
        if (event?.id !== undefined && event.type === 'NOTIFICATION') ack(event.id)
      } catch (error) {
        options.onError?.(error)
      }
      return
    }
    if (command === 'ERROR') {
      options.onError?.(new Error(redactSensitiveText(body || 'WebSocket 通知连接错误')))
    }
  }

  function handlePageHide(event: PageTransitionEvent): void {
    if (!event.persisted) return
    pausedForCache = true
    if (reconnectTimer) clearTimeout(reconnectTimer)
    reconnectTimer = null
    stopHeartbeat()
    if (socket) {
      socket.onclose = null
      socket.onerror = null
      socket.close(1000)
    }
    socket = null
    connected = false
  }

  function handlePageShow(event: PageTransitionEvent): void {
    if (!event.persisted) return
    pausedForCache = false
    if (shouldReconnect) connect()
  }

  window.addEventListener('pagehide', handlePageHide)
  window.addEventListener('pageshow', handlePageShow)

  return { connect, disconnect, markRead, ack, ping }
}
