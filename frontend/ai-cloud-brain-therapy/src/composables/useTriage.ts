import { ref } from 'vue'
import type { TriageMessage, TriageStep } from '@/types'
import { getJson, postJson } from '@/api/client'
import { streamPost } from '@/api/streamClient'
import type { StreamCallbacks } from '@/api/streamClient'

export function useTriage() {
  const triageSteps = ref<TriageStep[]>([])
  const allDepts = ref<string[]>([])
  const loading = ref(true)
  const error = ref(false)
  const currentStep = ref(0)
  const userAnswers = ref<Record<string, string>>({})
  const isWaiting = ref(false)
  const isCompleted = ref(false)
  const aiStatus = ref<'online' | 'generating'>('online')
  const messages = ref<TriageMessage[]>([])

  async function init() {
    loading.value = true
    try {
      const [steps, depts] = await Promise.all([
        getJson('/api/triage/steps'),
        getJson('/api/depts'),
      ])
      triageSteps.value = steps || []
      allDepts.value = depts || []
    } catch {
      error.value = true
    } finally {
      loading.value = false
    }
  }

  function generateSessionId(): string {
    return 'tri_' + Date.now().toString(36) + '_' + Math.random().toString(36).substr(2, 6)
  }

  const sessionId = generateSessionId()

  function addMessage(type: 'user' | 'ai', content: string, extras?: Record<string, any>) {
    messages.value.push({ type, content, extras, id: messages.value.length })
  }

  function recordAnswer(answer: string): Promise<void> {
    const step = triageSteps.value[currentStep.value]
    userAnswers.value[step.id] = String(answer)
    addMessage('user', String(answer))

    isWaiting.value = true
    aiStatus.value = 'generating'

    return new Promise((resolve) => {
      const delay = 800 + Math.random() * 800
      setTimeout(() => {
        currentStep.value++
        aiStatus.value = 'online'

        if (currentStep.value >= triageSteps.value.length) {
          isCompleted.value = true
          addMessage('ai', '✅ 分诊信息收集完成！正在生成分诊报告…', {
            statusBadge: { type: 'success', text: '分诊完成' },
          })
        } else {
          askQuestion(currentStep.value)
        }

        isWaiting.value = false
        resolve()
      }, delay)
    })
  }

  function askQuestion(stepIndex: number) {
    if (stepIndex >= triageSteps.value.length) return
    const step = triageSteps.value[stepIndex]
    const extras: Record<string, any> = {}
    if (step.suggestions && !step.painSelector) extras.suggestions = step.suggestions
    if (step.painSelector) extras.painSelector = true
    addMessage('ai', step.question, extras)
  }

  async function submitTriage(answers: Record<string, string>) {
    return postJson('/api/triage/submit', answers)
  }

  async function getTriageResult(triageId: string) {
    return getJson(`/api/triage/result/${triageId}`)
  }

  async function consultChat(sessionId: string, message: string) {
    return postJson('/api/ai/consult/chat', { sessionId, message })
  }

  /** 流式 AI 分诊对话 */
  async function consultChatStream(
    sessionId: string,
    message: string,
    callbacks: StreamCallbacks,
  ) {
    return streamPost('/api/ai/consult/chat/stream', { sessionId, message }, callbacks)
  }

  async function confirmTriage(draftTriageId: string) {
    return postJson('/api/triage/consult', { draftTriageId })
  }

  function startTriage() {
    setTimeout(() => { askQuestion(0) }, 300)
  }

  function finishTriage(): Record<string, string> {
    return userAnswers.value
  }

  return {
    triageSteps, allDepts, loading, error,
    currentStep, userAnswers, isWaiting, isCompleted, aiStatus, messages,
    sessionId, addMessage, recordAnswer, askQuestion, startTriage, finishTriage,
    init, submitTriage, getTriageResult, consultChat, consultChatStream, confirmTriage,
  }
}
