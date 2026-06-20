export function getPatientToken(): string | null
export function savePatientSession(loginData: Record<string, any>): void
export function clearPatientSession(): void
export function postJson(path: string, body?: Record<string, any>): Promise<any>
export function getJson(path: string): Promise<any>
export function fetchNotifications(): Promise<any>
export function markNotificationRead(notificationId: number | string): Promise<any>
