/**
 * 分阶段病例 Mock（案例 2，虚构患者）。规则与 TrainingService 保持一致：
 * 阶段按顺序解锁、提交后锁定并返回教师答案与得分、第 3 阶段固定使用教师的开单结果。
 */
import type {
  ConsultAnswer, ConsultContent, ConsultKey, ConsultQuestion, ConsultScore, LabJudge, OrderAnswer, OrderContent, OrderKey, OrderScore,
  ResultAnswer, ResultContent, ResultKey, ResultScore, StageView, StagedDetail, TrainingAnswer, TrainingAnswerKey,
  TrainingTeacherCase, TrainingTeacherStage, TrainingTrack,
  TrainingAiDraft,
} from '@/types/training'
import { POINTS_PER_STAR, TRAINING_GROUPS, TRAINING_TOPICS } from '@/types/training'

export const STAGED_ID = 2

const consult: ConsultContent = {
  age: 46, gender: '男', allergyHistory: '青霉素过敏', chiefComplaint: '咳嗽、咳痰两周，发热 3 天',
  presentIllness: '两周前受凉后咳嗽，咳少量白痰，3 天前出现发热，最高 38.6 ℃。', pastHistory: '高血压 5 年，规律服药。',
  physicalExam: 'T 38.2 ℃，右下肺可闻及湿啰音。',
  questions: [
    { id: 'fever', category: '问诊', prompt: '发热情况如何？', answer: '三天前开始发烧，最高量到 38.6 度，一阵一阵地发冷。' },
    { id: 'sputum', category: '问诊', prompt: '痰的颜色和量？', answer: '一开始就一点白痰，这三天变成黄脓痰了，量也多了。' },
    { id: 'smoke', category: '问诊', prompt: '平时抽烟喝酒吗？', answer: '烟不抽，酒偶尔喝一点。', after: ['sputum'] },
    { id: 'lung', category: '查体', prompt: '肺部听诊', answer: '右下肺可闻及湿啰音。' },
    { id: 'heart', category: '查体', prompt: '心脏听诊', answer: '心率 96 次/分，律齐，未闻及杂音。', after: ['lung'] },
  ],
}
const order: OrderContent = {
  options: [
    { code: 'EXAM:3', kind: 'EXAM', name: '胸部CT', category: '影像' },
    { code: 'EXAM:4', kind: 'EXAM', name: '头颅CT', category: '影像' },
    { code: 'LAB:5', kind: 'LAB', name: '血常规', category: '血液' },
    { code: 'LAB:6', kind: 'LAB', name: '肝功能', category: '生化' },
  ],
}
const result: ResultContent = {
  exams: [{
    itemName: '胸部CT', profile: 'CHEST_CT', firstIndex: 0,
    sources: [{ ref: 'M1:1', attachmentId: 0, page: 1, purpose: 'ORIGINAL_IMAGE', view: '肺窗', organ: '肺' }],
    findings: [
      { structure: '右肺下叶', status: 'ABNORMAL', description: '斑片状高密度影', measurement: '', origin: 'MODEL_OBSERVATION', sourceRefs: ['M1:1'], limitation: '' },
      { structure: '纵隔', status: 'NORMAL_VISIBLE', description: '未见肿大淋巴结', measurement: '', origin: 'MODEL_OBSERVATION', sourceRefs: [], limitation: '未提供纵隔窗' },
    ],
    qualityIssues: [], missingInformation: ['未提供纵隔窗'],
  }],
  labs: [{ itemName: '血常规', metrics: [
    { index: 0, name: '白细胞', value: '12.5', unit: '10^9/L', reference: '3.5-9.5' },
    { index: 1, name: '血红蛋白', value: '140', unit: 'g/L', reference: '130-175' },
  ] }],
}
const keys = {
  consult: { impression: '社区获得性肺炎', note: '发热、咳痰伴右下肺湿啰音', keyQuestions: ['fever', 'sputum', 'lung'] } as ConsultKey,
  order: { items: [
    { code: 'EXAM:3', level: 'REQUIRED', reason: '明确肺部病变' },
    { code: 'EXAM:4', level: 'UNNECESSARY', reason: null },
    { code: 'LAB:5', level: 'REQUIRED', reason: '评估感染' },
    { code: 'LAB:6', level: 'OPTIONAL', reason: null },
  ], note: null } as OrderKey,
  result: { labs: [{ index: 0, expected: 'HIGH', note: '提示细菌感染' }, { index: 1, expected: 'NORMAL', note: null }],
    teacherFindings: [{ itemName: '胸部CT', findings: [result.exams[0].findings[0]] }] } as ResultKey,
  findings: [
    { findingIndex: 0, expected: 'ACCEPT', keyReasons: [], note: '肺窗可见' },
    { findingIndex: 1, expected: 'REJECT', keyReasons: ['BEYOND_PROVIDED_SCOPE'], note: '没有纵隔窗无法判断' },
  ] as TrainingAnswerKey[],
}
const TYPES = ['CONSULT', 'ORDER', 'RESULT'] as const

