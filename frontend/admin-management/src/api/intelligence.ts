import { apiRequest } from './client'

export const sceneNames = { OVERVIEW: '运营概览', SCHEDULES: '排班分析', DRUGS: '药品库存', PRESCRIPTIONS: '处方风险', VISITS: '门诊趋势' } as const
export type Scene = keyof typeof sceneNames
export interface Scope { scene: Scene; startDate: string; endDate: string; departmentId?: number }
export interface Insight { id: string; scene: Scene; title: string; evidence: string; actionPath: string; decision: string; createdAt: string; taskId?: string }
export interface Task { id: string; insightId: string; title: string; evidence: string; actionPath: string; ownerId: number; ownerName: string; dueDate: string; status: string; resultNote: string; version: number; createdAt: string; updatedAt: string }
export interface Series { name: string; data: number[] }
export interface Chart { labels: string[]; series: Series[] }
export interface Report { scene: Scene; startDate: string; endDate: string; generatedAt: string; facts: { overview?: Record<string, number>; pharmacy?: Record<string, unknown>; prescriptions?: Record<string, number>; trend?: Chart; riskChart?: Chart; forecast?: { status: string; message: string; points: { date: string; value: number }[] }; capacity?: number; booked?: number }; limitations: string[]; insights: Insight[] }
export interface Answer { text: string; modelUsed: boolean; model?: string; status: string }
export interface SceneConfig { scene: Scene; enabled: boolean; instruction: string; revision: number }
export interface Admin { adminAccountId: number; name: string; username: string; enabled: boolean }
export async function requestData<T>(method: string, path: string, body?: Record<string, unknown>, timeout = 15000): Promise<T> {
  const response = await apiRequest<T>(method, path, body, timeout)
  if (response.code !== 200 || response.data === undefined) throw new Error(response.message || '服务未返回有效数据')
  return response.data
}
export const intelligence = <T>(path: string, body?: Record<string, unknown>) => requestData<T>(body ? 'POST' : 'GET', `/api/admin/intelligence${path}`, body, path === '/explain' || path.includes('/knowledge-updates') ? 120000 : 30000)
export const getReport = (scope: Scope) => intelligence<Report>('/report', { ...scope })
export const explain = (scope: Scope, question: string) => intelligence<Answer>('/explain', { scope, question })
export function localDate(date = new Date()): string { return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}` }
export function defaultScope(scene: Scene): Scope { const end = new Date(); const start = new Date(end); start.setDate(start.getDate() - 29); return { scene, startDate: localDate(start), endDate: localDate(end) } }
export const taskNames: Record<string, string> = { PENDING: '待处理', IN_PROGRESS: '处理中', REVIEW: '待验收', COMPLETED: '已完成', CANCELLED: '已取消' }
export const nextStates: Record<string, string[]> = { PENDING: ['IN_PROGRESS', 'CANCELLED'], IN_PROGRESS: ['REVIEW', 'CANCELLED'], REVIEW: ['COMPLETED', 'IN_PROGRESS'], COMPLETED: [], CANCELLED: [] }
export const formatMetric = (value: unknown, suffix = '') => typeof value === 'number' && Number.isFinite(value) ? `${Number.isInteger(value) ? value : value.toFixed(1)}${suffix}` : '—'
