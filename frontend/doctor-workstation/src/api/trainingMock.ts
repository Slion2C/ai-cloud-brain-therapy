/**
 * 实训模式 Mock：一个演示案例 + 内存作答状态，行为与 TrainingService 的规则保持一致
 * （先看原图才能作答、提交后锁定、提交前不下发教师版与答案键）。
 * 分阶段病例（案例 2）的规则在 trainingStagedMock.ts，检验判读（案例 3）在 trainingLabMock.ts，AI 助教在 trainingAiMock.ts。
 */
import type { ExamProfile } from '@/types/examAi'
import type {
  Leaderboard, LeaderCase, RankRow, StudentProfile, TrainingAnswer, TrainingAnswerKey, TrainingAttemptStatus, TrainingCaseDetail, TrainingInvite,
  TrainingTeacherCase, TrainingTopic, TrainingConsentScope, TrainingConsentSummary,
} from '@/types/training'
import { DISPLAY_NAME_HINT, DISPLAY_NAME_RULE, POINTS_PER_STAR, STUDENT_USERNAME_HINT, STUDENT_USERNAME_RULE, TRAINING_GROUPS, TRAINING_TRACKS, TRAINING_TRACK_LABEL } from '@/types/training'
import { STAGED_ID, checkMeta, checkPublish, freshOf, pointsOf, stagedMock } from './trainingStagedMock'
import { LAB_ID, labMock } from './trainingLabMock'
import { type AiMockDetail, aiMock } from './trainingAiMock'

type Handler = (params?: any, path?: string, query?: URLSearchParams) => any

const PIXEL = 'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII='

const baseCase: TrainingTeacherCase = {
  id: 1, caseCode: 'US-ABN-01', title: '腹部超声：胆囊结石（演示）', profile: 'ABDOMINAL_US', category: 'ABNORMAL', scenarioId: null,
  status: 'PUBLISHED', sourceOrderId: 1, sourceTaskId: 1, sourceVersion: 1,
  provenance: '公开教学图像，演示用', derivationNote: '', sortOrder: 0,
  sources: [{ ref: '11:1', attachmentId: 11, page: 1, purpose: 'ORIGINAL_IMAGE', view: '右肋缘下斜切', organ: '胆囊' }],
  aiFindings: [
    { structure: '胆囊', status: 'ABNORMAL', description: '胆囊腔内见强回声团伴声影', measurement: '约 12 mm', origin: 'IMAGE', sourceRefs: ['11:1'], limitation: '' },
    { structure: '左肾', status: 'ABNORMAL', description: '左肾上极囊肿', measurement: '约 20 mm', origin: 'IMAGE', sourceRefs: [], limitation: '' },
  ],
  teacherFindings: [
    { structure: '胆囊', status: 'ABNORMAL', description: '胆囊腔内强回声团伴后方声影，随体位移动，符合结石', measurement: '约 12 mm', origin: 'IMAGE', sourceRefs: ['11:1'], limitation: '' },
  ],
  answerKey: [
    { findingIndex: 0, expected: 'ACCEPT', keyReasons: [], note: '来源图像可见强回声伴声影' },
    { findingIndex: 1, expected: 'REJECT', keyReasons: ['NO_SOURCE', 'BEYOND_PROVIDED_SCOPE'], note: '所给资料未包含肾脏切面' },
  ],
  disagreementNote: 'AI 在未提供肾脏切面时给出了肾脏所见。', publishedAt: new Date().toISOString(), submittedCount: 0,
  caseType: 'EXAM_FINDINGS', provenanceType: 'PUBLIC_DATASET', privacyConfirmedAt: new Date().toISOString(), stages: null, privacyHits: [],
  topic: 'DIGESTIVE', difficulty: 1, difficultyNote: null, difficultyAi: null, difficultyAiReasons: [], difficultyAiAt: null,
  track: 'IMAGING', group: 'ABDOMINAL_US', origin: 'LIBRARY',
}