// Same scoring as TrainingService: consult 30% / order 30% / result 40%; without key questions consult's share is redistributed.
export const orderRate = (o: OrderScore) =>
  Math.max(0, (o.requiredTotal ? o.requiredHit / o.requiredTotal : 1) - 0.1 * o.unnecessaryPicked.length)
export const resultRate = (r: ResultScore) =>
  r.findingTotal + r.labTotal ? (r.findingMatched + r.labMatched) / (r.findingTotal + r.labTotal) : 1
export function stagedRate(c: ConsultScore | null, o: OrderScore, r: ResultScore) {
  if (!c || !c.keyTotal) return (0.3 * orderRate(o) + 0.4 * resultRate(r)) / 0.7
  return 0.3 * (c.keyAsked / c.keyTotal) + 0.3 * orderRate(o) + 0.4 * resultRate(r)
}
export const pointsOf = (rate: number | null, stars: number | null) =>
  rate == null || stars == null ? null : Math.round(rate * stars * POINTS_PER_STAR)
export const TOPIC_OK = new Set<string>(TRAINING_TOPICS)
export const groupOk = (track: TrainingTrack, group: string) => TRAINING_GROUPS[track].some(([g]) => g === group)
/** Same rule as TrainingService.fresh: teacher-published within 14 days. */
export const freshOf = (c: Pick<TrainingTeacherCase, 'origin' | 'publishedAt'>) =>
  c.origin === 'TEACHER' && !!c.publishedAt && Date.now() - new Date(c.publishedAt).getTime() < 14 * 86400_000
/** Group, topic, stars and origin are board metadata; checks shared by every mock case. */
export function checkMeta(c: TrainingTeacherCase, p: Record<string, any>) {
  if (p.topic !== undefined && !TOPIC_OK.has(p.topic)) fail('专题无效')
  if (p.group !== undefined && p.group !== '' && !groupOk(c.track, p.group)) fail('分组不属于该专栏')
  if (p.origin !== undefined && p.origin !== 'LIBRARY' && p.origin !== 'TEACHER') fail('题目来源无效')
  if (p.provenanceType !== undefined && !['FICTIONAL', 'PUBLIC_DATASET', 'AUTHORIZED_DEIDENTIFIED'].includes(p.provenanceType)) fail('数据来源类型无效')
  if (p.difficulty != null && (p.difficulty < 1 || p.difficulty > 5)) fail('难度星级为1到5')
  if (p.difficulty != null && p.difficulty !== c.difficulty && c.submittedCount > 0) fail('已有学生提交，不能再修改难度')
}
export function checkPublish(c: TrainingTeacherCase) {
  if (!c.topic || !c.difficulty) fail('发布前请选择专题和难度星级')
  if (!c.group && c.caseType !== 'EXAM_FINDINGS') fail('发布前请选择分组')
  if (!c.provenanceType) fail('请选择数据来源类型')
  if (c.privacyHits?.length) fail('请先清除隐私扫描命中项')
  if (!c.privacyConfirmedAt) fail('发布前请确认已核对病例中不含可识别患者身份的信息')
}

