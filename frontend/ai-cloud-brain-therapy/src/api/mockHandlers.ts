/**
 * Mock 请求处理器注册表
 * 以 `METHOD /path` 为 key, 匹配 apiRequest 的请求并返回 Mock 数据
 */
import { mockAnalysis, triageSteps, mockDoctors, allDepts } from '@/mock/triage'
import { deptCategories, mockDoctorList } from '@/mock/appointment'

type MockHandler = (params?: any) => any

function delay(ms: number) {
  return new Promise(r => setTimeout(r, ms))
}

const handlers: Record<string, MockHandler> = {
  'POST /api/auth/captcha/send': async () => {
    await delay(500)
    return { data: { captchaToken: 'mock-captcha-token' } }
  },

  'POST /api/patient/login': async (body: any) => {
    await delay(800)
    return { data: { token: 'mock-token-' + Date.now(), patient: { id: 1, name: '测试患者', phone: body?.phone || '138****0000' } } }
  },

  'GET /api/patient/remember-password': async () => {
    await delay(200)
    return { data: { remembered: false } }
  },

  'POST /api/triage/submit': async () => {
    await delay(1000)
    return { data: { analysis: mockAnalysis, dept: '呼吸内科' } }
  },

  'GET /api/triage/result': async () => {
    await delay(800)
    return {
      data: {
        recommendedDepartment: { name: '呼吸内科' },
        reason: '根据您描述的症状，建议就诊呼吸内科。',
        riskLevel: 'low',
        suggestions: mockAnalysis,
        mockUsed: true,
      },
    }
  },

  'GET /api/departments/categories': async () => {
    await delay(300)
    return { data: deptCategories }
  },

  'GET /api/doctors': async (params?: any) => {
    await delay(300)
    if (params?.dept) return { data: mockDoctorList.filter((d: any) => d.dept === params.dept) }
    return { data: mockDoctorList }
  },

  'POST /api/registration': async (body: any) => {
    await delay(800)
    return { data: { id: 'apt-' + Date.now(), status: 'confirmed', ...body } }
  },

  'GET /api/registration/list': async () => {
    await delay(300)
    return { data: [] }
  },

  'GET /api/medical-record/list': async () => {
    await delay(300)
    return { data: [] }
  },

  'GET /api/prescription/list': async () => {
    await delay(300)
    return { data: [] }
  },

  'GET /api/exam-result/list': async () => {
    await delay(300)
    return { data: [] }
  },

  'GET /api/exam-result/detail/*': async () => {
    await delay(200)
    return { data: { id: '1', result: '正常', createdAt: new Date().toISOString() } }
  },

  'GET /api/lab-result/list': async () => {
    await delay(300)
    return { data: [] }
  },

  'GET /api/lab-result/detail/*': async () => {
    await delay(200)
    return { data: { id: '1', result: '正常', createdAt: new Date().toISOString() } }
  },

  'GET /api/department/list': async () => {
    await delay(300)
    return { data: deptCategories.flatMap(c => c.depts.map((d: any) => ({ id: d.name, name: d.name, description: d.sub }))) }
  },

  'GET /api/doctor/list': async () => {
    await delay(300)
    return { data: mockDoctorList }
  },

  'GET /api/registration/queue-estimate': async () => {
    await delay(200)
    return { data: { estimatedWait: '约 15 分钟', queueNumber: 3 } }
  },

  'POST /api/registration/create': async (body: any) => {
    await delay(800)
    return { data: { id: 'reg-' + Date.now(), status: 'PENDING', ...body } }
  },

  'GET /api/notifications': async () => {
    await delay(200)
    return { data: { messages: [], unreadCount: 0 } }
  },

  'GET /api/triage/steps': async () => {
    await delay(200)
    return { data: triageSteps }
  },

  'GET /api/depts': async () => {
    await delay(200)
    return { data: allDepts }
  },

  'POST /api/notifications/*': async () => {
    await delay(200)
    return { data: { success: true } }
  },

  'POST /api/health-advice/generate': async () => {
    await delay(1500)
    return { data: { advice: '建议保持规律作息，适当运动，均衡饮食。', createdAt: new Date().toISOString() } }
  },

  'GET /api/health-advice/latest': async () => {
    await delay(300)
    return { data: null }
  },
}

export function getMockHandler(method: string, path: string): MockHandler | undefined {
  const cleanPath = path.split('?')[0] // 去掉 query 参数
  const key = `${method} ${cleanPath}`
  // 精确匹配
  if (handlers[key]) return handlers[key]
  // 前缀匹配（支持动态路径如 /notifications/:id/read）
  for (const [hk, h] of Object.entries(handlers)) {
    const [hm, hp] = hk.split(' ')
    if (hm !== method) continue
    // 如果 handler key 以 * 结尾，匹配前缀
    if (hp.endsWith('/*') && cleanPath.startsWith(hp.slice(0, -1))) return h
  }
  return undefined
}