/** Fictional classmates so the board has something to rank against in mock mode. */
const PEERS: { username: string; displayName: string; rates: Record<number, number>; at: number }[] = [
  { username: 'S101', displayName: '小林', rates: { 1: 1, [STAGED_ID]: 0.8 }, at: 1 },
  { username: 'S102', displayName: 'Lumen', rates: { 1: 0.5, [LAB_ID]: 1 }, at: 2 },
  { username: 'S103', displayName: 'S103', rates: { [STAGED_ID]: 0.6 }, at: 3 },
]
const ME = 'S-DEMO'
let myName = ME
/** Mirrors TrainingService.updateProfile: format first, then unique among display IDs and login usernames. */
function updateProfile(p?: { displayName?: string }): StudentProfile {
  const v = String(p?.displayName ?? '').trim()
  if (!DISPLAY_NAME_RULE.test(v)) fail(DISPLAY_NAME_HINT)
  if (PEERS.some(x => [x.username, x.displayName].some(n => n.toLowerCase() === v.toLowerCase()))) fail('该学生ID已被使用，请换一个')
  myName = v
  return { username: ME, displayName: myName }
}

let attempt: { status: 'IN_PROGRESS' | 'SUBMITTED'; startedAt: string; submittedAt: string | null; answers: TrainingAnswer[]; previewed: Set<string>; rate: number | null } | null = null
const challenge = () => ({ topic: attempt?.status === 'SUBMITTED' ? baseCase.topic : null, difficulty: baseCase.difficulty,
  scoreRate: attempt?.rate ?? null, points: pointsOf(attempt?.rate ?? null, baseCase.difficulty),
  track: baseCase.track, group: baseCase.group ?? 'OTHER', origin: baseCase.origin })

/** Same ordering as TrainingService.leaderboard. The mock layer drops the ?track= query, so it always returns the overall board. */
function leaderboard(): Leaderboard {
  const entry = (c: TrainingTeacherCase, mine: number | null, status: TrainingAttemptStatus | null) => ({ c, mine, status })
  const cases = [
    entry(baseCase, attempt?.status === 'SUBMITTED' ? attempt.rate : null, (attempt?.status ?? null) as TrainingAttemptStatus | null),
    entry(stagedMock.teacherCase(), stagedMock.myRate(), stagedMock.status() as TrainingAttemptStatus | null),
    entry(labMock.teacherCase(), labMock.myRate(), labMock.status() as TrainingAttemptStatus | null),
  ].filter(x => x.c.status === 'PUBLISHED').map(({ c, mine, status }) => ({ id: c.id, caseCode: c.caseCode, title: c.title, caseType: c.caseType,
    topic: c.topic, difficulty: c.difficulty, track: c.track, group: c.group ?? 'OTHER', origin: c.origin, provenanceType: c.provenanceType, publishedAt: c.publishedAt, fresh: freshOf(c), mine, status }))
  const people = [...PEERS, { username: ME, displayName: myName, rates: Object.fromEntries(cases.filter(c => c.mine != null).map(c => [c.id, c.mine!])), at: 9 }]
  const rows = people.map(p => {
    const rated = cases.filter(c => c.difficulty && p.rates[c.id] != null)
    const rates = rated.map(c => p.rates[c.id])
    return { username: p.username, displayName: p.displayName, at: p.at, solved: rated.length,
      points: rated.reduce((n, c) => n + (pointsOf(p.rates[c.id], c.difficulty) ?? 0), 0),
      avgRate: rates.length ? rates.reduce((a, b) => a + b, 0) / rates.length : 0 }
  }).filter(r => r.solved > 0)
    .sort((a, b) => b.points - a.points || b.avgRate - a.avgRate || a.at - b.at)
  const ranking: RankRow[] = rows.map((r, i) => ({ rank: i + 1, studentId: r.displayName, points: r.points, solved: r.solved, avgRate: r.avgRate, me: r.username === ME }))
  const mine = ranking.find(r => r.me)
  const tracks = TRAINING_TRACKS.map(t => ({ track: t, label: TRAINING_TRACK_LABEL[t], groups: TRAINING_GROUPS[t].map(([g, label]) => ({ group: g, label,
    cases: cases.filter(c => c.track === t && c.group === g)
      .sort((a, b) => (a.difficulty ?? 99) - (b.difficulty ?? 99))
      .map((c): LeaderCase => {
        const all = people.map(p => p.rates[c.id]).filter((r): r is number => r != null)
        return { id: c.id, caseCode: c.caseCode, title: c.title, caseType: c.caseType, difficulty: c.difficulty, challengers: all.length,
          avgRate: all.length >= 3 ? all.reduce((a, b) => a + b, 0) / all.length : null,
          myStatus: c.status ?? 'NOT_STARTED', myRate: c.mine, myPoints: pointsOf(c.mine, c.difficulty), maxPoints: (c.difficulty ?? 0) * POINTS_PER_STAR,
          origin: c.origin, publishedAt: c.publishedAt, fresh: c.fresh, topic: c.mine != null ? c.topic : null,
          provenanceType: c.provenanceType }
      }) })).filter(g => g.cases.length) }))
  return { track: null, group: null, tracks, ranking,
    me: mine ? { rank: mine.rank, points: mine.points, solved: mine.solved, avgRate: mine.avgRate } : { rank: null, points: 0, solved: 0, avgRate: null } }
}
let invites: TrainingInvite[] = [{ id: 1, label: '本地演示', maxUses: 50, usedCount: 0, expiresAt: '2030-12-31T23:59:59', enabled: true, createdAt: new Date().toISOString(), code: null }]
const assignmentMap: Record<number, number[]> = { 1: [1], [STAGED_ID]: [1], [LAB_ID]: [1] }
let consentMock: TrainingConsentSummary | null = null
let captureMock: any = null

