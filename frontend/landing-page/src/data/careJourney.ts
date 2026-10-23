/**
 * Shared, synthetic clinical journey data used by the LandingPage hero and
 * the journey preview.  It intentionally contains no patient identifiers or
 * live business payloads.
 */

export type CareStageId =
  | 'patient-consult'
  | 'ai-triage'
  | 'registration'
  | 'doctor-consult'
  | 'exam-lab'
  | 'record-prescription'
  | 'patient-records'

export type CareRole = 'PATIENT' | 'AI' | 'DOCTOR' | 'EXAM' | 'LAB'

export type CareEvidence = 'RULE' | 'RAG' | 'VISION' | 'LAB' | 'TOOL'

export type CareGate = 'READY_FOR_REVIEW' | 'REVIEW_REQUIRED' | 'BLOCKED'

export type CareStatus = 'INPUT' | 'PROCESSING' | 'REVIEW' | 'CONFIRMED'

export interface CareStage {
  id: CareStageId
  label: string
  role: CareRole
  /** Primary internal route represented by this stage. */
  route: string
  /** Optional companion route when one stage spans two workbenches. */
  relatedRoutes?: readonly string[]
  summary: string
  evidence: readonly CareEvidence[]
  gate: CareGate
  status: CareStatus
}

export type CareJourneyPhaseId = 'consult-and-triage' | 'booking' | 'clinical-review' | 'results-and-follow-up'

export interface CareJourneyPhase {
  id: CareJourneyPhaseId
  label: string
  title: string
  summary: string
  stageIds: readonly CareStageId[]
  evidence: readonly CareEvidence[]
  gate: CareGate
}

export type TrainingFlowStepId = 'deidentify' | 'consent' | 'publish' | 'dialogue' | 'review'

export interface TrainingFlowStep {
  id: TrainingFlowStepId
  label: string
  summary: string
  route?: string
}

/**
 * The canonical patient-to-doctor journey shown in the product entry page.
 * Keep this list ordered: the order is the direction of the care flow.
 */
export const careJourney = [
  {
    id: 'patient-consult',
    label: '患者 AI 问诊',
    role: 'PATIENT',
    route: '/triage',
    summary: '患者用自然语言描述症状，AI 通过多轮追问整理主诉和风险信号。',
    evidence: ['RULE', 'RAG'],
    gate: 'READY_FOR_REVIEW',
    status: 'INPUT',
  },
  {
    id: 'ai-triage',
    label: 'AI 分诊建议',
    role: 'AI',
    route: '/triage/result',
    summary: '系统给出推荐科室和风险等级，并标记需要医生确认的依据。',
    evidence: ['RULE', 'RAG'],
    gate: 'REVIEW_REQUIRED',
    status: 'PROCESSING',
  },
  {
    id: 'registration',
    label: '预约挂号',
    role: 'PATIENT',
    route: '/registration',
    summary: '患者查看推荐科室和医生排班，选择可用时段完成预约。',
    evidence: ['TOOL'],
    gate: 'READY_FOR_REVIEW',
    status: 'CONFIRMED',
  },
  {
    id: 'doctor-consult',
    label: '医生接诊',
    role: 'DOCTOR',
    route: '/workbench',
    relatedRoutes: ['/consultation-record'],
    summary: '医生在接诊工作台查看问诊摘要，结合临床判断确认或修改 AI 建议。',
    evidence: ['RULE', 'RAG', 'TOOL'],
    gate: 'REVIEW_REQUIRED',
    status: 'REVIEW',
  },
  {
    id: 'exam-lab',
    label: '影像与检验',
    role: 'EXAM',
    route: '/orders/exam/create',
    relatedRoutes: ['/orders/lab/create'],
    summary: '检查影像与检验结果进入同一证据链，为医生复核提供可追溯依据。',
    evidence: ['VISION', 'LAB', 'TOOL'],
    gate: 'REVIEW_REQUIRED',
    status: 'PROCESSING',
  },
  {
    id: 'record-prescription',
    label: '病历与处方审核',
    role: 'AI',
    route: '/ai-records',
    relatedRoutes: ['/prescription-review'],
    summary: 'AI 整理病历草稿并执行处方安全门控，医生确认前不写入正式记录。',
    evidence: ['RAG', 'VISION', 'LAB', 'TOOL'],
    gate: 'REVIEW_REQUIRED',
    status: 'REVIEW',
  },
  {
    id: 'patient-records',
    label: '患者查看结果',
    role: 'PATIENT',
    route: '/records/medical',
    relatedRoutes: ['/records/prescriptions'],
    summary: '确认后的病历、检查结论和处方以患者可理解的方式返回患者端。',
    evidence: ['TOOL'],
    gate: 'READY_FOR_REVIEW',
    status: 'CONFIRMED',
  },
] as const satisfies readonly CareStage[]

