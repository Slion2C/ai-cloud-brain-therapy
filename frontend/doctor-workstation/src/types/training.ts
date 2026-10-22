import type { ExamProfile, Finding, Source } from './examAi'

export type TrainingCategory = 'NORMAL' | 'ABNORMAL' | 'LOW_QUALITY' | 'INCOMPLETE' | 'SOURCE_CONFLICT'
export type TrainingDecision = 'ACCEPT' | 'REJECT'
export type TrainingReason = 'NO_SOURCE' | 'WRONG_SIDE_OR_ORGAN' | 'FABRICATED_VALUE' | 'BEYOND_PROVIDED_SCOPE' | 'POOR_QUALITY' | 'SOURCE_CONFLICT' | 'OTHER'
export type TrainingCaseStatus = 'DRAFT' | 'PUBLISHED' | 'RETIRED'
export type TrainingCaseType = 'EXAM_FINDINGS' | 'STAGED' | 'LAB_READING'
/** Lab-reading cases have no exam, so their profile is LAB. */
export type TrainingProfile = ExamProfile | 'LAB'
export type TrainingProvenanceType = 'FICTIONAL' | 'PUBLIC_DATASET' | 'AUTHORIZED_DEIDENTIFIED'
export type TrainingStageType = 'CONSULT' | 'ORDER' | 'RESULT' | 'LAB'
export type TrainingOrderLevel = 'REQUIRED' | 'OPTIONAL' | 'UNNECESSARY'
export type TrainingLabFlag = 'HIGH' | 'LOW' | 'NORMAL'
export type TrainingClientEvent = 'CASE_OPENED' | 'FINDING_VIEWED' | 'KEY_VIEWED' | 'CONSULT_LIST_OPENED'

/**
 * Organ-system topic. Students only see it after submitting, because it would give the diagnosis direction away;
 * category is the trap type and stays on the teacher side.
 */
export type TrainingTopic = 'RESPIRATORY' | 'CARDIO' | 'DIGESTIVE' | 'ENDOCRINE' | 'HEMATOLOGY' | 'NEURO' | 'IMAGING' | 'GENERAL'
export const TRAINING_TOPIC_LABEL: Record<TrainingTopic, string> = {
  RESPIRATORY: '呼吸', CARDIO: '心血管', DIGESTIVE: '消化', ENDOCRINE: '内分泌代谢',
  HEMATOLOGY: '血液', NEURO: '神经', IMAGING: '影像判读', GENERAL: '综合',
}
export const TRAINING_TOPICS = Object.keys(TRAINING_TOPIC_LABEL) as TrainingTopic[]
/** Student-side columns. Clinical cases are grouped by chief complaint, the others by exam or lab item. */
export type TrainingTrack = 'CLINICAL' | 'IMAGING' | 'ECG' | 'LAB'
export const TRAINING_TRACK_LABEL: Record<TrainingTrack, string> = {
  CLINICAL: '临床思维', IMAGING: '影像识别', ECG: '心电图判读', LAB: '检验判读',
}
export const TRAINING_TRACKS = Object.keys(TRAINING_TRACK_LABEL) as TrainingTrack[]
/** Same order as the server; every track also has OTHER. */
export const TRAINING_GROUPS: Record<TrainingTrack, [string, string][]> = {
  CLINICAL: [['FEVER', '发热'], ['CHEST', '胸痛与心悸'], ['ABDOMEN', '腹痛'], ['FATIGUE', '乏力'], ['DIZZY', '头晕'], ['URINE', '排尿与口渴异常'], ['COUGH', '咳嗽与气促'], ['HEADACHE', '头痛'], ['EDEMA', '水肿'], ['JOINT', '关节与腰背痛'], ['OTHER', '其他']],
  IMAGING: [['HEAD_CT', '头颅 CT'], ['CHEST_CT', '胸部 CT'], ['ABDOMINAL_US', '腹部超声'], ['OTHER', '其他']],
  ECG: [['ECG_12LEAD', '十二导联心电图'], ['OTHER', '其他']],
  LAB: [['CBC', '血常规'], ['CHEM', '生化'], ['ENDO', '内分泌'], ['URINE_STOOL', '尿便'], ['INFECTION', '感染与炎症'], ['COAG', '凝血'], ['CARDIAC', '心肌标志物'], ['TUMOR', '肿瘤标志物'], ['OTHER', '其他']],
}
export function groupLabel(track: TrainingTrack | null | undefined, group: string | null | undefined) {
  if (!track || !group) return ''
  return TRAINING_GROUPS[track].find(([c]) => c === group)?.[1] ?? group
}
/** LIBRARY = 基础题库, TEACHER = published by a teacher (shown as new for 14 days). */
export type TrainingOrigin = 'LIBRARY' | 'TEACHER'
export const TRAINING_ORIGIN_LABEL: Record<TrainingOrigin, string> = { LIBRARY: '基础题库', TEACHER: '导师发布' }
/** Student route for a case of this type. */
export function trainingCaseRoute(c: { id: number; caseType: TrainingCaseType }) {
  return c.caseType === 'STAGED' ? `/training/staged/${c.id}` : c.caseType === 'LAB_READING' ? `/training/lab/${c.id}` : `/training/${c.id}`
}
/** Points for one case = round(rate x stars x 20). */
export const POINTS_PER_STAR = 20