function fail(message: string): never { throw new Error(message) }

function detail(): TrainingCaseDetail {
  const submitted = attempt?.status === 'SUBMITTED'
  return {
    id: baseCase.id, caseCode: baseCase.caseCode, title: baseCase.title, profile: baseCase.profile as ExamProfile, category: baseCase.category,
    provenanceType: baseCase.provenanceType, provenance: null, derivationNote: null, sources: baseCase.sources, aiFindings: baseCase.aiFindings,
    qualityIssues: [], missingInformation: ['未提供肾脏切面'],
    attemptStatus: attempt?.status ?? null, startedAt: attempt?.startedAt ?? null, submittedAt: attempt?.submittedAt ?? null,
    answers: attempt?.answers ?? [], previewedRefs: attempt ? [...attempt.previewed] : [],
    teacherFindings: submitted ? baseCase.teacherFindings : null,
    answerKey: submitted ? baseCase.answerKey as TrainingAnswerKey[] : null,
    disagreementNote: submitted ? baseCase.disagreementNote : null,
    ...challenge(),
  }
}

/** Every mock case in student view; the AI tutor reads the same data the pages show. */
const allDetails = (): AiMockDetail[] => [detail(), stagedMock.detail(), labMock.detail()]
const aiDetail = (id: number) => allDetails().find(d => d.id === id) ?? fail('案例不存在')
const AI_ROUTE = /^cases\/(\d+)\/ai\/(notes|explain|follow-up)$/

function requireAttempt() { return attempt ?? fail('请先开始作答') }

const S = `cases/${STAGED_ID}`
const STAGE_SUBMIT = new RegExp('^' + S + '/stages/(\\d)/submit$')
const STAGE_ANSWER = new RegExp('^' + S + '/stages/(\\d)/answer$')
const STAGE_ASK = new RegExp('^' + S + '/stages/1/questions/([^/]+)$')
const STAGED_FINDING = new RegExp('^' + S + '/answers/(\\d+)$')
const STAGED_PREVIEW = new RegExp('^' + S + '/sources/([^/]+)/preview$')
const STAGE_EDIT = new RegExp('^teacher/cases/' + STAGED_ID + '/stages/(\\d)$')
const L = `cases/${LAB_ID}`
const LAB_SUBMIT = new RegExp('^' + L + '/stages/(\\d)/submit$')
const LAB_ANSWER = new RegExp('^' + L + '/stages/(\\d)/answer$')
const LAB_EDIT = new RegExp('^teacher/cases/' + LAB_ID + '/stages/(\\d)$')
const REVIEWS = /^teacher\/cases\/\d+\/reviews$/