interface Attempt {
  status: 'IN_PROGRESS' | 'SUBMITTED'; stage: number; startedAt: string; submittedAt: string | null
  answers: Record<number, unknown>; scores: Record<number, unknown>; submitted: Record<number, string>
  findings: TrainingAnswer[]; previewed: Set<string>; rate: number | null
}
let attempt: Attempt | null = null
let teacher: TrainingTeacherCase = initialTeacher()

function initialTeacher(): TrainingTeacherCase {
  return {
    id: STAGED_ID, caseCode: 'SC-PNEU-01', title: '咳嗽两周伴发热（虚构病例）', profile: 'CHEST_CT', category: 'ABNORMAL', scenarioId: null,
    status: 'PUBLISHED', sourceOrderId: null, sourceTaskId: null, sourceVersion: 1, provenance: '虚构患者，教学演示', derivationNote: '', sortOrder: 1,
    sources: result.exams[0].sources, aiFindings: result.exams[0].findings, teacherFindings: keys.result.teacherFindings[0].findings,
    answerKey: keys.findings, disagreementNote: 'AI 在没有纵隔窗时给出了纵隔所见。', publishedAt: new Date().toISOString(), submittedCount: 0,
    caseType: 'STAGED', provenanceType: 'FICTIONAL', privacyConfirmedAt: new Date().toISOString(),
    stages: [
      { stageNo: 1, stageType: 'CONSULT', content: consult, key: keys.consult },
      { stageNo: 2, stageType: 'ORDER', content: order, key: keys.order },
      { stageNo: 3, stageType: 'RESULT', content: result, key: keys.result },
    ], privacyHits: [],
    topic: 'RESPIRATORY', difficulty: 2, difficultyNote: null, difficultyAi: null, difficultyAiReasons: [], difficultyAiAt: null,
    track: 'CLINICAL', group: 'FEVER', origin: 'LIBRARY',
  }
}
// The topic would give the diagnosis direction away, so it only shows after submitting.
const challenge = () => ({ topic: attempt?.status === 'SUBMITTED' ? teacher.topic : null, difficulty: teacher.difficulty,
  scoreRate: attempt?.rate ?? null, points: pointsOf(attempt?.rate ?? null, teacher.difficulty),
  track: teacher.track, group: teacher.group ?? 'OTHER', origin: teacher.origin })

function fail(message: string): never { throw new Error(message) }
const stageOf = (no: number) => teacher.stages!.find(s => s.stageNo === no)!

function detail(): StagedDetail {
  const done = attempt?.status === 'SUBMITTED'
  const stages: StageView[] = teacher.stages!.map(st => {
    const submitted = !!attempt?.submitted[st.stageNo]
    const open = !!attempt && !done && attempt.stage === st.stageNo
    if (!submitted && !open) return { stageNo: st.stageNo, stageType: st.stageType, status: 'LOCKED', content: null, answer: null, key: null, score: null, submittedAt: null }
    const key = !submitted ? null : st.stageType === 'RESULT'
      ? { findings: teacher.answerKey, labs: (st.key as ResultKey).labs, teacherFindings: (st.key as ResultKey).teacherFindings }
      : st.key as ConsultKey | OrderKey
    return {
      stageNo: st.stageNo, stageType: st.stageType, status: submitted ? 'SUBMITTED' : 'OPEN',
      content: st.stageType === 'CONSULT' && !submitted ? maskConsult(st.content as ConsultContent) : st.content,
      answer: (attempt!.answers[st.stageNo] ?? null) as StageView['answer'], key,
      score: (attempt!.scores[st.stageNo] ?? null) as StageView['score'], submittedAt: attempt!.submitted[st.stageNo] ?? null,
    }
  })
  return {
    id: STAGED_ID, caseCode: teacher.caseCode, title: teacher.title, category: teacher.category, provenanceType: teacher.provenanceType,
    provenance: teacher.provenance, derivationNote: teacher.derivationNote || null,
    attemptStatus: attempt?.status ?? null, currentStage: attempt?.stage ?? 1, startedAt: attempt?.startedAt ?? null, submittedAt: attempt?.submittedAt ?? null,
    stages, findingAnswers: attempt && attempt.stage >= 3 ? attempt.findings : [], previewedRefs: attempt ? [...attempt.previewed] : [],
    disagreementNote: done ? teacher.disagreementNote : null,
    ...challenge(),
  }
}