export const TRAINING_CATEGORY_LABEL: Record<TrainingCategory, string> = {
  NORMAL: '正常', ABNORMAL: '异常', LOW_QUALITY: '低质量', INCOMPLETE: '资料不完整', SOURCE_CONFLICT: '来源冲突',
}

export const TRAINING_REASON_LABEL: Record<TrainingReason, string> = {
  NO_SOURCE: '没有对应来源',
  WRONG_SIDE_OR_ORGAN: '侧别或器官不符',
  FABRICATED_VALUE: '数值无出处',
  BEYOND_PROVIDED_SCOPE: '超出所给资料范围',
  POOR_QUALITY: '图像质量不足以判断',
  SOURCE_CONFLICT: '与来源内容矛盾',
  OTHER: '其他',
}

export interface TrainingAnswerKey { findingIndex: number; expected: TrainingDecision; keyReasons: TrainingReason[]; note: string }
export interface TrainingAnswer { findingIndex: number; decision: TrainingDecision; reasons: TrainingReason[]; note: string; answeredAt: string }
export interface TrainingAnswerInput { decision: TrainingDecision; reasons: TrainingReason[]; note: string }

/** The server reports NOT_STARTED; mocks use null. Both mean no attempt yet. */
export type TrainingAttemptStatus = 'NOT_STARTED' | 'IN_PROGRESS' | 'SUBMITTED' | null
export const attemptStarted = (s: TrainingAttemptStatus) => s === 'IN_PROGRESS' || s === 'SUBMITTED'

export interface TrainingCaseSummary {
  id: number; caseCode: string; title: string; profile: TrainingProfile; category: TrainingCategory
  findingCount: number; attemptStatus: TrainingAttemptStatus; submittedAt: string | null
  caseType: TrainingCaseType; currentStage: number
  /** topic is null until this student submitted the case. */
  topic: TrainingTopic | null; difficulty: number | null; scoreRate: number | null; points: number | null
  track: TrainingTrack; group: string; origin: TrainingOrigin; provenanceType: TrainingProvenanceType | null
  publishedAt: string | null; fresh: boolean
}

/** teacherFindings / answerKey / disagreementNote stay null until the attempt is submitted. */
export interface TrainingCaseDetail {
  id: number; caseCode: string; title: string; profile: ExamProfile; category: TrainingCategory
  provenanceType: TrainingProvenanceType | null; provenance: string | null; derivationNote: string | null; sources: Source[]; aiFindings: Finding[]
  qualityIssues: string[]; missingInformation: string[]
  attemptStatus: TrainingAttemptStatus; startedAt: string | null; submittedAt: string | null
  answers: TrainingAnswer[]; previewedRefs: string[]
  teacherFindings: Finding[] | null; answerKey: TrainingAnswerKey[] | null; disagreementNote: string | null
  /** topic, scoreRate (0..1) and points stay null until submitted. */
  topic: TrainingTopic | null; difficulty: number | null; scoreRate: number | null; points: number | null
  track: TrainingTrack; group: string; origin: TrainingOrigin
}

