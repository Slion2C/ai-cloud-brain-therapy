import { ref } from 'vue'
import type { TriageStep, DoctorCard, TriageMessage } from '@/types'

export const triageSteps: TriageStep[] = [
  { id: 'symptom', label: '主要症状', question: '您好，我是 AI 分诊助手。\n\n请描述您最主要的症状或不适，例如：\n\n• 头痛、发烧、咳嗽\n• 腹痛、恶心、腹泻\n• 胸闷、心悸、气短\n• 关节疼痛、皮疹', suggestions: ['头痛', '发烧', '咳嗽', '腹痛', '胸闷', '头晕', '皮疹', '关节痛'] },
  { id: 'duration', label: '持续时间', question: '这些症状持续了多久？\n\n请选择最接近的时间范围：', suggestions: ['1 天以内', '2-3 天', '一周左右', '两周以上', '一个月以上'] },
  { id: 'age', label: '年龄', question: '请问您的年龄范围是？', suggestions: ['0-12 岁', '13-17 岁', '18-35 岁', '36-55 岁', '56-70 岁', '70 岁以上'], freeform: true },
  { id: 'gender', label: '性别', question: '请问您的性别是？', suggestions: ['男', '女'] },
  { id: 'medicalHistory', label: '既往病史', question: '您是否有以下慢性病史或既往病史？\n\n（可多选，没有请选"无"）', suggestions: ['高血压', '糖尿病', '心脏病', '无特殊病史'], freeform: true },
  { id: 'allergies', label: '过敏史', question: '您是否有已知的药物或食物过敏史？\n\n（没有请选"无"）', suggestions: ['青霉素过敏', '磺胺过敏', '花粉过敏', '无过敏史'], freeform: true },
  { id: 'medications', label: '当前用药', question: '您目前是否正在服用任何药物？\n\n（没有请选"无"）', suggestions: ['降压药', '降糖药', '抗生素', '中药/中成药', '无'], freeform: true },
  { id: 'fever', label: '发热情况', question: '您最近是否有发热？如果方便请说明体温：', suggestions: ['36℃-37℃（正常）', '37.3℃-38℃（低热）', '38℃-39℃（中等发热）', '39℃以上（高热）', '未测量'] },
  { id: 'painLevel', label: '疼痛等级', question: '请评估您的不适程度（0 为无不适，10 为最剧烈的疼痛）：\n\n请点击下方的数字选择：', painSelector: true },
]

export const mockDoctors: DoctorCard[] = [
  { name: '李敏', title: '副主任医师', dept: '呼吸内科', tags: ['呼吸道感染', '慢性咳嗽', '哮喘'], rating: 4.8, years: 18, available: 3 },
  { name: '张明华', title: '主任医师', dept: '呼吸内科', tags: ['肺部疾病', '支气管镜', '肺癌筛查'], rating: 4.9, years: 25, available: 1 },
  { name: '王丽', title: '主治医师', dept: '呼吸内科', tags: ['感冒发热', '咽炎', '支气管炎'], rating: 4.6, years: 10, available: 5 },
  { name: '陈建国', title: '主任医师', dept: '消化内科', tags: ['胃肠镜', '肝胆疾病'], rating: 4.7, years: 22, available: 2 },
  { name: '刘芳', title: '副主任医师', dept: '消化内科', tags: ['胃炎', '肠易激'], rating: 4.5, years: 15, available: 4 },
  { name: '赵强', title: '主治医师', dept: '心血管内科', tags: ['高血压', '冠心病'], rating: 4.8, years: 12, available: 3 },
  { name: '孙静', title: '副主任医师', dept: '心血管内科', tags: ['心律不齐', '心衰'], rating: 4.6, years: 16, available: 2 },
  { name: '周伟', title: '主治医师', dept: '神经内科', tags: ['头痛', '失眠'], rating: 4.4, years: 8, available: 5 },
  { name: '吴晓', title: '主任医师', dept: '儿科', tags: ['儿童发热', '呼吸道'], rating: 4.9, years: 28, available: 1 },
  { name: '郑丽华', title: '副主任医师', dept: '妇科', tags: ['妇科炎症', '月经不调'], rating: 4.7, years: 20, available: 3 },
]

export const allDepts: string[] = [
  '呼吸内科', '消化内科', '心血管内科', '神经内科',
  '内分泌科', '儿科', '妇科', '骨科',
  '眼科', '耳鼻喉科', '皮肤科', '泌尿外科',
  '普外科', '精神科', '口腔科', '急诊科',
]

export const mockAnalysis: string[] = [
  '根据您描述的"头痛、咳嗽、发热"症状，初步判断为上呼吸道感染可能性较大',
  '持续时间 2-3 天，符合急性上呼吸道感染的典型病程',
  '无慢性病史和过敏史，药物相互作用风险较低',
  '体温 37.8℃ 为低热范围，提示轻度炎症反应',
  '建议优先就诊呼吸内科，完成血常规和咽拭子检查以明确病因',
]

export function useTriage() {
  const currentStep = ref(0)
  const userAnswers = ref<Record<string, string>>({})
  const isWaiting = ref(false)
  const isCompleted = ref(false)
  const aiStatus = ref<'online' | 'generating'>('online')
  const messages = ref<TriageMessage[]>([])
  const loading = ref(true)
  const error = ref(false)

  function generateSessionId(): string {
    return 'tri_' + Date.now().toString(36) + '_' + Math.random().toString(36).substr(2, 6)
  }

  const sessionId = generateSessionId()

  function addMessage(type: 'user' | 'ai', content: string, extras?: Record<string, any>) {
    messages.value.push({ type, content, extras, id: messages.value.length })
  }

  function recordAnswer(answer: string): Promise<void> {
    const step = triageSteps[currentStep.value]
    userAnswers.value[step.id] = String(answer)
    addMessage('user', String(answer))

    isWaiting.value = true
    aiStatus.value = 'generating'

    return new Promise((resolve) => {
      const delay = 800 + Math.random() * 800
      setTimeout(() => {
        currentStep.value++
        aiStatus.value = 'online'

        if (currentStep.value >= triageSteps.length) {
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
    if (stepIndex >= triageSteps.length) return
    const step = triageSteps[stepIndex]
    const extras: Record<string, any> = {}
    if (step.suggestions && !step.painSelector) extras.suggestions = step.suggestions
    if (step.painSelector) extras.painSelector = true
    addMessage('ai', step.question, extras)
  }

  function startTriage() {
    setTimeout(() => { askQuestion(0) }, 300)
  }

  function finishTriage(): Record<string, string> {
    return userAnswers.value
  }

  return {
    currentStep,
    userAnswers,
    isWaiting,
    isCompleted,
    aiStatus,
    messages,
    sessionId,
    loading,
    error,
    addMessage,
    recordAnswer,
    askQuestion,
    startTriage,
    finishTriage,
  }
}
