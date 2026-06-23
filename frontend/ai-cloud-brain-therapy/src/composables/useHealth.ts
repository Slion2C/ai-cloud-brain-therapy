import type { HealthAdvice, HealthTrendItem } from '@/types'
import { getJson, postJson } from '@/api/client'

export function useHealth() {
  async function getLatestAdvice(): Promise<HealthAdvice> {
    return getJson('/api/health-advice/latest')
  }

  async function generateAdvice(focus?: string): Promise<HealthAdvice> {
    return postJson('/api/ai/health-advice/generate', { focus: focus || '' })
  }

  async function getHealthTrend(): Promise<HealthTrendItem[]> {
    return getJson('/api/patient/health-trend')
  }

  async function getHomeSummary() {
    return getJson('/api/patient/home/summary')
  }

  return { getLatestAdvice, generateAdvice, getHealthTrend, getHomeSummary }
}
