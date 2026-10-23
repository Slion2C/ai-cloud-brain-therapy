import { ref } from 'vue'
import type { CompanionPlan, CompanionPlanRequest } from '@/types'
import { postJson } from '@/api/client'

/**
 * 患者端健康副驾：把一次生成拆成独立的组合式能力，方便首页或未来小组件复用。
 */
export function useCompanion() {
  const plan = ref<CompanionPlan | null>(null)
  const loading = ref(false)
  const error = ref<string | null>(null)

  async function generatePlan(request: CompanionPlanRequest = {}) {
    loading.value = true
    error.value = null
    try {
      plan.value = await postJson('/api/ai/patient/companion/plan', request)
      return plan.value
    } catch (err: any) {
      error.value = err?.message || '健康副驾暂时无法生成计划'
      throw err
    } finally {
      loading.value = false
    }
  }

  return { plan, loading, error, generatePlan }
}

