import { trainingCsvDownload, trainingRequest, studentRegister as registerStudent } from '@/api/client'
import type { ExamPreview } from '@/types/examAi'
import type {
  TrainingAnswerInput, TrainingCaseDetail, TrainingCaseSummary, TrainingClientEvent,
  TrainingCreateCase, TrainingInvite, TrainingTeacherCase, TrainingUpdateCase,
  StagedDetail, TrainingCreateStaged, TrainingCreateLabReading, TrainingStageEdit, Leaderboard, TrainingTrack,
  TrainingAskResult, TrainingAiNotes, TrainingStudyReport, StepChoice, StudentProfile,
  TrainingCaseReview, TrainingCoverage, TrainingReview, TrainingReviewVerdict,
  TrainingConsentScope, TrainingConsentSummary,
  TrainingAiDraft,
  TrainingSourceVisit, TrainingCaptureJob,
} from '@/types/training'

// ===== 学生端 =====
export function listTrainingCases() {
  return trainingRequest<TrainingCaseSummary[]>('cases')
}
export function fetchTrainingCase(id: number) {
  return trainingRequest<TrainingCaseDetail>(`cases/${id}`)
}
export function startTrainingAttempt(id: number) {
  return trainingRequest<TrainingCaseDetail>(`cases/${id}/attempt`, {}, 'POST')
}
export function saveTrainingAnswer(id: number, index: number, input: TrainingAnswerInput) {
  return trainingRequest<TrainingCaseDetail>(`cases/${id}/answers/${index}`, input, 'PUT')
}
export function submitTrainingAttempt(id: number) {
  return trainingRequest<TrainingCaseDetail>(`cases/${id}/submit`, {}, 'POST')
}
/** The server records SOURCE_PREVIEWED itself; the answer area unlocks from the returned previewedRefs. */
export function previewTrainingSource(id: number, ref: string) {
  return trainingRequest<ExamPreview>(`cases/${id}/sources/${encodeURIComponent(ref)}/preview`)
}
/** Telemetry is best effort and must never block the student. */
export function reportTrainingEvent(id: number, type: TrainingClientEvent, findingIndex?: number, payload?: Record<string, unknown>) {
  return trainingRequest<void>(`cases/${id}/events`, { type, findingIndex: findingIndex ?? null, payload: payload ?? null, clientTime: new Date().toISOString() })
    .catch(() => undefined)
}

/** Without a track the ranking covers every rated case; a group narrows it further within the track. */
export function fetchLeaderboard(track?: TrainingTrack | null, group?: string | null) {
  const q = new URLSearchParams()
  if (track) q.set('track', track)
  if (track && group) q.set('group', group)
  const qs = q.toString()
  return trainingRequest<Leaderboard>(qs ? `leaderboard?${qs}` : 'leaderboard')
}

// ===== 学生端：分阶段案例 =====
export function fetchStagedCase(id: number) {
  return trainingRequest<StagedDetail>(`cases/${id}/staged`)
}
export function startStagedAttempt(id: number) {
  return trainingRequest<StagedDetail>(`cases/${id}/staged/attempt`, {}, 'POST')
}
/** Draft save; the server keeps it until the stage is submitted. */
export function saveStageAnswer(id: number, stageNo: number, answer: unknown) {
  return trainingRequest<StagedDetail>(`cases/${id}/stages/${stageNo}/answer`, answer, 'PUT')
}
/** Stage 1 active questioning: the response reveals the answer of this one question. */
export function askConsultQuestion(id: number, questionId: string) {
  return trainingRequest<StagedDetail>(`cases/${id}/stages/1/questions/${encodeURIComponent(questionId)}`, {}, 'POST')
}
/** Scripted lab reading: answers the next step once; the response carries its feedback and what it revealed. */
export function stepLabReading(id: number, input: StepChoice) {
  return trainingRequest<StagedDetail>(`cases/${id}/stages/1/step`, input, 'POST')
}
/** Locks the stage and returns its teacher key and score; the next stage's content arrives in the same response. */
/** Generates an editable draft from visible results and already submitted consultation; never saves or submits it. */
export function fetchResultReview(id: number) {
  return trainingRequest<import('@/types/training').ResultReview>(`cases/${id}/stages/3/review`)
}
export function generateResultReview(id: number) {
  return trainingRequest<import('@/types/training').ResultReview>(`cases/${id}/stages/3/review`, {}, 'POST')
}
export function generateResultSynthesis(id: number) {
  return trainingRequest<{ summary: string }>(`cases/${id}/stages/3/synthesis`, {}, 'POST')
}
export function submitStage(id: number, stageNo: number) {
  return trainingRequest<StagedDetail>(`cases/${id}/stages/${stageNo}/submit`, {}, 'POST')
}

