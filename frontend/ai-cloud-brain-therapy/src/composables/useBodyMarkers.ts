import { apiRequest } from '@/api/client'
import { config } from '@/config'
import type { AnatomyPart, BodyMarker, BodyMarkerInput, MarkerAudit } from '@/body-anatomy/types'
async function request<T>(path: string, body?: unknown, method = body === undefined ? 'GET' : 'POST'): Promise<T> {
  if (config.useMock) throw new Error('人体标记需要连接真实后端，模拟模式不保存就诊标记。')
  return apiRequest(path, { method, ...(body === undefined ? {} : { body: JSON.stringify(body) }) })
}
export function useBodyMarkers() {
  return {
    catalog: () => request<AnatomyPart[]>('/api/body-anatomy/catalog'),
    list: (id: string | number) => request<BodyMarker[]>(`/api/body-markers/registration/${id}`),
    create: (id: string | number, input: BodyMarkerInput) => request<BodyMarker>(`/api/body-markers/registration/${id}/patient-submissions`, input),
    update: (id: number, input: BodyMarkerInput) => request<BodyMarker>(`/api/body-markers/${id}`, input, 'PUT'),
    review: (id: number, action: 'CONFIRM' | 'RETURN', reason = '') => request<BodyMarker>(`/api/body-markers/${id}/review`, { action, reason }),
    remove: (id: number) => request<void>(`/api/body-markers/${id}`, undefined, 'DELETE'),
    history: (id: number) => request<MarkerAudit[]>(`/api/body-markers/${id}/history`),
  }
}
