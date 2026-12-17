import {
  createNotificationSocket as createSharedNotificationSocket,
  type NotificationEvent,
  type NotificationSocket,
  type NotificationSocketOptions as SharedNotificationSocketOptions,
} from '@cloud-brain/http-core'

export type { NotificationSocket, NotificationEvent }

export interface DoctorNotificationSocketOptions extends SharedNotificationSocketOptions<NotificationEvent> {
  getToken: () => string | null | undefined
  onEvent?: (event: any) => void
  onError?: (error: any) => void
}

function apiBaseToWsUrl(): string {
  const apiBase = import.meta.env.VITE_API_BASE_URL
  if (apiBase) return apiBase.replace(/^http/, 'ws') + '/ws/notifications'
  const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
  return `${protocol}//${window.location.host}/ws/notifications`
}

export function createNotificationSocket(options: DoctorNotificationSocketOptions): NotificationSocket {
  return createSharedNotificationSocket({
    ...options,
    getUrl: apiBaseToWsUrl,
  })
}