/** A question is open when it has no prerequisite or any of its `after` ids was asked (same rule as ConsultQuestion.unlocked). */
export const unlocked = (q: ConsultQuestion, asked: Iterable<string>) => !q.after?.length || q.after.some(id => new Set(asked).has(id))

/**
 * Same masking as the server: basics and chief complaint, only the questions unlocked so far (without their `after`),
 * and the answers of asked questions only.
 */
function maskConsult(c: ConsultContent): ConsultContent {
  if (!c.questions?.length) return c
  const asked = new Set((attempt?.answers[1] as ConsultAnswer | undefined)?.asked ?? [])
  return { ...c, presentIllness: null, pastHistory: null, physicalExam: null,
    questions: c.questions.filter(q => unlocked(q, asked)).map(({ after: _after, ...q }) => ({ ...q, answer: asked.has(q.id) ? q.answer : null })) }
}

export function scoreConsult(content: ConsultContent, key: ConsultKey, answer: ConsultAnswer): ConsultScore {
  const ids = new Set((content.questions ?? []).map(q => q.id))
  const asked = new Set((answer.asked ?? []).filter(id => ids.has(id)))
  const keys = (key.keyQuestions ?? []).filter(id => ids.has(id))
  const missedKey = keys.filter(k => !asked.has(k))
  return { questionTotal: ids.size, totalAsked: asked.size, keyTotal: keys.length, keyAsked: keys.length - missedKey.length, missedKey }
}

function openStage(no: number) {
  const a = attempt ?? fail('请先开始作答')
  if (a.submitted[no]) fail('该阶段已提交，不能再修改')
  if (a.status === 'SUBMITTED' || a.stage !== no) fail('请先完成上一阶段')
  return a
}

export function scoreOrder(key: OrderKey, answer: OrderAnswer): OrderScore {
  const level = (code: string) => key.items.find(k => k.code === code)?.level ?? 'UNNECESSARY'
  const picked = new Set(answer.picks.map(p => p.code))
  const required = key.items.filter(k => k.level === 'REQUIRED').map(k => k.code)
  return {
    requiredTotal: required.length, requiredHit: required.filter(c => picked.has(c)).length,
    missedRequired: required.filter(c => !picked.has(c)),
    unnecessaryPicked: [...picked].filter(c => level(c) === 'UNNECESSARY'),
    optionalPicked: [...picked].filter(c => level(c) === 'OPTIONAL'),
  }
}