// ===== 学生端：AI 助教（不参与计分） =====
export function fetchLearningCapability(id: number) {
  return trainingRequest<{ enabled: boolean }>(`cases/${id}/learning`)
}
const reasoningPath = (id: number, no: number, action = '', token?: string) =>
  `cases/${id}/stages/${no}/reasoning${action}${token ? `?draftToken=${encodeURIComponent(token)}` : ''}`
export function fetchReasoning(id: number, no: number, token?: string) {
  return trainingRequest<import('@/types/training').ReasoningView>(reasoningPath(id, no, '', token))
}
export function generateReasoning(id: number, no: number, token?: string) {
  return trainingRequest<import('@/types/training').ReasoningView>(reasoningPath(id, no, '/generate', token), {}, 'POST')
}
export function saveReasoning(id: number, no: number, input: { sourceHash: string; document: import('@/types/training').ReasoningDocument; confirmed: boolean }, token?: string) {
  return trainingRequest<import('@/types/training').ReasoningView>(reasoningPath(id, no, '', token), input, 'PUT')
}
export function fetchLearningRevisions(id: number) {
  return trainingRequest<import('@/types/training').LearningRevisionList>(`cases/${id}/revisions`)
}
export function saveLearningRevision(id: number, input: import('@/types/training').LearningRevisionInput) {
  return trainingRequest<import('@/types/training').LearningRevision>(`cases/${id}/revisions/draft`, input, 'PUT')
}
export function submitLearningRevision(id: number, input: import('@/types/training').LearningRevisionInput) {
  return trainingRequest<import('@/types/training').LearningRevision>(`cases/${id}/revisions/submit`, input, 'POST')
}
export function reviewLearningRevision(id: number, revisionId: number) {
  return trainingRequest<import('@/types/training').LearningRevision>(`cases/${id}/revisions/${revisionId}/review`, {}, 'POST')
}
/** Free-text consult: the server maps the text onto one preset question (marked as asked) or answers "not recorded". */
export function askFreeQuestion(id: number, text: string) {
  return trainingRequest<TrainingAskResult>(`cases/${id}/stages/1/ask`, { text }, 'POST')
}
/** stageNo is only used by staged cases. */
export function fetchAiNotes(id: number, stageNo?: number | null) {
  return trainingRequest<TrainingAiNotes>(stageNo ? `cases/${id}/ai/notes?stage=${stageNo}` : `cases/${id}/ai/notes`)
}
/** Only after the student's own submission; cached server-side, so repeating it does not call the model again. */
export function requestAiExplain(id: number, stageNo?: number | null) {
  return trainingRequest<TrainingAiNotes>(`cases/${id}/ai/explain`, { stageNo: stageNo ?? null }, 'POST')
}
export function askAiFollowUp(id: number, stageNo: number | null, question: string) {
  return trainingRequest<TrainingAiNotes>(`cases/${id}/ai/follow-up`, { stageNo, question }, 'POST')
}
export function fetchStudyReport() {
  return trainingRequest<TrainingStudyReport>('me/report')
}
export function generateStudyReport() {
  return trainingRequest<TrainingStudyReport>('me/report', {}, 'POST')
}
export function fetchStudentProfile() {
  return trainingRequest<StudentProfile>('me/profile')
}
export function updateStudentProfile(displayName: string) {
  return trainingRequest<StudentProfile>('me/profile', { displayName }, 'PUT')
}