export interface TrainingTeacherCase {
  id: number; caseCode: string; title: string; profile: TrainingProfile; category: TrainingCategory; scenarioId: string | null
  status: TrainingCaseStatus; sourceOrderId: number | null; sourceTaskId: number | null; sourceVersion: number
  provenance: string; derivationNote: string; sortOrder: number; sources: Source[]; aiFindings: Finding[]
  teacherFindings: Finding[]; answerKey: TrainingAnswerKey[]; disagreementNote: string | null
  publishedAt: string | null; submittedCount: number
  caseType: TrainingCaseType; provenanceType: TrainingProvenanceType | null; privacyConfirmedAt: string | null
  stages: TrainingTeacherStage[] | null; privacyHits: string[] | null
  mediaReviewIssues?: string[] | null; mediaReviewConfirmedAt?: string | null
  capturedVisit?: boolean; deidentifyReport?: { consultation: string; reports: string; reviewPrompts: string[]; modelUsed: boolean } | null
  captureTimeline?: TrainingCaptureEvent[]
  /** difficulty is the confirmed star count; difficultyAi* is only the latest AI suggestion. */
  topic: TrainingTopic | null; difficulty: number | null; difficultyNote: string | null
  difficultyAi: number | null; difficultyAiReasons: string[]; difficultyAiAt: string | null
  /** group is null until chosen (single-exam cases default to their profile when it is a group). */
  track: TrainingTrack; group: string | null; origin: TrainingOrigin
  contentRevision?: number; consentStatus?: TrainingConsentStatus | null; consentExpiresAt?: string | null; consentDecidedAt?: string | null
  /** Sessions that can see this case. Optional for old local fixtures. */
  assignedInviteIds?: number[]
  /** False when this de-identified case still needs another teacher's sign-off. */
  medicalReviewApproved?: boolean
  medicalReviewStatus?: TrainingReviewStatus | null
  medicalReviewNote?: string | null
  reviewPreferredName?: string | null
}

export interface TrainingSourceVisit {
  registrationId: number; patientName: string; age: number | null; gender: string | null; visitDate: string
  departmentName: string; status: string; triageReady: boolean; consultationReady: boolean
  examCount: number; confirmedExamCount: number; labCount: number; completedLabCount: number
  missingStages: string[]; ready: boolean
}
export type TrainingCaptureStatus = 'QUEUED' | 'COLLECTING' | 'REDACTING' | 'AI_PROCESSING' | 'READY_FOR_REVIEW' | 'FAILED'
export interface TrainingCaptureEvent { eventType: string; status: string; sourceCount: number; versionHash: string | null; summary: string | null; createdAt: string }
export interface TrainingCaptureJob {
  captureJobId: number; registrationId: number; status: TrainingCaptureStatus; currentStage: string; progress: number
  failureReason: string | null; caseId: number | null; sourceVersionHash: string | null; timeline: TrainingCaptureEvent[]
  createdAt: string; updatedAt: string
}

/** AI generated teaching proposal. It is never publishable until a doctor reviews and applies it. */
export interface TrainingAiDraftQuestion {
  id: string; category: ConsultQuestionCategory; prompt: string; answer: string; key: boolean; after: string[]
}
export interface TrainingAiDraftOrder {
  code: string; level: TrainingOrderLevel; reason: string | null
}
export interface TrainingAiDraftLab {
  index: number; expected: 'HIGH' | 'LOW' | 'NORMAL'; note: string | null
}
export interface TrainingAiDraft {
  suggestedTitle: string; scenario: string | null; impression: string; note: string | null
  questions: TrainingAiDraftQuestion[]; difficulty: number; difficultyReasons: string[]
  reviewChecklist: string[]; modelUsed: boolean
  orders?: TrainingAiDraftOrder[]; orderNote?: string | null
  labs?: TrainingAiDraftLab[]
}

