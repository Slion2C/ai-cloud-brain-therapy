interface NotificationSocketOptions {
  getToken: () => string | null
  onEvent: (event: any) => void
  onError?: (error: any) => void
}

interface NotificationSocket {
  connect: () => void
  disconnect: () => void
  markRead: (id: number | string) => void
}

export function createNotificationSocket(options: NotificationSocketOptions): NotificationSocket
