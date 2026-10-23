/**
 * 检验判读 Mock（案例 3，虚构数值）。规则与 TrainingService 保持一致：
 * 只有一个 LAB 阶段，提交即完成；提交前不下发答案和专题。
 * 默认是分步剧本题（按步作答，视图按星级隐藏参考范围）；legacy() 切回逐项判断偏高/偏低的旧题。
 */
import type {
  LabJudge, LabOption, LabScript, PriorLab, ReadingAnswer, ReadingContent, ReadingKey, ReadingScore, ResultAnswer, ResultScore, StagedDetail,
  StepChoice, TrainingTeacherCase,
} from '@/types/training'
import { checkMeta, checkPublish, freshOf, pointsOf } from './trainingStagedMock'
import { cleanStep, readingView, scoreScript } from './trainingLabScript'

export const LAB_ID = 3

const legacyContent: ReadingContent = {
  age: 34, gender: '女', context: '入职体检',
  labs: [{ itemName: '血常规', metrics: [
    { index: 0, name: '白细胞', value: '6.2', unit: '10^9/L', reference: '3.5-9.5' },
    { index: 1, name: '血红蛋白', value: '121', unit: 'g/L', reference: '男 130-175；女 115-150' },
    { index: 2, name: '血小板', value: '98', unit: '10^9/L', reference: '125-350' },
  ] }],
}
const legacyKey: ReadingKey = {
  labs: [{ index: 0, expected: 'NORMAL', note: null }, { index: 1, expected: 'NORMAL', note: '女性下限 115' }, { index: 2, expected: 'LOW', note: null }],
  note: '血红蛋白要按女性参考范围判断。',
}

const opt = (id: string, text: string, credit: number, feedback: string): LabOption => ({ id, text, credit, feedback })
const content: ReadingContent = {
  age: 34, gender: '女', context: '入职体检，自己说近半年爬两层楼就累',
  labs: [{ itemName: '血常规', metrics: [
    { index: 0, name: '白细胞', value: '6.2', unit: '10^9/L', reference: '3.5-9.5' },
    { index: 1, name: '红细胞', value: '4.30', unit: '10^12/L', reference: '女 3.8-5.1' },
    { index: 2, name: '血红蛋白', value: '92', unit: 'g/L', reference: '女 115-150' },
    { index: 3, name: '平均红细胞体积', value: '68', unit: 'fL', reference: '82-100' },
    { index: 4, name: '平均血红蛋白量', value: '21.4', unit: 'pg', reference: '27-34' },
    { index: 5, name: '红细胞分布宽度', value: '17.8', unit: '%', reference: '11.5-14.5' },
    { index: 6, name: '血小板', value: '380', unit: '10^9/L', reference: '125-350' },
  ] }],
  priors: [{ label: '去年体检', labs: [{ itemName: '血常规', metrics: [
    { index: 2, name: '血红蛋白', value: '118', unit: 'g/L', reference: '女 115-150' },
    { index: 3, name: '平均红细胞体积', value: '83', unit: 'fL', reference: '82-100' },
  ] }] }],
}
// Mentzer index = 68 / 4.30 = 15.81
const script: LabScript = {
  kind: 'MAIN',
  nodes: [
    { id: 'm1', type: 'MARK', prompt: '先把你认为关键的异常指标勾出来。', targets: [2, 3, 4], acceptable: [5, 6],
      explain: '血红蛋白低，同时平均红细胞体积和平均血红蛋白量都低，是这份报告的主线。' },
    { id: 's1', type: 'SINGLE', prompt: '按红细胞形态，这属于哪一类贫血？', options: [
      opt('a', '小细胞低色素性', 1, '平均红细胞体积 < 80 fL、平均血红蛋白量 < 27 pg。'),
      opt('b', '正细胞性', 0, '平均红细胞体积已经明显低于下限。'),
      opt('c', '大细胞性', 0, '方向反了：平均红细胞体积是降低的。'),
      opt('d', '单凭血常规分不出来', 0, '红细胞指数足够先做形态分类。'),
    ] },
    { id: 'n1', type: 'NUMBER', intro: '小细胞贫血常用 Mentzer 指数初步区分缺铁和地中海贫血。',
      prompt: '算出 Mentzer 指数（平均红细胞体积 ÷ 红细胞计数），保留一位小数。', number: { value: 15.8, tolerance: 0.3, unit: null },
      explain: '68 ÷ 4.30 ≈ 15.8，大于 13 更支持缺铁。' },
    { id: 'x1', type: 'MULTI', prompt: '下一步你想加做哪些检查？可多选。', options: [
      { id: 'f', text: '血清铁蛋白', level: 'REQUIRED', feedback: '判断铁储备的首选指标。', reveal: ['fe'] },
      { id: 't', text: '血清铁 + 总铁结合力', level: 'OPTIONAL', feedback: '可以佐证，但铁蛋白更直接。', reveal: ['ti'] },
      { id: 'h', text: '血红蛋白电泳', level: 'OPTIONAL', feedback: '铁蛋白正常时再考虑。' },
      { id: 'b', text: '骨髓穿刺', level: 'UNNECESSARY', feedback: '有创，目前没有指征。', reveal: ['bm'] },
    ] },
    { id: 's2', type: 'SINGLE', prompt: '结合新结果，你的判断是？', options: [
      opt('a', '缺铁性贫血，还要追查丢铁的原因', 1, '成年女性要问月经量和消化道出血。'),
      opt('b', '缺铁性贫血，补铁就行', 0.5, '诊断对，但缺铁本身需要找原因。'),
      opt('c', '地中海贫血', 0, '铁蛋白低、Mentzer 指数 > 13，都不支持。'),
      opt('d', '慢性病贫血', 0, '慢性病贫血的铁蛋白通常正常或升高。'),
    ], explain: '和去年相比血红蛋白从 118 降到 92，平均红细胞体积从 83 降到 68，是逐渐加重的缺铁。' },
  ],
  blocks: [
    { id: 'fe', title: '铁蛋白结果', lab: { itemName: '铁代谢', metrics: [{ index: 0, name: '血清铁蛋白', value: '6', unit: 'ng/mL', reference: '女 13-150' }] } },
    { id: 'ti', title: '血清铁结果', lab: { itemName: '铁代谢', metrics: [
      { index: 0, name: '血清铁', value: '5.1', unit: 'μmol/L', reference: '7.8-32.2' },
      { index: 1, name: '总铁结合力', value: '82', unit: 'μmol/L', reference: '45-75' },
    ] } },
    { id: 'bm', reaction: '上级医生：先别急着骨穿，这种情况常规检查就能说清楚。' },
  ],
}
const key: ReadingKey = { labs: [], note: '小细胞低色素贫血先查铁蛋白；确诊缺铁后要找原因。', script }