export const stagedMock = {
  summary() {
    return { id: STAGED_ID, caseCode: teacher.caseCode, title: teacher.title, profile: teacher.profile, category: teacher.category,
      findingCount: teacher.aiFindings.length, attemptStatus: attempt?.status ?? null, submittedAt: attempt?.submittedAt ?? null,
      caseType: 'STAGED' as const, currentStage: attempt?.stage ?? 1, ...challenge(),
      provenanceType: teacher.provenanceType, publishedAt: teacher.publishedAt, fresh: freshOf(teacher) }
  },
  /** For the board: this student's rate, or null before submitting. */
  myRate() { return attempt?.status === 'SUBMITTED' ? attempt.rate : null },
  status() { return attempt?.status ?? null },
  teacherCase() { return teacher },
  detail,
  start() {
    attempt ??= { status: 'IN_PROGRESS', stage: 1, startedAt: new Date().toISOString(), submittedAt: null, answers: {}, scores: {}, submitted: {}, findings: [], previewed: new Set(), rate: null }
    return detail()
  },
  preview(ref: string) {
    if (!result.exams.some(e => e.sources.some(s => s.ref === ref))) fail('该资料不属于本案例')
    const a = attempt ?? fail('请先开始作答')
    if (a.stage < 3) fail('请先完成上一阶段')
    a.previewed.add(ref)
  },
  answerFinding(index: number, p: { decision: TrainingAnswer['decision']; reasons?: TrainingAnswer['reasons']; note?: string }) {
    const a = attempt ?? fail('请先开始作答')
    if (a.status === 'SUBMITTED') fail('已提交，答案不能再修改')
    if (a.stage < 3) fail('请先完成上一阶段')
    const refs = teacher.aiFindings[index]?.sourceRefs ?? fail('所见条目不存在')
    if (refs.length && !refs.some(r => a.previewed.has(r))) fail('请先查看原图')
    a.findings = [...a.findings.filter(x => x.findingIndex !== index),
      { findingIndex: index, decision: p.decision, reasons: p.reasons ?? [], note: p.note ?? '', answeredAt: new Date().toISOString() }]
      .sort((x, y) => x.findingIndex - y.findingIndex)
  },
  ask(questionId: string) {
    const a = openStage(1)
    const content = stageOf(1).content as ConsultContent
    const q = content.questions?.find(x => x.id === questionId) ?? fail('问题不存在')
    const prev = (a.answers[1] as ConsultAnswer | undefined) ?? { impression: null }
    const asked = prev.asked ?? []
    if (!unlocked(q, asked)) fail('请先问相关问题')
    if (!asked.includes(questionId)) a.answers[1] = { ...prev, asked: [...asked, questionId] }
    return detail()
  },
  save(no: number, body: any) {
    const a = openStage(no)
    // The asked list is server-owned: a draft save only changes the impression.
    if (no === 1) body = { impression: body?.impression ?? null, asked: (a.answers[1] as ConsultAnswer | undefined)?.asked ?? null }
    if (no === 2) {
      const codes = new Set(order.options.map(o => o.code))
      for (const p of body?.picks ?? []) if (!codes.has(p.code)) fail('所选项目不在本案例的开单范围内')
    }
    a.answers[no] = body
    return detail()
  },
  submit(no: number) {
    const a = openStage(no)
    const body = a.answers[no] as any
    let score: ConsultScore | OrderScore | ResultScore | null = null
    if (no === 1) {
      if (!(body as ConsultAnswer | undefined)?.impression?.trim()) fail('请先写下初步判断')
      const content = stageOf(1).content as ConsultContent
      if (content.questions?.length) {
        if (!(body as ConsultAnswer).asked?.length) fail('请先向患者问诊或查体，至少选择一项')
        score = scoreConsult(content, stageOf(1).key as ConsultKey, body)
      }
    }
    if (no === 2) {
      if (!(body as OrderAnswer | undefined)?.picks?.length) fail('请至少选择一项检查或检验')
      score = scoreOrder(stageOf(2).key as OrderKey, body)
    }
    if (no === 3) {
      teacher.aiFindings.forEach((_, i) => {
        const x = a.findings.find(f => f.findingIndex === i)
        if (!x) fail(`还有第${i + 1}条所见未作答`)
        if (x.decision === 'REJECT' && !x.reasons.length) fail(`第${i + 1}条选择拒绝时至少选一个理由`)
      })
      const labs: LabJudge[] = (body as ResultAnswer | undefined)?.labs ?? []
      const total = result.labs.reduce((n, b) => n + b.metrics.length, 0)
      for (let i = 0; i < total; i++) if (!labs.some(l => l.index === i)) fail(`还有第${i + 1}项检验指标未判断`)
      const labKeys = (stageOf(3).key as ResultKey).labs
      score = {
        findingTotal: teacher.answerKey.length,
        findingMatched: teacher.answerKey.filter(k => a.findings.find(f => f.findingIndex === k.findingIndex)?.decision === k.expected).length,
        labTotal: total, labMatched: labKeys.filter(k => labs.find(l => l.index === k.index)?.flag === k.expected).length,
      }
    }
    a.scores[no] = score
    a.submitted[no] = new Date().toISOString()
    if (no >= 3) {
      a.rate = Math.round(stagedRate(a.scores[1] as ConsultScore | null, a.scores[2] as OrderScore, score as ResultScore) * 1e4) / 1e4
      a.status = 'SUBMITTED'; a.submittedAt = a.submitted[no]; teacher.submittedCount += 1 } else a.stage = no + 1
    return detail()
  },
  createFromRegistration(p: { registrationId: number; caseCode: string; title: string; provenanceType: string }) {
    if (!p?.provenanceType) fail('请选择数据来源类型')
    if (p.registrationId !== 9) fail('该挂号没有已确认的检查所见或已完成的检验结果（模拟模式只有挂号 9）')
    teacher = { ...initialTeacher(), ...p, id: STAGED_ID, status: 'DRAFT', publishedAt: null, privacyConfirmedAt: null } as TrainingTeacherCase
    return teacher
  },
  updateStage(no: number, p: { content?: ConsultContent; key?: unknown }) {
    if (teacher.status !== 'DRAFT') fail('已发布的案例不能修改，请下线后新建版本')
    if (p.content && no !== 1) fail('开单和结果阶段的内容来自原始记录，不能修改')
    teacher.stages = teacher.stages!.map((s): TrainingTeacherStage => s.stageNo !== no ? s : {
      ...s, content: p.content ?? s.content,
      key: !p.key ? s.key : no === 3 ? { ...(s.key as ResultKey), labs: (p.key as { labs: ResultKey['labs'] }).labs } : p.key as ConsultKey | OrderKey,
    })
    teacher = { ...teacher, privacyConfirmedAt: null }
    return teacher
  },
  updateCase(p: Record<string, any>) {
    const { privacyConfirmed, status, ...rest } = p
    checkMeta(teacher, rest)
    if (rest.group === '') rest.group = null
    teacher = { ...teacher, ...rest }
    // Board metadata is not case content, so it leaves the privacy confirmation alone.
    for (const k of ['topic', 'difficulty', 'difficultyNote', 'group', 'origin']) delete rest[k]
    if (privacyConfirmed === true) teacher.privacyConfirmedAt = new Date().toISOString()
    else if (privacyConfirmed === false || Object.keys(rest).length) teacher.privacyConfirmedAt = null
    if (status === 'PUBLISHED' && teacher.status !== 'PUBLISHED') {
      checkPublish(teacher)
      if (!teacher.privacyConfirmedAt) fail('发布前请确认已核对病例中不含可识别患者身份的信息')
      teacher = { ...teacher, status, publishedAt: new Date().toISOString() }
    } else if (status) teacher = { ...teacher, status }
    return teacher
  },
  aiDifficulty() {
    teacher = { ...teacher, difficultyAi: 3, difficultyAiAt: new Date().toISOString(),
      difficultyAiReasons: ['关键线索（痰色变化、肺部啰音）需要主动问到', '开单中有一个不必要的头颅CT干扰项', '纵隔所见需要识别超出资料范围'] }
    return teacher
  },
  aiDraft(): TrainingAiDraft {
    const c = stageOf(1).content as ConsultContent
    return {
      suggestedTitle: teacher.title,
      scenario: c.chiefComplaint,
      impression: '社区获得性肺炎',
      note: '由发热、咳痰和右下肺湿啰音组成首要判断，需由医生核对。',
      questions: (c.questions || []).slice(0, 5).map((q, i) => ({
        id: `q${i + 1}`, category: q.category, prompt: q.prompt, answer: q.answer || '资料未记录', key: i < 3, after: i > 1 ? [`q${i}`] : [],
      })),
      difficulty: 3,
      difficultyReasons: ['关键线索需要主动问到', '需要区分感染表现与无关信息'],
      reviewChecklist: ['确认问题和回答只来自脱敏快照', '核对关键问题与医学教学目标', '确认患者授权范围覆盖文字和 AI 教学处理'],
      modelUsed: true,
    }
  },
  applyAiDraft(draft: TrainingAiDraft) {
    if (teacher.status !== 'DRAFT') fail('已发布的案例不能修改，请下线后新建版本')
    const stage = stageOf(1)
    const old = stage.content as ConsultContent
    stage.content = { ...old, questions: draft.questions.map(q => ({ id: q.id, category: q.category, prompt: q.prompt, answer: q.answer, after: q.after })) }
    stage.key = { impression: draft.impression, note: draft.note, keyQuestions: draft.questions.filter(q => q.key).map(q => q.id) }
    teacher = { ...teacher, stages: [...teacher.stages!], privacyConfirmedAt: null, contentRevision: (teacher.contentRevision || 1) + 1 }
    return teacher
  },
  reset() { attempt = null; teacher = initialTeacher() },
}