export type TrainingConsentScope = 'TEXT' | 'MEDIA' | 'AI_PROCESSING'
export type TrainingConsentStatus = 'PENDING' | 'CONSENTED' | 'DECLINED' | 'EXPIRED' | 'WITHDRAWN' | 'SUPERSEDED'
export interface TrainingConsentSummary {
  id: number; caseId: number; caseCode: string | null; title: string | null; caseType: TrainingCaseType | null
  scopes: TrainingConsentScope[]; grantedScopes: TrainingConsentScope[]; status: TrainingConsentStatus
  caseRevision: number; termsVersion: string; requestedAt: string; expiresAt: string; decidedAt: string | null; decisionReason: string | null
}

export interface TrainingCreateCase {
  orderId: number; taskId: number; caseCode: string; title: string; category: TrainingCategory
  scenarioId?: string; provenanceType: TrainingProvenanceType; provenance: string; derivationNote?: string; sortOrder?: number; topic?: TrainingTopic; group?: string
}

export interface TrainingUpdateCase {
  title?: string; category?: TrainingCategory; scenarioId?: string; provenance?: string; derivationNote?: string
  sortOrder?: number; answerKey?: TrainingAnswerKey[]; disagreementNote?: string; status?: TrainingCaseStatus
  provenanceType?: TrainingProvenanceType; privacyConfirmed?: boolean
  topic?: TrainingTopic; difficulty?: number; difficultyNote?: string
  /** An empty string clears the group. */
  group?: string; origin?: TrainingOrigin
}

/** code is present when the server still has the registration code. */
export interface TrainingInvite {
  id: number; label: string; maxUses: number; usedCount: number; expiresAt: string; enabled: boolean; createdAt: string; code: string | null
}

export const TRAINING_PROVENANCE_LABEL: Record<TrainingProvenanceType, string> = {
  FICTIONAL: '虚构患者', PUBLIC_DATASET: '公开数据集', AUTHORIZED_DEIDENTIFIED: '已授权脱敏病例',
}
export const TRAINING_LEVEL_LABEL: Record<TrainingOrderLevel, string> = { REQUIRED: '必开', OPTIONAL: '可选', UNNECESSARY: '不必要' }
export const TRAINING_LAB_FLAG_LABEL: Record<TrainingLabFlag, string> = { HIGH: '偏高', LOW: '偏低', NORMAL: '正常' }

// ===== 分阶段案例：1 问诊 / 2 开单 / 3 结果判断，全部提交后第 4 步对照 =====
/**
 * With questions the student first sees only the basics and chief complaint: the narrative fields come back null
 * and each answer stays null until that question was asked. Everything is filled in once the stage is submitted.
 */
export interface ConsultContent {
  age: number | null; gender: string | null; allergyHistory: string | null; chiefComplaint: string | null
  presentIllness: string | null; pastHistory: string | null; physicalExam: string | null
  questions?: ConsultQuestion[] | null; triageSummary?: string | null; teachingSummary?: string | null
}
export type ConsultQuestionCategory = '问诊' | '查体'
/** after: the question unlocks once any of these ids was asked; omitted for opening questions and in the student view before submit. */
export interface ConsultQuestion { id: string; category: ConsultQuestionCategory; prompt: string; answer: string | null; after?: string[] | null }
export interface ConsultKey { impression: string | null; note: string | null; keyQuestions?: string[] | null }
/** asked is written by the server when a question is asked; a draft save only sends impression. */
export interface ConsultAnswer { impression: string | null; asked?: string[] | null }
export interface ConsultScore { questionTotal: number; totalAsked: number; keyTotal: number; keyAsked: number; missedKey: string[] }