let scripted = true
function initialTeacher(): TrainingTeacherCase {
  return {
    id: LAB_ID, caseCode: 'LAB-CBC-01', title: '入职体检血常规（虚构）', profile: 'LAB', category: 'ABNORMAL', scenarioId: null,
    status: 'PUBLISHED', sourceOrderId: null, sourceTaskId: null, sourceVersion: 1, provenance: '虚构数值，教学演示', derivationNote: '', sortOrder: 2,
    sources: [], aiFindings: [], teacherFindings: [], answerKey: [], disagreementNote: '', publishedAt: new Date().toISOString(), submittedCount: 0,
    caseType: 'LAB_READING', provenanceType: 'FICTIONAL', privacyConfirmedAt: new Date().toISOString(),
    stages: [{ stageNo: 1, stageType: 'LAB', content: scripted ? content : legacyContent, key: scripted ? key : legacyKey }], privacyHits: [],
    topic: 'HEMATOLOGY', difficulty: scripted ? 2 : 1, difficultyNote: null, difficultyAi: null, difficultyAiReasons: [], difficultyAiAt: null,
    track: 'LAB', group: 'CBC', origin: 'TEACHER',
  }
}

let teacher = initialTeacher()
let attempt: { status: 'IN_PROGRESS' | 'SUBMITTED'; startedAt: string; submittedAt: string | null; answer: ResultAnswer | ReadingAnswer | null
  score: ResultScore | ReadingScore | null; rate: number | null } | null = null

