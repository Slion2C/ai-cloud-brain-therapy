import type { HealthAdvice, HealthTrendItem } from '@/types'
import { getJson, postJson } from '@/api/client'

type HealthAdvicePayload = Omit<HealthAdvice, 'dietAdvice' | 'exerciseAdvice' | 'lifestyleAdvice'> & {
  dietAdvice: string | string[]
  exerciseAdvice: string | string[]
  lifestyleAdvice: string | string[]
}
function normalizeAdvice(data: HealthAdvicePayload | null): HealthAdvice | null {
  if (!data) return null
  const text = (value: string | string[]) => Array.isArray(value) ? value.join('\n') : value
  return { ...data, dietAdvice:text(data.dietAdvice), exerciseAdvice:text(data.exerciseAdvice), lifestyleAdvice:text(data.lifestyleAdvice) }
}

export function useHealth() {
  async function getLatestAdvice(): Promise<HealthAdvice | null> {
    return normalizeAdvice(await getJson('/api/health-advice/latest'))
  }

  async function generateAdvice(focus?: string): Promise<HealthAdvice | null> {
    return normalizeAdvice(await postJson('/api/ai/health-advice/generate', { focus: focus || '' }))
  }

  async function getHealthTrend(params?: { metric?: string; from?: string; to?: string }): Promise<HealthTrendItem[]> {
    const query = new URLSearchParams()
    if (params?.metric) query.set('metric', params.metric)
    if (params?.from) query.set('from', params.from)
    if (params?.to) query.set('to', params.to)
    const suffix = query.toString() ? `?${query.toString()}` : ''
    const data = await getJson(`/api/patient/health-trend${suffix}`) as HealthTrendItem[]
    return data.map(item => ({
      ...item,
      date: item.measuredAt || item.date,
      metricValue: item.valueText ?? item.metricValue,
    }))
  }

  async function getHomeSummary() {
    return getJson('/api/patient/home/summary')
  }

  return { getLatestAdvice, generateAdvice, getHealthTrend, getHomeSummary }
}