/** code is "EXAM:{itemId}" or "LAB:{itemId}". */
export interface OrderOption { code: string; kind: 'EXAM' | 'LAB'; name: string; category: string | null }
export interface OrderContent { options: OrderOption[] }
export interface OrderKeyItem { code: string; level: TrainingOrderLevel; reason: string | null }
export interface OrderKey { items: OrderKeyItem[]; note: string | null }
export interface OrderPick { code: string; reason: string | null }
export interface OrderAnswer { picks: OrderPick[] }
export interface OrderScore { requiredTotal: number; requiredHit: number; missedRequired: string[]; unnecessaryPicked: string[]; optionalPicked: string[] }

export interface ExamBlock {
  itemName: string; profile: ExamProfile; firstIndex: number; sources: Source[]; findings: Finding[]
  qualityIssues: string[]; missingInformation: string[]
}
export interface LabMetric { index: number; name: string; value: string; unit: string | null; reference: string | null }
export interface LabBlock { itemName: string; metrics: LabMetric[] }
export interface ResultContent { exams: ExamBlock[]; labs: LabBlock[] }
export interface LabKey { index: number; expected: TrainingLabFlag; note: string | null }
export interface TeacherExam { itemName: string; findings: Finding[] }
export interface ResultKey { labs: LabKey[]; teacherFindings: TeacherExam[]; summary?: string | null; rationale?: string | null }
export interface ResultKeyView extends ResultKey { findings: TrainingAnswerKey[] }
export interface ReviewSource { id: string; kind: 'CASE' | 'STUDENT' | 'TEACHER'; label: string; text: string }
export interface ReviewQuote { sourceId: string; text: string }
export type ReviewStatus = 'MATCH' | 'DIFFERENCE' | 'MISSING' | 'UNSCORABLE'
export type ReviewAxisCode = 'EVIDENCE' | 'INTERPRETATION' | 'DIFFERENTIAL' | 'PLAN'
export interface ReviewAxis { code: ReviewAxisCode; status: ReviewStatus; studentSummary: string; teacherSummary: string; feedback: string; quotes: ReviewQuote[] }
export interface ReviewFlowNode { id: string; side: 'STUDENT' | 'TEACHER'; axis: ReviewAxisCode; sourceId: string; quote: string }
export type ReviewFlowRelation = 'BASED_ON' | 'INTERPRETS' | 'CONSIDERS' | 'NEXT_STEP' | 'QUALIFIES' | 'CONTRADICTS'
export interface ReviewFlowEdge { from: string; to: string; relation: ReviewFlowRelation; sourceId: string; quote: string }
export interface ReviewFlow { nodes: ReviewFlowNode[]; edges: ReviewFlowEdge[] }
export interface ResultReview { sources: ReviewSource[]; review: { overview: string; axes: ReviewAxis[]; flow: ReviewFlow } | null; generatedAt: string | null; assessment: 'UNSCORABLE' }
export interface LabJudge { index: number; flag: TrainingLabFlag }
export interface ResultAnswer { labs: LabJudge[]; summary?: string | null }
export interface EvidenceLink { diagnosis: string; statement: ReviewQuote; evidence: ReviewQuote; relation: 'SUPPORTS' | 'AGAINST' | 'UNCERTAIN' }
export interface JudgmentChange { initial: ReviewQuote; current: ReviewQuote; evidence: ReviewQuote[]; decision: 'KEEP' | 'ADJUST' | 'UNCERTAIN'; reason: string }
export interface ReasoningDocument { links: EvidenceLink[]; changes: JudgmentChange[] }
export interface ReasoningView { sourceHash: string; sources: ReviewSource[]; document: ReasoningDocument; confirmed: boolean; stale: boolean; frozen: boolean; writable: boolean }
export interface LearningReviewPair { referenceHash: string; original: ResultReview; revised: ResultReview }
export interface LearningRevision { id: number; draftToken: string; version: number | null; summary: string; changeReason: string; submittedAt: string | null; review: LearningReviewPair | null }
export interface LearningRevisionInput { draftToken: string; summary: string; changeReason: string }
export interface LearningRevisionList { originalSummary: string; revisions: LearningRevision[] }
export interface ResultScore { findingTotal: number; findingMatched: number; labTotal: number; labMatched: number; assessment?: 'UNSCORABLE' | null }