function fail(message: string): never { throw new Error(message) }
const stage = () => teacher.stages![0]
const scriptOf = () => (stage().key as ReadingKey).script ?? null
const total = () => (stage().content as ReadingContent).labs.reduce((n, b) => n + b.metrics.length, 0)
const challenge = () => ({ topic: attempt?.status === 'SUBMITTED' ? teacher.topic : null, difficulty: teacher.difficulty,
  scoreRate: attempt?.rate ?? null, points: pointsOf(attempt?.rate ?? null, teacher.difficulty),
  track: teacher.track, group: teacher.group ?? 'OTHER', origin: teacher.origin })

function detail(): StagedDetail {
  const done = attempt?.status === 'SUBMITTED'
  const s = scriptOf()
  return {
    id: LAB_ID, caseCode: teacher.caseCode, title: teacher.title, category: teacher.category, provenanceType: teacher.provenanceType,
    provenance: teacher.provenance, derivationNote: teacher.derivationNote || null,
    attemptStatus: attempt?.status ?? null, currentStage: 1, startedAt: attempt?.startedAt ?? null, submittedAt: attempt?.submittedAt ?? null,
    stages: [attempt
      ? { stageNo: 1, stageType: 'LAB', status: done ? 'SUBMITTED' : 'OPEN', answer: attempt.answer,
        // a scripted reading is served as the server-built view, never the raw content
        content: s ? readingView(stage().content as ReadingContent, s, attempt.answer as ReadingAnswer | null, teacher.difficulty, done) : stage().content,
        key: done ? stage().key as ReadingKey : null, score: done ? attempt.score : null, submittedAt: attempt.submittedAt }
      : { stageNo: 1, stageType: 'LAB', status: 'LOCKED', content: null, answer: null, key: null, score: null, submittedAt: null }],
    findingAnswers: [], previewedRefs: [], disagreementNote: null,
    ...challenge(),
  }
}
function open() {
  const a = attempt ?? fail('请先开始作答')
  if (a.status === 'SUBMITTED') fail('该阶段已提交，不能再修改')
  return a
}
function finish(a: NonNullable<typeof attempt>, score: ResultScore | ReadingScore, rate: number) {
  a.score = score; a.rate = rate
  a.status = 'SUBMITTED'; a.submittedAt = new Date().toISOString(); teacher.submittedCount += 1
  return detail()
}

