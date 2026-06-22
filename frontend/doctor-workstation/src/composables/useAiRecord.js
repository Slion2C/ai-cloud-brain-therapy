import { ref } from 'vue'

/**
 * Mock AI 提取：基于关键词从对话中提取结构化字段。
 * 1.5-2.5s 随机延迟模拟网络/推理。
 *
 * 每个字段返回 { value, evidence: [msgIndex] }，evidence 引用源消息的索引。
 * 这样医生在抽屉里能看到"这条主诉来自第几条消息"，增强可解释性。
 */
function extractField(value, evidence) {
  return { value: value || '未提取到 — 请医生手动补充', evidence: evidence || [] }
}

function extract(messages) {
  const patientMsgs = messages
    .map((m, idx) => ({ text: m.text, sender: m.sender, idx }))
    .filter(m => m.sender === 'patient')

  // 主诉: 第一条患者消息
  const chief = patientMsgs[0]
  const chiefComplaint = extractField(
    chief?.text,
    chief ? [chief.idx] : [],
  )

  // 现病史: 前 3 条患者消息拼接
  const presentSources = patientMsgs.slice(0, 3)
  const presentHistory = extractField(
    presentSources.map(m => m.text).join('；'),
    presentSources.map(m => m.idx),
  )

  // 既往史: 包含关键词的患者消息
  const pastSrc = patientMsgs.find(m => /过敏|手术|糖尿病|高血压|病史|梗死|脑梗|胃出血|不能/.test(m.text))
  const pastHistory = extractField(
    pastSrc ? pastSrc.text : '无明显既往史',
    pastSrc ? [pastSrc.idx] : [],
  )

  // 体格检查: 包含检查关键词的任一消息
  const physSrc = messages
    .map((m, idx) => ({ text: m.text, idx }))
    .find(m => /BP|血压|\bT |心率|HR|神经系统|查体|听诊/.test(m.text))
  const physicalExam = extractField(
    physSrc ? physSrc.text : '生命体征平稳',
    physSrc ? [physSrc.idx] : [],
  )

  // 诊断: 综合所有可用字段
  const diagnosis = extractField(
    '基于对话生成（Mock）— 待医生确认',
    [],
  )

  return {
    chiefComplaint,
    presentHistory,
    pastHistory,
    physicalExam,
    diagnosis,
  }
}

const generating = ref(false)
const draft = ref(null)
const error = ref(null)

export function useAiRecord() {
  async function generate(messages) {
    generating.value = true
    error.value = null
    draft.value = null

    const delay = 1500 + Math.random() * 1000 // 1.5-2.5s
    await new Promise(r => setTimeout(r, delay))

    try {
      draft.value = extract(messages)
    } catch (e) {
      error.value = '提取失败：' + e.message
      console.warn('[useAiRecord] extract failed', e)
    } finally {
      generating.value = false
    }
    return draft.value
  }

  function reset() {
    generating.value = false
    draft.value = null
    error.value = null
  }

  return { generating, draft, error, generate, reset }
}