// ===== 教师端（门诊、检查、检验医生） =====
export function createStagedCase(input: TrainingCreateStaged) {
  return trainingRequest<TrainingTeacherCase>('teacher/cases/staged', input, 'POST')
}
export function fetchTrainingSourceVisits(params: { keyword?: string; from?: string; to?: string; page?: number; size?: number; completion?: 'ALL' | 'READY' | 'MISSING' } = {}) {
  const q = new URLSearchParams()
  Object.entries(params).forEach(([key, value]) => { if (value !== undefined && value !== '') q.set(key, String(value)) })
  return trainingRequest<TrainingSourceVisit[]>(`teacher/source-visits${q.toString() ? `?${q}` : ''}`)
}
export function startTrainingCapture(registrationId: number) {
  return trainingRequest<TrainingCaptureJob>('teacher/capture', { registrationId }, 'POST')
}

/** Turn capture validation errors into an actionable message for the doctor. */
export function formatTrainingCaptureError(error: unknown): string {
  const raw = error instanceof Error ? error.message.trim() : String(error || '').trim()
  if (!raw) return '实训草稿暂时无法生成，请稍后重试。'
  if (raw.includes('该次就诊尚缺少')) {
    return `${raw}。请回到当前挂号，完成缺少的分诊、问诊、影像或检验步骤后再试。`
  }
  if (raw.includes('只能选择自己负责')) {
    return '当前挂号不属于这名门诊医生，不能生成实训草稿。请从自己负责且已完成的就诊记录进入。'
  }
  if (raw.includes('请选择已完成的挂号记录')) {
    return '请先选择一条自己负责且已完成的挂号记录。'
  }
  if (/请求失败:\s*400/.test(raw)) {
    return '当前就诊资料还不完整，暂时不能生成实训草稿。请先完成分诊、问诊、影像确认和检验结果。'
  }
  return raw
}