export const trainingMockHandlers: Record<string, Handler> = {
  'POST /api/doctor/student-register': async (p: { username: string; inviteCode: string }) => {
    if ((p?.inviteCode || '').replace(/[\s-]/g, '').toUpperCase() !== 'DEMO1TRAIN') fail('邀请码无效或已用完')
    if (!STUDENT_USERNAME_RULE.test((p?.username || '').trim())) fail(STUDENT_USERNAME_HINT)
    return { data: { username: p.username } }
  },
  'GET /api/training/*': async (_p?: any, path = '', query?: URLSearchParams) => {
    const rest = path.replace('/api/training/', '')
    const ai = rest.match(AI_ROUTE)
    if (ai?.[2] === 'notes') return { data: aiMock.notes(Number(ai[1]), aiDetail(Number(ai[1])), Number(query?.get('stage')) || null) }
    if (rest === 'me/report') return { data: aiMock.report(allDetails()) }
    if (rest === 'me/profile') return { data: { username: ME, displayName: myName } }
    if (rest === 'cases') {
      return { data: [{ id: 1, caseCode: baseCase.caseCode, title: baseCase.title, profile: baseCase.profile, category: baseCase.category,
        findingCount: baseCase.aiFindings.length, attemptStatus: attempt?.status ?? null, submittedAt: attempt?.submittedAt ?? null,
        caseType: 'EXAM_FINDINGS', currentStage: 1, ...challenge(), provenanceType: baseCase.provenanceType,
        publishedAt: baseCase.publishedAt, fresh: freshOf(baseCase) }, stagedMock.summary(), labMock.summary()] }
    }
    if (rest === 'leaderboard') return { data: leaderboard() }
    if (rest === `${S}/staged`) return { data: stagedMock.detail() }
    if (rest === `${L}/staged`) return { data: labMock.detail() }
    const stagedPreview = rest.match(STAGED_PREVIEW)
    if (stagedPreview) {
      stagedMock.preview(decodeURIComponent(stagedPreview[1]))
      return { data: { pageCount: 1, page: 1, dataUrl: PIXEL, extractedText: '' } }
    }
    const preview = rest.match(/^cases\/1\/sources\/([^/]+)\/preview$/)
    if (preview) {
      const ref = decodeURIComponent(preview[1])
      if (!baseCase.sources.some(s => s.ref === ref)) fail('该资料不属于本案例')
      requireAttempt().previewed.add(ref)
      return { data: { pageCount: 1, page: 1, dataUrl: PIXEL, extractedText: '' } }
    }
    if (rest === 'cases/1') return { data: detail() }
    if (rest === 'teacher/cases') return { data: [baseCase, stagedMock.teacherCase(), labMock.teacherCase()].map(c => ({ ...c, assignedInviteIds: [...(assignmentMap[c.id] || [])] })) }
    if (rest === 'teacher/case-assignments') return { data: Object.entries(assignmentMap).flatMap(([caseId, inviteIds]) => inviteIds.map(inviteId => ({ caseId: Number(caseId), inviteId }))) }
    const consent = rest.match(/^teacher\/cases\/(\d+)\/consent$/)
    if (consent) {
      return { data: Number(consent[1]) === baseCase.id ? consentMock : null }
    }
    if (rest === 'teacher/invites') return { data: invites }
    if (rest === 'teacher/source-visits') return { data: [{ registrationId: 4, patientName: '赵丽华', age: 35, gender: '女', visitDate: '2026-06-23', departmentName: '神经内科', status: 'COMPLETED', triageReady: true, consultationReady: true, examCount: 1, confirmedExamCount: 1, labCount: 1, completedLabCount: 1, missingStages: [], ready: true }] }
    const capture = rest.match(/^teacher\/capture\/(\d+)$/)
    if (capture) return { data: captureMock || { captureJobId: Number(capture[1]), registrationId: 4, status: 'READY_FOR_REVIEW', currentStage: '等待医生复核', progress: 100, failureReason: null, caseId: STAGED_ID, sourceVersionHash: null, timeline: [{ eventType: 'DEIDENTIFICATION', status: 'COMPLETED', sourceCount: 1, versionHash: null, summary: '服务器扫描通过，AI 脱敏结果待教师复核', createdAt: new Date().toISOString() }], createdAt: new Date().toISOString(), updatedAt: new Date().toISOString() } }
    // 医学审核：模拟数据不预置任何审核记录。
    if (rest === 'teacher/reviews') return { data: [] }
    if (rest === 'teacher/reviews/coverage') return { data: { rows: [], gaps: [], published: 0, approved: 0 } }
    if (REVIEWS.test(rest)) return { data: [] }
    return fail('案例不存在')
  },
  'POST /api/training/*': async (p?: any, path = '') => {
    const rest = path.replace('/api/training/', '')
    if (rest === 'cases/1/attempt') {
      attempt ??= { status: 'IN_PROGRESS', startedAt: new Date().toISOString(), submittedAt: null, answers: [], previewed: new Set(), rate: null }
      return { data: detail() }
    }
    if (rest === 'cases/1/events' || rest === `${S}/events` || rest === `${L}/events`) return { data: null }
    if (rest === `${S}/stages/1/ask`) return { data: aiMock.ask(STAGED_ID, p) }
    const ai = rest.match(AI_ROUTE)
    if (ai?.[2] === 'explain') return { data: aiMock.explain(Number(ai[1]), aiDetail(Number(ai[1])), p?.stageNo ?? null) }
    if (ai?.[2] === 'follow-up') return { data: aiMock.followUp(Number(ai[1]), aiDetail(Number(ai[1])), p) }
    if (rest === 'me/report') return { data: aiMock.generateReport(allDetails()) }
    if (rest === `${S}/staged/attempt`) return { data: stagedMock.start() }
    if (rest === `${L}/staged/attempt`) return { data: labMock.start() }
    if (rest === `${L}/stages/1/step`) return { data: labMock.step(p) }
    const labSubmit = rest.match(LAB_SUBMIT)
    if (labSubmit) return { data: labMock.submit(Number(labSubmit[1])) }
    const ask = rest.match(STAGE_ASK)
    if (ask) return { data: stagedMock.ask(decodeURIComponent(ask[1])) }
    const stageSubmit = rest.match(STAGE_SUBMIT)
    if (stageSubmit) return { data: stagedMock.submit(Number(stageSubmit[1])) }
    if (rest === 'cases/1/submit') {
      const a = requireAttempt()
      if (a.status === 'SUBMITTED') fail('已提交，不能重复提交')
      baseCase.aiFindings.forEach((_, i) => {
        const ans = a.answers.find(x => x.findingIndex === i)
        if (!ans) fail(`还有第${i + 1}条所见未作答`)
        if (ans.decision === 'REJECT' && !ans.reasons.length) fail(`第${i + 1}条选择拒绝时至少选一个理由`)
      })
      const matched = baseCase.answerKey.filter(k => a.answers.find(x => x.findingIndex === k.findingIndex)?.decision === k.expected).length
      a.rate = Math.round(matched / baseCase.answerKey.length * 1e4) / 1e4
      a.status = 'SUBMITTED'; a.submittedAt = new Date().toISOString(); baseCase.submittedCount += 1
      return { data: detail() }
    }
    if (rest === 'teacher/invites') {
      const invite: TrainingInvite = { id: invites.length + 1, label: p.label, maxUses: p.maxUses, usedCount: 0, expiresAt: p.expiresAt, enabled: true, createdAt: new Date().toISOString(), code: 'MOCK2-CODE3' }
      invites = [invite, ...invites]
      return { data: invite }
    }
    if (rest === 'teacher/capture') {
      captureMock = { captureJobId: Date.now(), registrationId: Number(p?.registrationId || 4), status: 'READY_FOR_REVIEW', currentStage: '等待医生复核', progress: 100, failureReason: null, caseId: STAGED_ID, sourceVersionHash: null, timeline: [{ eventType: 'DEIDENTIFICATION', status: 'COMPLETED', sourceCount: 1, versionHash: null, summary: '服务器扫描通过，AI 脱敏结果待教师复核', createdAt: new Date().toISOString() }], createdAt: new Date().toISOString(), updatedAt: new Date().toISOString() }
      return { data: captureMock }
    }
    const retryCapture = rest.match(/^teacher\/capture\/(\d+)\/retry$/)
    if (retryCapture) return { data: captureMock }
    if (rest === `teacher/cases/${STAGED_ID}/difficulty/ai`) return { data: stagedMock.aiDifficulty() }
    if (rest === `teacher/cases/${STAGED_ID}/ai-draft`) return { data: stagedMock.aiDraft() }
    if (rest === `teacher/cases/${STAGED_ID}/ai-draft/apply`) return { data: stagedMock.applyAiDraft(p?.draft) }
    if (rest === 'teacher/cases/1/difficulty/ai') {
      Object.assign(baseCase, { difficultyAi: 2, difficultyAiAt: new Date().toISOString(),
        difficultyAiReasons: ['两条所见中一条缺少对应切面', '陷阱类型较常见'] })
      return { data: baseCase }
    }
    if (rest === 'teacher/cases/staged') {
      const created = stagedMock.createFromRegistration(p)
      assignmentMap[created.id] = []
      return { data: { ...created, assignedInviteIds: [] } }
    }
    if (rest === 'teacher/cases/lab-reading') {
      const created = labMock.createFromRegistration(p)
      assignmentMap[created.id] = []
      return { data: { ...created, assignedInviteIds: [] } }
    }
    if (rest === 'teacher/cases') fail('模拟模式无法从真实检查任务发布案例')
    const consentRequest = rest.match(/^teacher\/cases\/(\d+)\/consent-request$/)
    if (consentRequest) {
      const id = Number(consentRequest[1])
      const c = [baseCase, stagedMock.teacherCase(), labMock.teacherCase()].find(x => x.id === id)
      if (!c || c.provenanceType !== 'AUTHORIZED_DEIDENTIFIED') fail('只有已授权脱敏病例需要患者授权')
      const scopes = (p?.scopes || []) as TrainingConsentScope[]
      if (!scopes.length) fail('请选择授权范围')
      consentMock = { id: 1, caseId: id, caseCode: c.caseCode, title: c.title, caseType: c.caseType, scopes, grantedScopes: [], status: 'PENDING', caseRevision: c.contentRevision || 1, termsVersion: 'training-consent-v1', requestedAt: new Date().toISOString(), expiresAt: new Date(Date.now() + 7 * 86400000).toISOString(), decidedAt: null, decisionReason: null }
      return { data: consentMock }
    }
    if (REVIEWS.test(rest)) fail('模拟模式不记录医学审核')
    return fail('案例不存在')
  },
  'PUT /api/training/*': async (p?: any, path = '') => {
    const rest = path.replace('/api/training/', '')
    if (rest === 'me/profile') return { data: updateProfile(p) }
    const labAnswer = rest.match(LAB_ANSWER)
    if (labAnswer) return { data: labMock.save(Number(labAnswer[1]), p) }
    const labEdit = rest.match(LAB_EDIT)
    if (labEdit) return { data: labMock.updateStage(Number(labEdit[1]), p) }
    if (rest === `teacher/cases/${LAB_ID}`) return { data: labMock.updateCase(p) }
    const assignment = rest.match(/^teacher\/cases\/(\d+)\/assignments$/)
    if (assignment) {
      const id = Number(assignment[1]); assignmentMap[id] = Array.isArray(p?.inviteIds) ? p.inviteIds.map(Number).filter(Number.isFinite) : []
      const c = [baseCase, stagedMock.teacherCase(), labMock.teacherCase()].find(x => x.id === id)
      if (!c) fail('案例不存在')
      return { data: { ...c, assignedInviteIds: [...assignmentMap[id]] } }
    }
    const stageAnswer = rest.match(STAGE_ANSWER)
    if (stageAnswer) return { data: stagedMock.save(Number(stageAnswer[1]), p) }
    const stagedFinding = rest.match(STAGED_FINDING)
    if (stagedFinding) {
      // The server answers with the plain case detail; the staged page only reads answers from it.
      stagedMock.answerFinding(Number(stagedFinding[1]), p)
      const d = stagedMock.detail()
      return { data: { answers: d.findingAnswers, previewedRefs: d.previewedRefs } }
    }
    const stageEdit = rest.match(STAGE_EDIT)
    if (stageEdit) return { data: stagedMock.updateStage(Number(stageEdit[1]), p) }
    const mediaReview = rest.match(/^teacher\/cases\/(\d+)\/media-review$/)
    if (mediaReview) {
      const id = Number(mediaReview[1])
      const c = [baseCase, stagedMock.teacherCase(), labMock.teacherCase()].find(x => x.id === id)
      if (!c) fail('案例不存在')
      if (p?.confirmed === false) c.mediaReviewConfirmedAt = null
      else c.mediaReviewConfirmedAt = new Date().toISOString()
      return { data: c }
    }
    if (rest === `teacher/cases/${STAGED_ID}`) return { data: stagedMock.updateCase(p) }
    const answer = rest.match(/^cases\/1\/answers\/(\d+)$/)
    if (answer) {
      const a = requireAttempt(); const index = Number(answer[1])
      if (a.status === 'SUBMITTED') fail('已提交，答案不能再修改')
      const refs = baseCase.aiFindings[index]?.sourceRefs ?? fail('所见序号无效')
      if (refs.length && !refs.some(r => a.previewed.has(r))) fail('请先查看原图')
      a.answers = [...a.answers.filter(x => x.findingIndex !== index),
        { findingIndex: index, decision: p.decision, reasons: p.reasons ?? [], note: p.note ?? '', answeredAt: new Date().toISOString() }]
        .sort((x, y) => x.findingIndex - y.findingIndex)
      return { data: detail() }
    }
    const invite = rest.match(/^teacher\/invites\/(\d+)$/)
    if (invite) {
      invites = invites.map(i => i.id === Number(invite[1]) ? { ...i, ...p, code: null } : i)
      return { data: invites.find(i => i.id === Number(invite[1])) }
    }
    if (rest === 'teacher/cases/1') {
      const { privacyConfirmed, status, ...changes } = p
      checkMeta(baseCase, changes)
      // Same rule as the server: only a real change of student-visible content clears the confirmation.
      const same = (k: string) => JSON.stringify(changes[k] || null) === JSON.stringify((baseCase as unknown as Record<string, unknown>)[k] || null)
      const changed = ['title', 'provenance', 'derivationNote', 'answerKey', 'disagreementNote', 'provenanceType'].some(k => changes[k] !== undefined && !same(k))
      if (privacyConfirmed === true) baseCase.privacyConfirmedAt = new Date().toISOString()
      else if (privacyConfirmed === false || changed) baseCase.privacyConfirmedAt = null
      Object.assign(baseCase, changes, changes.group === '' ? { group: null } : {})
      if (status === 'PUBLISHED') {
        checkPublish(baseCase)
        baseCase.status = status
        baseCase.publishedAt = new Date().toISOString()
      } else if (status) baseCase.status = status
      return { data: baseCase }
    }
    return fail('案例不存在')
  },
}

const initialBase = structuredClone(baseCase)

/** For tests: forget the in-memory attempts and every change made through the teacher handlers. */
export function resetTrainingMock() {
  attempt = null; myName = ME; consentMock = null; captureMock = null; stagedMock.reset(); labMock.reset(); aiMock.reset()
  Object.assign(assignmentMap, { 1: [1], [STAGED_ID]: [1], [LAB_ID]: [1] })
  Object.assign(baseCase, structuredClone(initialBase))
}
