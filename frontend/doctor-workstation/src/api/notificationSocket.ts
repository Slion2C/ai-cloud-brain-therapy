// @ts-nocheck
﻿const HEARTBEAT_INTERVAL_MS = 25000
const RECONNECT_DELAY_MS = 3000

function apiBaseToWsUrl() {
  const apiBase = import.meta.env.VITE_API_BASE_URL
  if (apiBase) return apiBase.replace(/^http/, 'ws') + '/ws/notifications'
  const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
  return `${protocol}//${window.location.host}/ws/notifications`
}

export function createNotificationSocket({ getToken, onEvent, onError }) {
  let socket = null
  let connected = false
  let reconnectTimer = null
  let heartbeatTimer = null
  let subscriptionId = 1
  let shouldReconnect = true

  function connect() {
    const token = getToken?.()
    if (!token || socket) return
    shouldReconnect = true
    socket = new WebSocket(apiBaseToWsUrl())
    socket.onopen = () => {
      sendFrame('CONNECT', {
        Authorization: `Bearer ${token}`,
        'accept-version': '1.2',
        'heart-beat': '10000,10000'
      })
    }
    socket.onmessage = event => handleData(event.data)
    socket.onerror = error => onError?.(error)
    socket.onclose = () => {
      socket = null
      connected = false
      stopHeartbeat()
      if (shouldReconnect) scheduleReconnect()
    }
  }

  function disconnect() {
    shouldReconnect = false
    clearTimeout(reconnectTimer)
    stopHeartbeat()
    if (socket && connected) sendFrame('DISCONNECT')
    socket?.close()
    socket = null
    connected = false
  }

  function scheduleReconnect() {
    clearTimeout(reconnectTimer)
    reconnectTimer = setTimeout(connect, RECONNECT_DELAY_MS)
  }

  function sendFrame(command, headers = {}, body = '') {
    if (!socket || socket.readyState !== WebSocket.OPEN) return
    const headerLines = Object.entries(headers).map(([key, value]) => `${key}:${value}`)
    socket.send(`${command}\n${headerLines.join('\n')}\n\n${body}\u0000`)
  }

  function send(destination, payload = {}) {
    sendFrame('SEND', {
      destination,
      'content-type': 'application/json'
    }, JSON.stringify(payload))
  }

  function markRead(notificationId) {
    send('/app/notifications/read', { notificationId })
  }

  function ack(notificationId) {
    send('/app/notifications/ack', { notificationId })
  }

  function ping() {
    send('/app/notifications/ping', {})
  }

  function startHeartbeat() {
    stopHeartbeat()
    heartbeatTimer = setInterval(ping, HEARTBEAT_INTERVAL_MS)
  }

  function stopHeartbeat() {
    clearInterval(heartbeatTimer)
    heartbeatTimer = null
  }

  function handleData(data) {
    String(data).split('\u0000').filter(Boolean).forEach(handleFrame)
  }

  function handleFrame(rawFrame) {
    const [headerPart, body = ''] = rawFrame.split('\n\n')
    const lines = headerPart.split('\n')
    const command = lines.shift()
    if (command === 'CONNECTED') {
      connected = true
      sendFrame('SUBSCRIBE', {
        id: `notifications-${subscriptionId++}`,
        destination: '/user/queue/notifications',
        ack: 'auto'
      })
      startHeartbeat()
      onEvent?.({ type: 'CONNECTED' })
      return
    }
    if (command === 'MESSAGE') {
      try {
        const event = JSON.parse(body)
        onEvent?.(event)
        if (event?.id && event.type === 'NOTIFICATION') ack(event.id)
      } catch (error) {
        onError?.(error)
      }
      return
    }
    if (command === 'ERROR') {
      onError?.(new Error(body || 'WebSocket 通知连接错误'))
    }
  }

  return { connect, disconnect, markRead, ack, ping }
}
