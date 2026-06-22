/**
 * 医生工作站 Mock 处理器注册表
 */
import { config } from '@/config'

type MockHandler = (params?: any) => any

function delay(ms: number) {
  return new Promise(r => setTimeout(r, ms))
}

const handlers: Record<string, MockHandler> = {
  'POST /api/doctor/login': async () => {
    await delay(500)
    return { data: { doctor: { id: 1, name: '张明远', roleId: 'doctor' }, token: 'mock-doctor-token' } }
  },

  'GET /api/doctor/workbench': async () => {
    await delay(300)
    return { data: { todayCount: 12, pendingCount: 5, completedCount: 7 } }
  },

  'GET /api/doctor/patient-queue': async () => {
    await delay(300)
    return { data: [] }
  },

  'GET /api/doctor/exam-orders': async () => {
    await delay(300)
    return { data: [] }
  },

  'GET /api/doctor/lab-orders': async () => {
    await delay(300)
    return { data: [] }
  },
}

export function getMockHandler(method: string, path: string): MockHandler | undefined {
  const cleanPath = path.split('?')[0]
  const key = `${method} ${cleanPath}`
  if (handlers[key]) return handlers[key]
  for (const [hk, h] of Object.entries(handlers)) {
    const [hm, hp] = hk.split(' ')
    if (hm !== method) continue
    if (hp.endsWith('/*') && cleanPath.startsWith(hp.slice(0, -1))) return h
  }
  return undefined
}