export type StageStatus = 'LOCKED' | 'OPEN' | 'SUBMITTED'
/** content is null while LOCKED; key and score only once SUBMITTED. */
export interface StageView {
  stageNo: number; stageType: TrainingStageType; status: StageStatus
  /** A scripted lab reading is served as ReadingView instead of its raw content. */
  content: ConsultContent | OrderContent | ResultContent | ReadingContent | ReadingView | null
  answer: ConsultAnswer | OrderAnswer | ResultAnswer | ReadingAnswer | null
  key: ConsultKey | OrderKey | ResultKeyView | ReadingKey | null
  score: ConsultScore | OrderScore | ResultScore | ReadingScore | null
  submittedAt: string | null
}
export interface StagedDetail {
  id: number; caseCode: string; title: string; category: TrainingCategory
  provenanceType: TrainingProvenanceType | null; provenance: string; derivationNote: string | null
  attemptStatus: TrainingAttemptStatus; currentStage: number
  startedAt: string | null; submittedAt: string | null
  stages: StageView[]; findingAnswers: TrainingAnswer[]; previewedRefs: string[]; disagreementNote: string | null
  topic: TrainingTopic | null; difficulty: number | null; scoreRate: number | null; points: number | null
  track: TrainingTrack; group: string; origin: TrainingOrigin
}

// ===== 检验判读：只给报告，逐项判断偏高、偏低、正常；一个 LAB 阶段，提交即完成 =====
/** context is the scene (by default the chief complaint of the source visit); values are frozen. */
export interface PriorLab { label: string; labs: LabBlock[] }
export interface ReadingContent { age: number | null; gender: string | null; context: string | null; labs: LabBlock[]; priors?: PriorLab[] | null }
/** Without a script the case is the legacy per-metric reading; with one it is answered step by step. */
export interface ReadingKey { labs: LabKey[]; note: string | null; script?: LabScript | null }

// ===== 检验判读分步剧本 =====
export type LabScriptKind = 'MAIN' | 'CALC' | 'CREDIBILITY' | 'TREND'
export type LabNodeType = 'MARK' | 'SINGLE' | 'MULTI' | 'NUMBER'
export type LabOptionLevel = 'REQUIRED' | 'OPTIONAL' | 'UNNECESSARY'
export interface NumberKey { value: number; tolerance: number; unit: string | null }
export interface LabOption { id: string; text: string; credit?: number | null; level?: LabOptionLevel | null; penalty?: number | null; feedback?: string | null; reveal?: string[] | null }
export interface LabNode {
  id: string; type: LabNodeType; skill?: string | null; intro?: string | null; prompt: string; weight?: number | null
  targets?: number[] | null; acceptable?: number[] | null; options?: LabOption[] | null; number?: NumberKey | null; explain?: string | null
}
export interface RevealBlock { id: string; title?: string | null; lab?: LabBlock | null; reaction?: string | null }
export interface LabScript { kind: LabScriptKind; nodes: LabNode[]; blocks?: RevealBlock[] | null }
/** One answered step, also the step request body: picks for SINGLE/MULTI, marks for MARK, value for NUMBER. */
export interface StepChoice { node: string; picks?: string[] | null; marks?: number[] | null; value?: number | null }
export interface ReadingAnswer { steps: StepChoice[] }
export interface StepScore { node: string; rate: number; weight: number }
export interface ReadingScore { steps: StepScore[]; rate: number }
export type RangeMode = 'SHOWN' | 'AFTER_MARK' | 'UNTIL_SUBMIT'
export interface ChoiceView { id: string; text: string }
export interface StepPrompt { id: string; type: LabNodeType; intro: string | null; prompt: string; options: ChoiceView[] | null; unit: string | null }
export interface OptionFeedback { id: string; text: string; level: string; picked: boolean; feedback: string | null }
export interface RevealedView { id: string; title: string | null; lab: LabBlock | null; reaction: string | null; supervisor: boolean }
export interface StepView {
  prompt: StepPrompt; answer: StepChoice; rate: number; correct: string[]; targets: number[] | null
  expectedValue: number | null; tolerance: number | null; feedback: OptionFeedback[]; revealed: RevealedView[]; explain: string | null
}
/** Student view of a scripted reading; reference is null while ranges are hidden, current is null once every step is answered. */
export interface ReadingView {
  age: number | null; gender: string | null; context: string | null; kind: LabScriptKind; rangeMode: RangeMode; rangesVisible: boolean
  labs: LabBlock[]; priors: PriorLab[] | null; steps: StepView[]; current: StepPrompt | null; total: number
}
export function isReadingView(c: unknown): c is ReadingView {
  return !!c && typeof c === 'object' && Array.isArray((c as ReadingView).steps) && typeof (c as ReadingView).total === 'number'
}

