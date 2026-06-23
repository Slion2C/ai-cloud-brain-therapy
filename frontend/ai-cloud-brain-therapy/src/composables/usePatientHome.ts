import { ref } from 'vue'
import { getJson } from '@/api/client'
import type { HomeSummary, HealthTrend } from '@/types'

export function usePatientHome() {
  const loading = ref(false)
  const error = ref(false)
  const homeSummary = ref<HomeSummary | null>(null)
  const healthTrends = ref<HealthTrend[]>([])

  async function fetchHomeData() {
    loading.value = true
    error.value = false
    try {
      const [summary, trends] = await Promise.all([
        getJson('/api/patient/home/summary'),
        getJson('/api/patient/health-trend'),
      ])
      homeSummary.value = summary
      healthTrends.value = trends || []
    } catch {
      error.value = true
    } finally {
      loading.value = false
    }
  }

  return {
    loading,
    error,
    homeSummary,
    healthTrends,
    fetchHomeData,
  }
}
