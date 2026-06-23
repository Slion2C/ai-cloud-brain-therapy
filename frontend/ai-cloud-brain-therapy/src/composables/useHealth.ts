import { getJson, postJson } from '@/api/client'
import { streamPost } from '@/api/streamClient'
import type { StreamCallbacks } from '@/api/streamClient'

export function useHealth() {
  async function getLatestAdvice() {
    return getJson('/api/health-advice/latest')
  }

  async function generateAdvice() {
    return postJson('/api/ai/health-advice/generate', {})
  }

  /** 流式生成健康建议 */
  async function generateAdviceStream(
    focus: string,
    callbacks: StreamCallbacks,
  ) {
    return streamPost('/api/ai/health-advice/generate/stream', { focus }, callbacks)
  }

  return { getLatestAdvice, generateAdvice, generateAdviceStream }
}