export interface TrainingTeacherStage {
  stageNo: number; stageType: TrainingStageType
  content: ConsultContent | OrderContent | ResultContent | ReadingContent
  key: ConsultKey | OrderKey | ResultKey | ReadingKey
}
export interface TrainingCreateStaged {
  registrationId: number; caseCode: string; title: string; category: TrainingCategory
  provenanceType: TrainingProvenanceType; provenance: string; derivationNote?: string; sortOrder?: number; topic?: TrainingTopic; group?: string
}
/** Lab reading is frozen from the lab results of one visit; category defaults to ABNORMAL. */
export type TrainingCreateLabReading = Omit<TrainingCreateStaged, 'category'> & { category?: TrainingCategory }
/** Only CONSULT content and the LAB scene text are editable; keys are per stage type. */
export interface TrainingStageEdit {
  content?: ConsultContent | Pick<ReadingContent, 'context' | 'priors'>
  key?: ConsultKey | OrderKey | { labs: LabKey[]; summary?: string | null; rationale?: string | null } | ReadingKey
}

// ===== 挑战榜 =====
/** avgRate is null until 3 students submitted; my* fields and topic are null before this student submits. */
export interface LeaderCase {
  id: number; caseCode: string; title: string; caseType: TrainingCaseType; difficulty: number | null
  challengers: number; avgRate: number | null; myStatus: TrainingAttemptStatus; myRate: number | null; myPoints: number | null; maxPoints: number
  origin: TrainingOrigin; publishedAt: string | null; fresh: boolean; topic: TrainingTopic | null
  provenanceType: TrainingProvenanceType | null
}
/** Groups without published cases are left out; every track is always listed. */
export interface LeaderGroup { group: string; label: string; cases: LeaderCase[] }
export interface LeaderTrack { track: TrainingTrack; label: string; groups: LeaderGroup[] }
/** studentId is the display ID the student chose, not the login username. */
export interface RankRow { rank: number; studentId: string; points: number; solved: number; avgRate: number; me: boolean }
/** username is the login ID and never changes; displayName is what the leaderboard shows. */
export interface StudentProfile { username: string; displayName: string }
/** Login identifiers are deliberately ASCII and anonymous; Chinese names belong only in the optional leaderboard display name. */
export const STUDENT_USERNAME_RULE = /^[A-Za-z0-9]{6,20}$/
export const STUDENT_USERNAME_HINT = '学号为 6 到 20 位字母或数字，登录时填写这个学号'
/** Same rule as TrainingService.updateProfile. */
export const DISPLAY_NAME_RULE = /^[\p{Script=Han}A-Za-z0-9_-]{2,16}$/u
export const DISPLAY_NAME_HINT = '学生ID为 2 到 16 位中文、字母、数字、下划线或连字符'
/** rank is null while the student has nothing submitted in scope. */
export interface Standing { rank: number | null; points: number; solved: number; avgRate: number | null }
/** track/group narrow ranking and me; tracks always holds every published case. */
export interface Leaderboard { track: TrainingTrack | null; group: string | null; me: Standing; tracks: LeaderTrack[]; ranking: RankRow[] }

