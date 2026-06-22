import { getJson, postJson } from '@/api/client'

export function useHealth() {
  async function getLatestAdvice() {
    return getJson('/api/health-advice/latest')
  }

  async function generateAdvice() {
    return postJson('/api/ai/health-advice/generate', {})
  }

  return { getLatestAdvice, generateAdvice }
}