export function fetchTrainingCapture(jobId: number) {
  return trainingRequest<TrainingCaptureJob>(`teacher/capture/${jobId}`)
}
/** Restore the latest capture task while viewing its source medical record. */
export function fetchTrainingCaptureForRegistration(registrationId: number) {
  return trainingRequest<TrainingCaptureJob | null>(`teacher/capture/registration/${registrationId}`)
}
export function retryTrainingCapture(jobId: number) {
  return trainingRequest<TrainingCaptureJob>(`teacher/capture/${jobId}/retry`, {}, 'POST')
}
export function createLabReadingCase(input: TrainingCreateLabReading) {
  return trainingRequest<TrainingTeacherCase>('teacher/cases/lab-reading', input, 'POST')
}
export function updateTeacherStage(id: number, stageNo: number, input: TrainingStageEdit) {
  return trainingRequest<TrainingTeacherCase>(`teacher/cases/${id}/stages/${stageNo}`, input, 'PUT')
}
export function updateTrainingMediaReview(id: number, confirmed: boolean) {
  return trainingRequest<TrainingTeacherCase>(`teacher/cases/${id}/media-review`, { confirmed }, 'PUT')
}
export function previewTeacherTrainingSource(id: number, ref: string) {
  return trainingRequest<ExamPreview>(`teacher/cases/${id}/sources/${encodeURIComponent(ref)}/preview`)
}
export function generateTrainingAiDraft(id: number) {
  return trainingRequest<TrainingAiDraft>(`teacher/cases/${id}/ai-draft`, {}, 'POST')
}
export function fillTrainingLabPanel(id: number) {
  return trainingRequest<TrainingTeacherCase>(`teacher/cases/${id}/lab-panel`, {}, 'POST')
}
export function applyTrainingAiDraft(id: number, draft: TrainingAiDraft) {
  return trainingRequest<TrainingTeacherCase>(`teacher/cases/${id}/ai-draft/apply`, { draft }, 'POST')
}
export function listTeacherCases() {
  return trainingRequest<TrainingTeacherCase[]>('teacher/cases')
}
export function listTeacherDrafts() {
  return trainingRequest<{ id: number; caseCode: string; title: string }[]>('teacher/drafts')
}
export function fetchTeacherCase(id: number) {
  return trainingRequest<TrainingTeacherCase>(`teacher/cases/${id}`)
}
export function createTeacherCase(input: TrainingCreateCase) {
  return trainingRequest<TrainingTeacherCase>('teacher/cases', input, 'POST')
}
export function updateTeacherCase(id: number, input: TrainingUpdateCase) {
  return trainingRequest<TrainingTeacherCase>(`teacher/cases/${id}`, input, 'PUT')
}
export function requestTrainingConsent(id: number, scopes: TrainingConsentScope[] = ['TEXT', 'MEDIA', 'AI_PROCESSING']) {
  return trainingRequest<TrainingConsentSummary>(`teacher/cases/${id}/consent-request`, { scopes }, 'POST')
}
export function fetchTrainingConsent(id: number) {
  return trainingRequest<TrainingConsentSummary | null>(`teacher/cases/${id}/consent`)
}
/** Stores the AI suggestion on the case; the confirmed difficulty only changes through updateTeacherCase. */
export function aiRateDifficulty(id: number) {
  return trainingRequest<TrainingTeacherCase>(`teacher/cases/${id}/difficulty/ai`, {}, 'POST')
}
// 医学审核：由出题人以外的临床教师签名；题目内容改动后需重新审核。
export function listCaseReviews() {
  return trainingRequest<TrainingCaseReview[]>('teacher/reviews')
}
export function fetchReviewCoverage() {
  return trainingRequest<TrainingCoverage>('teacher/reviews/coverage')
}
export function listReviewHistory(id: number) {
  return trainingRequest<TrainingReview[]>(`teacher/cases/${id}/reviews`)
}
export function submitCaseReview(id: number, verdict: TrainingReviewVerdict, note: string) {
  return trainingRequest<TrainingCaseReview>(`teacher/cases/${id}/reviews`, { verdict, note }, 'POST')
}
export function requestTrainingReview(id: number) {
  return trainingRequest<{ notified: boolean; preferredReviewerName: string | null }>(`teacher/cases/${id}/review-request`, {}, 'POST')
}
export function listInvites() {
  return trainingRequest<TrainingInvite[]>('teacher/invites')
}
export function createInvite(input: { label: string; maxUses: number; expiresAt: string }) {
  return trainingRequest<TrainingInvite>('teacher/invites', input, 'POST')
}
export function updateInvite(id: number, input: { label?: string; maxUses?: number; expiresAt?: string; enabled?: boolean }) {
  return trainingRequest<TrainingInvite>(`teacher/invites/${id}`, input, 'PUT')
}
export function rotateInviteCode(id: number) {
  return trainingRequest<TrainingInvite>(`teacher/invites/${id}/code`, {}, 'POST')
}
export function updateCaseAssignments(id: number, inviteIds: number[]) {
  return trainingRequest<TrainingTeacherCase>(`teacher/cases/${id}/assignments`, { inviteIds }, 'PUT')
}
export async function downloadTrainingCsv() {
  const blob = await trainingCsvDownload()
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `training-${new Date().toISOString().slice(0, 10)}.csv`
  a.click()
  URL.revokeObjectURL(url)
}

export function studentRegister(payload: { username: string; password: string; inviteCode: string }) {
  return registerStudent(payload)
}
