import { ref } from 'vue'
import type { AiExtractResult, Message } from '@/types'

/**
 * Mock AI 提取：基于关键词从对话中提取结构化字段。
 * 1.5-2.5s 随机延迟模拟网络/推理。
 */
function extract(messages: Message[]): AiExtractResult {
  const patientTexts = messages.filter(m => m.sender === 'patient').map(m => m.text)
  const allTexts = messages.map(m => m.text)

  const chiefComplaint = patientTexts[0] || ''
  const presentHistory = patientTexts.slice(0, 3).join('；') || ''
  const pastHistory =
    patientTexts.find(t => /过敏|手术|糖尿病|高血压|病史|梗死|脑梗|胃出血|不能/.test(t)) || '无明显既往史'
  const physicalExam =
    allTexts.find(t => /BP|血压|\bT |心率|HR|神经系统|查体|听诊/.test(t)) || '生命体征平稳'

  return {
    chiefComplaint: chiefComplaint || '未提取到 — 请医生手动补充',
    presentHistory: presentHistory || '未提取到 — 请医生手动补充',
    pastHistory,
    physicalExam: physicalExam || '未提取到 — 请医生手动补充',
    diagnosis: '基于对话生成（Mock）— 待医生确认',
  }
}

const generating = ref(false)
const draft = ref<AiExtractResult | null>(null)
const error = ref<string | null>(null)

export function useAiRecord() {
  async function generate(messages: Message[]): Promise<AiExtractResult | null> {
    generating.value = true
    error.value = null
    draft.value = null

    const delay = 1500 + Math.random() * 1000 // 1.5-2.5s
    await new Promise(r => setTimeout(r, delay))

    try {
      draft.value = extract(messages)
    } catch (e) {
      error.value = '提取失败：' + (e as Error).message
      console.warn('[useAiRecord] extract failed', e)
    } finally {
      generating.value = false
    }
    return draft.value
  }

  function reset(): void {
    generating.value = false
    draft.value = null
    error.value = null
  }

  return { generating, draft, error, generate, reset }
}