// ===== AI 助教：自由问诊、提交后讲解与追问、学习报告。AI 不参与计分 =====
/** matchedId is null when the text matched no preset question; the text then is a fixed "not recorded" reply. */
export interface TrainingAiReply { matchedId: string | null; category: ConsultQuestionCategory; prompt: string | null; text: string; firstTime: boolean }
export interface TrainingAskResult { detail: StagedDetail; reply: TrainingAiReply; freeLeft: number }
/** ref is IMP, Q:{id}, O:{code}, F{index}, L{index} or S{nodeId} (scripted lab step); label is the server-side readable name. */
export interface TrainingAiItem { ref: string; label: string; text: string }
/** A teaching document the explanation drew on; unreviewed material is labelled as such. */
export interface TrainingAiReference { title: string; source: string | null; version: string | null; reviewStatus: 'REVIEWED' | 'UNREVIEWED' | 'EXPIRED' }
export interface TrainingAiExplain { overview: string; items: TrainingAiItem[]; takeaways: string[]; createdAt: string; references?: TrainingAiReference[] }
export interface TrainingAiFollowUp { question: string; answer: string; createdAt: string }
/** stageNo is 0 for single-stage cases; allCorrect means nothing to explain and the model is not called. */
export interface TrainingAiNotes {
  stageNo: number; submitted: boolean; wrongCount: number; allCorrect: boolean; teacherNote: string | null
  explain: TrainingAiExplain | null; followUps: TrainingAiFollowUp[]; followUpsLeft: number
}
export interface TrainingGroupStat { track: TrainingTrack; trackLabel: string; group: string; groupLabel: string; submitted: number; avgRate: number }
export interface TrainingCount { label: string; count: number }
export interface TrainingStudyStats {
  submitted: number; avgRate: number | null; groups: TrainingGroupStat[]
  missedQuestionCategories: TrainingCount[]; missedQuestions: TrainingCount[]; missedOrders: TrainingCount[]; labErrors: TrainingCount[]
  findingWrongAccept: number; findingWrongReject: number
}
/** Picked by the server: published cases this student has not done, in weak groups. */
export interface TrainingRecommend {
  id: number; caseCode: string; title: string; caseType: TrainingCaseType; track: TrainingTrack; group: string; groupLabel: string; difficulty: number | null
}
export interface TrainingReportContent { summary: string; weaknesses: { title: string; text: string }[]; suggestions: string[] }
/** stats and recommendations are live; content is the last generated text (null before the first). */
export interface TrainingStudyReport {
  stats: TrainingStudyStats; recommendations: TrainingRecommend[]; content: TrainingReportContent | null
  generatedAt: string | null; generatedAtSubmitted: number; canGenerate: boolean; blockedReason: string | null
}
export const TRAINING_AI_NOTICE = 'AI 生成，仅供学习参考，以答案键和老师说明为准。'

// ===== 题库医学审核 =====
export type TrainingReviewVerdict = 'APPROVED' | 'CHANGES_REQUESTED'
/** STALE：通过后题目内容有改动，需要重新审核。 */
export type TrainingReviewStatus = 'UNREVIEWED' | 'APPROVED' | 'CHANGES_REQUESTED' | 'STALE'
export interface TrainingReview {
  id: number; caseId: number; reviewerName: string; reviewerTitle: string | null
  verdict: TrainingReviewVerdict; note: string | null; createdAt: string
}
export interface TrainingCaseReview {
  caseId: number; caseCode: string; title: string; caseType: TrainingCaseType; track: string | null; topic: string | null; topicLabel: string | null
  caseStatus: TrainingCaseStatus; status: TrainingReviewStatus; latest: TrainingReview | null
  createdBy?: number | null
}
export interface TrainingTopicCoverage { track: string; topic: string; topicLabel: string; published: number; approved: number }
export interface TrainingTrackGap { track: string; trackLabel: string; topics: string[] }
export interface TrainingCoverage { rows: TrainingTopicCoverage[]; gaps: TrainingTrackGap[]; published: number; approved: number }
