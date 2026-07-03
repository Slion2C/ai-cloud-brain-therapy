import { ref } from 'vue'
import type {
  TriageMessage,
  ConsultChatResponse,
  ConsultChatRequest,
  TriageConsultResponse,
  TriageResult,
  Doctor,
  SseEvent,
} from '@/types'
import { getJson, postJson, streamJson } from '@/api/client'

export function useTriage() {
  const messages = ref<TriageMessage[]>([])
  const loading = ref(false)
  const error = ref<string | null>(null)
  const isWaiting = ref(false)
  const isCompleted = ref(false)
  const aiStatus = ref<'online' | 'generating' | 'error'>('online')
  const sessionId = ref(generateSessionId())
  const draftTriageId = ref<number | null>(null)
  const currentTriageResult = ref<TriageResult | null>(null)
  /** 当前正在流式输出的消息 ID，用于渐进式更新内容 */
  const streamingMsgId = ref<number | null>(null)

  function generateSessionId(): string {
    return 'tri_' + Date.now().toString(36) + '_' + Math.random().toString(36).substr(2, 6)
  }

  function reset() {
    messages.value = []
    loading.value = false
    error.value = null
    isWaiting.value = false
    isCompleted.value = false
    aiStatus.value = 'online'
    sessionId.value = generateSessionId()
    draftTriageId.value = null
    currentTriageResult.value = null
    streamingMsgId.value = null
  }

  function addMessage(type: 'user' | 'ai', content: string, extras?: Record<string, any>) {
    messages.value.push({ type, content, extras, id: messages.value.length })
  }

  /** 按 doctorId 或医生名称查找详情 */
  async function fetchDoctorDetail(response: ConsultChatResponse): Promise<Doctor | null> {
    try {
      // 优先用 doctorId 查详情接口
      if (response.doctorId) {
        const detail: Doctor | null = await getJson(`/api/doctor/${response.doctorId}`)
        if (detail) return detail
      }
      // 降级：从列表按名称匹配
      const list: Doctor[] = await getJson('/api/doctor/list')
      return list.find(d => d.name === response.recommendedDoctor) || null
    } catch {
      return null // 非关键路径，静默失败
    }
  }

  async function consultChat(message: string, answers?: Array<{ question: string; answer: string }>) {
    isWaiting.value = true
    aiStatus.value = 'generating'
    error.value = null

    addMessage('user', message)

    const request: ConsultChatRequest = {
      sessionId: sessionId.value,
      message,
    }
    if (answers && answers.length > 0) {
      request.answers = answers
    }

    try {
      // 使用流式 API
      const response: ConsultChatResponse = await consultChatStream(request)
      sessionId.value = response.sessionId || sessionId.value

      if (response.draftTriageId) {
        draftTriageId.value = response.draftTriageId
      }

      // 用 doctorId 或医生名称查询详情补全医生名片
      let doctorDetail: Doctor | null = null
      if (response.doctorId || response.recommendedDoctor) {
        doctorDetail = await fetchDoctorDetail(response)
      }

      // 更新 AI 消息 extras（医生名片信息在流式过程中已添加占位，这里补全）
      const aiMsg = messages.value.find(m => m.id === streamingMsgId.value)
      if (aiMsg) {
        aiMsg.extras = {
          draftTriageId: response.draftTriageId,
          recommendedDepartment: response.recommendedDepartment,
          recommendedDoctor: response.recommendedDoctor,
          riskLevel: response.riskLevel,
          evidence: response.evidence,
          modelUsed: response.modelUsed,
          mockUsed: response.mockUsed,
          // 医生详情（来自 /api/doctor/list）
          doctorId: doctorDetail?.doctorId,
          doctorTitle: doctorDetail?.title,
          doctorSpecialty: doctorDetail?.specialty,
          doctorAvailable: doctorDetail?.available,
          doctorQueueCount: doctorDetail?.queueCount,
          doctorEstimatedWait: doctorDetail?.estimatedWaitMinutes,
          doctorTimeSlots: doctorDetail?.timeSlots,
        }
      }

      aiStatus.value = 'online'
      isCompleted.value = response.completed === true
      streamingMsgId.value = null

      return response
    } catch (e: any) {
      aiStatus.value = 'error'
      error.value = e.message || 'AI 分诊接口调用失败'
      // 如果流式消息为空，添加错误消息
      if (streamingMsgId.value === null) {
        addMessage('ai', error.value || 'AI 分诊接口调用失败', { statusBadge: { type: 'error', text: '生成失败' } })
      } else {
        const aiMsg = messages.value.find(m => m.id === streamingMsgId.value)
        if (aiMsg && !aiMsg.content) {
          aiMsg.content = error.value || 'AI 分诊接口调用失败'
        }
      }
      streamingMsgId.value = null
      throw e
    } finally {
      isWaiting.value = false
    }
  }

  /**
   * 流式分诊对话：调用 SSE 接口，渐进式更新 AI 消息内容
   */
  async function consultChatStream(request: ConsultChatRequest): Promise<ConsultChatResponse> {
    // 先添加一条空的 AI 消息，后续逐步填充
    const msgId = messages.value.length
    streamingMsgId.value = msgId
    messages.value.push({
      id: msgId,
      type: 'ai',
      content: '',
      extras: { streaming: true },
    })

    let fullContent = ''
    let finalData: any = null

    await streamJson(
      '/api/ai/consult/chat/stream',
      request,
      (event: SseEvent) => {
        if (event.event === 'start') {
          // 可以展示初始提示
          const parsed = tryParseJson(event.data)
          if (parsed?.text) {
            const aiMsg = messages.value.find(m => m.id === msgId)
            if (aiMsg) aiMsg.content = parsed.text
            fullContent = parsed.text
          }
        } else if (event.event === 'delta') {
          const parsed = tryParseJson(event.data)
          if (parsed?.text) {
            fullContent += parsed.text
            const aiMsg = messages.value.find(m => m.id === msgId)
            if (aiMsg) aiMsg.content = fullContent
          }
        } else if (event.event === 'final') {
          const parsed = tryParseJson(event.data)
          if (parsed?.data) {
            finalData = parsed.data
          } else if (parsed?.code === 200 && parsed.data) {
            finalData = parsed.data
          }
          const aiMsg = messages.value.find(m => m.id === msgId)
          if (aiMsg) {
            aiMsg.extras = { ...aiMsg.extras, streaming: false }
          }
        }
      },
      (err: Error) => {
        console.error('分诊流式请求失败:', err)
      },
    )

    if (!finalData) {
      throw new Error('分诊响应异常：未收到完整结果')
    }

    // 确保最终内容已更新
    const aiMsg = messages.value.find(m => m.id === msgId)
    if (aiMsg && fullContent) {
      aiMsg.content = fullContent
    }
    // final 事件的 reply 可能更完整，用于覆盖
    if (finalData.reply) {
      if (aiMsg) aiMsg.content = finalData.reply
    }

    return finalData as ConsultChatResponse
  }

  function tryParseJson(text: string): any {
    try { return JSON.parse(text) } catch { return null }
  }

  async function confirmTriage(draftId: number | string): Promise<TriageConsultResponse> {
    isWaiting.value = true
    try {
      const result: TriageConsultResponse = await postJson('/api/triage/consult', { draftTriageId: Number(draftId) })
      currentTriageResult.value = result as unknown as TriageResult
      return result
    } catch (e: any) {
      error.value = e.message || '分诊结果确认失败'
      throw e
    } finally {
      isWaiting.value = false
    }
  }

  async function getTriageResult(triageId: string | number): Promise<TriageResult> {
    const result: TriageResult = await getJson(`/api/triage/result/${triageId}`)
    currentTriageResult.value = result
    return result
  }

  return {
    messages,
    loading,
    error,
    isWaiting,
    isCompleted,
    aiStatus,
    sessionId,
    draftTriageId,
    currentTriageResult,
    addMessage,
    consultChat,
    confirmTriage,
    getTriageResult,
    reset,
  }
}