export const labMock = {
  summary() {
    return { id: LAB_ID, caseCode: teacher.caseCode, title: teacher.title, profile: teacher.profile, category: teacher.category,
      findingCount: 0, attemptStatus: attempt?.status ?? null, submittedAt: attempt?.submittedAt ?? null,
      caseType: 'LAB_READING' as const, currentStage: 1, ...challenge(),
      provenanceType: teacher.provenanceType, publishedAt: teacher.publishedAt, fresh: freshOf(teacher) }
  },
  myRate() { return attempt?.status === 'SUBMITTED' ? attempt.rate : null },
  status() { return attempt?.status ?? null },
  started() { return !!attempt },
  teacherCase() { return teacher },
  detail,
  start() {
    attempt ??= { status: 'IN_PROGRESS', startedAt: new Date().toISOString(), submittedAt: null, answer: null, score: null, rate: null }
    return detail()
  },
  save(no: number, body: { labs?: LabJudge[] }) {
    const a = open()
    if (no !== 1) fail('阶段不存在')
    if (scriptOf()) fail('本题请逐步作答')
    for (const j of body?.labs ?? []) if (j.index < 0 || j.index >= total()) fail('检验指标序号无效')
    a.answer = { labs: body?.labs ?? [] }
    return detail()
  },
  /** Answers the next step once; skipping ahead or changing an answered step is rejected like on the server. */
  step(input: StepChoice) {
    const a = open()
    const s = scriptOf() ?? fail('本题不是分步作答')
    if (!input?.node) fail('请求内容为空')
    const steps = (a.answer as ReadingAnswer | null)?.steps ?? []
    if (steps.length >= s.nodes.length) fail('所有步骤已完成，请提交')
    const next = s.nodes[steps.length]
    if (next.id !== input.node) fail(steps.some(x => x.node === input.node) ? '该步骤已作答，不能修改' : '请按顺序作答')
    a.answer = { steps: [...steps, cleanStep(next, input, total())] }
    return detail()
  },
  submit(no: number) {
    const a = open()
    if (no !== 1) fail('阶段不存在')
    const s = scriptOf()
    if (s) {
      if (((a.answer as ReadingAnswer | null)?.steps ?? []).length < s.nodes.length) fail('还有步骤未完成')
      const score = scoreScript(s, a.answer as ReadingAnswer)
      return finish(a, score, score.rate)
    }
    const labs = (a.answer as ResultAnswer | null)?.labs ?? []
    for (let i = 0; i < total(); i++) if (!labs.some(l => l.index === i)) fail(`还有第${i + 1}项检验指标未判断`)
    const matched = (stage().key as ReadingKey).labs.filter(k => labs.find(l => l.index === k.index)?.flag === k.expected).length
    return finish(a, { findingTotal: 0, findingMatched: 0, labTotal: total(), labMatched: matched }, Math.round(matched / total() * 1e4) / 1e4)
  },
  createFromRegistration(p: { registrationId: number; caseCode: string; title: string; provenanceType: string; provenance: string; topic?: string; group?: string }) {
    if (!p?.provenanceType) fail('请选择数据来源类型')
    if (p.registrationId !== 9) fail('该挂号没有检验单或检验结果未完成（模拟模式只有挂号 9）')
    if (p.group && !['CBC', 'CHEM', 'ENDO', 'URINE_STOOL', 'INFECTION', 'COAG', 'CARDIAC', 'TUMOR', 'OTHER'].includes(p.group)) fail('分组不属于该专栏')
    teacher = { ...initialTeacher(), caseCode: p.caseCode, title: p.title, provenanceType: p.provenanceType as TrainingTeacherCase['provenanceType'],
      provenance: p.provenance, topic: (p.topic ?? null) as TrainingTeacherCase['topic'], group: p.group ?? null, difficulty: null,
      status: 'DRAFT', publishedAt: null, privacyConfirmedAt: null,
      // a new draft starts from the frozen values without a script
      stages: [{ stageNo: 1, stageType: 'LAB', content: { ...content, priors: null }, key: { labs: [], note: null, script: null } }] }
    attempt = null
    return teacher
  },
  updateStage(no: number, p: { content?: { context?: string | null; priors?: PriorLab[] | null }; key?: ReadingKey }) {
    if (teacher.status !== 'DRAFT') fail('已发布的案例不能修改，请下线后新建版本')
    if (no !== 1) fail('阶段不存在')
    const s = stage()
    // Only the scene text and earlier results are editable; the values stay frozen.
    teacher = { ...teacher, privacyConfirmedAt: null, stages: [{ ...s,
      content: p.content ? { ...(s.content as ReadingContent), context: p.content.context ?? null, priors: p.content.priors ?? null } : s.content,
      key: p.key ? { labs: p.key.labs ?? [], note: p.key.note ?? null, script: p.key.script ?? null } : s.key }] }
    return teacher
  },
  updateCase(p: Record<string, any>) {
    const { privacyConfirmed, status, ...rest } = p
    // Stars decide which reference ranges a student sees, so they freeze once anyone started.
    if (rest.difficulty != null && rest.difficulty !== teacher.difficulty && attempt) fail('已有学生作答，不能再修改难度')
    checkMeta(teacher, rest)
    if (rest.group === '') rest.group = null
    teacher = { ...teacher, ...rest }
    for (const k of ['topic', 'difficulty', 'difficultyNote', 'group', 'origin']) delete rest[k]
    if (privacyConfirmed === true) teacher.privacyConfirmedAt = new Date().toISOString()
    else if (privacyConfirmed === false || Object.keys(rest).length) teacher.privacyConfirmedAt = null
    if (status === 'PUBLISHED' && teacher.status !== 'PUBLISHED') {
      if (teacher.status === 'RETIRED') fail('已下线的案例不能重新发布，请新建版本')
      if (!scriptOf()) fail('发布前请编写分步剧本')
      checkPublish(teacher)
      if (!teacher.privacyConfirmedAt) fail('发布前请确认已核对学生可见内容无可识别信息')
      teacher = { ...teacher, status, publishedAt: new Date().toISOString() }
    } else if (status) teacher = { ...teacher, status }
    return teacher
  },
  /** Switches case 3 to the legacy per-metric reading (script == null) for the old-format flow. */
  legacy() { scripted = false; attempt = null; teacher = initialTeacher() },
  reset() { scripted = true; attempt = null; teacher = initialTeacher() },
}