/** Four concise cards used by the scrollable Journey section. */
export const careJourneyPhases = [
  {
    id: 'consult-and-triage',
    label: '01 · 智能问诊与分诊',
    title: '患者说清症状，AI 给出有依据的就诊方向',
    summary: '多轮问诊提取主诉，规则和知识检索共同生成可复核的科室建议。',
    stageIds: ['patient-consult', 'ai-triage'],
    evidence: ['RULE', 'RAG'],
    gate: 'REVIEW_REQUIRED',
  },
  {
    id: 'booking',
    label: '02 · 推荐与预约',
    title: '从推荐科室到可用号源，一步完成预约',
    summary: '患者查看推荐医生和排班，预约信息沿着同一条就诊链路进入医生工作台。',
    stageIds: ['registration'],
    evidence: ['TOOL'],
    gate: 'READY_FOR_REVIEW',
  },
  {
    id: 'clinical-review',
    label: '03 · 医生接诊与证据复核',
    title: '医生结合影像、检验完成最终判断',
    summary: '接诊摘要、影像和检验结果绑定来源，冲突或低置信度内容进入人工复核。',
    stageIds: ['doctor-consult', 'exam-lab'],
    evidence: ['RULE', 'RAG', 'VISION', 'LAB', 'TOOL'],
    gate: 'REVIEW_REQUIRED',
  },
  {
    id: 'results-and-follow-up',
    label: '04 · 病历、处方与结果',
    title: '安全门控后生成病历，确认结果回到患者端',
    summary: '医生确认 AI 病历和处方审核结果，患者查看简明的检查结论和用药信息。',
    stageIds: ['record-prescription', 'patient-records'],
    evidence: ['RAG', 'VISION', 'LAB', 'TOOL'],
    gate: 'REVIEW_REQUIRED',
  },
] as const satisfies readonly CareJourneyPhase[]

/**
 * Teaching is shown as a separate product surface. It must not be treated as
 * a clinical output in the care journey above.
 */
export const trainingFlow = [
  {
    id: 'deidentify',
    label: '教师整理脱敏病例',
    summary: '教师基于授权资料整理教学内容并完成隐私扫描。',
  },
  {
    id: 'consent',
    label: '患者授权',
    summary: '患者分别确认文字、影像和 AI 教学处理范围。',
    route: '/profile/training-consents',
  },
  {
    id: 'publish',
    label: '发布实训',
    summary: '通过教师确认后发布为登录学生可见的脱敏实训案例。',
    route: '/training',
  },
  {
    id: 'dialogue',
    label: '学生对话 / 影像 / 检验作答',
    summary: '学生在对话式、影像和检验判读页面完成作答。',
    route: '/training/staged/:id',
  },
  {
    id: 'review',
    label: '教师答案对照',
    summary: '教师查看作答依据和结果，持续改进教学案例。',
    route: '/training/review',
  },
] as const satisfies readonly TrainingFlowStep[]

export type CareJourney = typeof careJourney
export type TrainingFlow = typeof trainingFlow

export function getCareStage(id: CareStageId): CareStage | undefined {
  return careJourney.find((stage) => stage.id === id)
}

export function getCareStagesForPhase(phase: CareJourneyPhase): readonly CareStage[] {
  return phase.stageIds
    .map((id) => getCareStage(id))
    .filter((stage): stage is CareStage => Boolean(stage))
}

// Backwards-friendly names used by the landing page preview components.
export type JourneyStage = CareJourneyPhase
export type JourneyStageId = CareJourneyPhaseId
export const journeyStages = careJourneyPhases
export const trainingJourney = trainingFlow
export const trainingStages = trainingFlow

export const careJourneyStages = careJourney
export const journeyPhases = careJourneyPhases
