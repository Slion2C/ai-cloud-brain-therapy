/**
 * AI 助教 Mock。规则与 TrainingTutorService 保持一致：
 * 自由问诊只匹配预设问题（回答取教师原文），讲解只在本人提交后、只针对错项，全部答对不调用模型；
 * 每阶段最多追问 5 次；学习报告至少提交 3 题，新提交满 3 题才能重新生成，推荐题只从薄弱分组里本人未做的题中选。
 * 调用方传入当前的案例详情，本文件只保存讲解、追问和报告的缓存。
 */
import type {
  ConsultAnswer, ConsultContent, ConsultKey, ConsultScore, LabBlock, LabJudge, LabKey, OrderContent, OrderScore, ReadingContent, ReadingKey,
  ReadingAnswer, ResultAnswer, ResultContent, ResultKeyView, StagedDetail, TrainingAiExplain, TrainingAiFollowUp, TrainingAiNotes, TrainingAnswer,
  TrainingAnswerKey, TrainingAskResult, TrainingCaseDetail, TrainingCaseType, TrainingCount, TrainingGroupStat, TrainingRecommend,
  TrainingReportContent, TrainingStudyReport,
} from '@/types/training'
import { TRAINING_TRACK_LABEL, groupLabel } from '@/types/training'
import { stagedMock } from './trainingStagedMock'
import { skillOf, stepRate } from './trainingLabScript'

export type AiMockDetail = TrainingCaseDetail | StagedDetail
export const FREE_PER_ATTEMPT = 60, FOLLOW_UPS = 5, REPORT_MIN = 3, REPORT_EVERY = 3
export const PATIENT_UNCLEAR = '患者：这个我说不太清楚。', EXAM_NONE = '查体未见相关记录。'
const EXAM_WORDS = ['查体', '体格检查', '听诊', '触诊', '叩诊', '视诊', '压痛', '反跳痛', '按压', '摸', '听一下', '听听', '看一下', '看看']
/** Stand-in for the model: a few colloquial keywords per demo question, otherwise the prompt itself. */
const KEYWORDS: Record<string, string[]> = {
  fever: ['发热', '发烧', '体温', '烧'], sputum: ['痰'], smoke: ['吸烟', '抽烟', '饮酒', '喝酒'],
  lung: ['肺', '呼吸音', '啰音'], heart: ['心脏', '心音', '心率', '杂音'],
}

interface Item { ref: string; label: string }
interface Built { submitted: boolean; items: Item[]; wrongCount: number; teacherNote: string | null }

let available = true
let free: Record<number, number> = {}
let notes: Record<string, { explain: TrainingAiExplain | null; followUps: TrainingAiFollowUp[] }> = {}
let report: { content: TrainingReportContent; at: string; submitted: number } | null = null

function fail(message: string): never { throw new Error(message) }
function requireAi(message: string) { if (!available) fail(message) }
const isStaged = (d: AiMockDetail): d is StagedDetail => 'stages' in d
const caseType = (d: AiMockDetail): TrainingCaseType => !isStaged(d) ? 'EXAM_FINDINGS' : d.stages[0]?.stageType === 'LAB' ? 'LAB_READING' : 'STAGED'

function findingItems(items: Item[], findings: { structure: string }[], key: TrainingAnswerKey[], answers: TrainingAnswer[], offset = 0) {
  for (const k of key) {
    if (k.findingIndex < offset || k.findingIndex >= offset + findings.length) continue
    if (answers.find(a => a.findingIndex === k.findingIndex)?.decision === k.expected) continue
    items.push({ ref: `F${k.findingIndex + 1}`, label: `第${k.findingIndex + 1}条所见：${findings[k.findingIndex - offset]?.structure ?? ''}` })
  }
}
function labItems(items: Item[], blocks: LabBlock[], keys: LabKey[], judges: LabJudge[]) {
  for (const b of blocks) for (const m of b.metrics) {
    const k = keys.find(x => x.index === m.index)
    if (!k || judges.find(j => j.index === m.index)?.flag === k.expected) continue
    items.push({ ref: `L${m.index + 1}`, label: m.name })
  }
}

/** Scripted reading: one item per step without full marks, ref S{nodeId} (TrainingTutorService.stepItems). */
function stepItems(items: Item[], key: ReadingKey, answer: ReadingAnswer | null) {
  const steps = new Map((answer?.steps ?? []).map(c => [c.node, c]))
  for (const n of key.script?.nodes ?? []) if (stepRate(n, steps.get(n.id)) < 1) items.push({ ref: `S${n.id}`, label: n.prompt })
}

/** Same selection as TrainingTutorService.build: wrong or missed items only; the stage 1 impression is shown but not counted. */
function build(d: AiMockDetail, stageNo: number): Built {
  const items: Item[] = []
  let note: string | null = null, submitted = false, extra = 0
  if (!isStaged(d)) {
    submitted = d.attemptStatus === 'SUBMITTED'
    if (submitted) findingItems(items, d.aiFindings, d.answerKey ?? [], d.answers)
    note = d.disagreementNote
  } else if (caseType(d) === 'LAB_READING') {
    const st = d.stages[0]
    submitted = st.status === 'SUBMITTED'
    if (submitted) {
      const key = st.key as ReadingKey
      if (key.script) stepItems(items, key, st.answer as ReadingAnswer | null)
      else labItems(items, (st.content as ReadingContent).labs, key.labs, (st.answer as ResultAnswer | null)?.labs ?? [])
      note = key.note
    }
  } else {
    const st = d.stages.find(s => s.stageNo === stageNo) ?? fail('阶段无效')
    submitted = st.status === 'SUBMITTED'
    if (submitted && stageNo === 1) {
      const content = st.content as ConsultContent, key = st.key as ConsultKey
      if ((st.answer as ConsultAnswer | null)?.impression) { items.push({ ref: 'IMP', label: '初步判断' }); extra = 1 }
      for (const id of (st.score as ConsultScore | null)?.missedKey ?? [])
        items.push({ ref: `Q:${id}`, label: `漏问：${content.questions?.find(q => q.id === id)?.prompt ?? id}` })
      note = key.note
    } else if (submitted && stageNo === 2) {
      const score = st.score as OrderScore, name = (code: string) => (st.content as OrderContent).options.find(o => o.code === code)?.name ?? code
      for (const code of score.missedRequired) items.push({ ref: `O:${code}`, label: `漏开：${name(code)}` })
      for (const code of score.unnecessaryPicked) items.push({ ref: `O:${code}`, label: `多开：${name(code)}` })
      note = (st.key as { note: string | null }).note
    } else if (submitted && stageNo === 3) {
      const content = st.content as ResultContent, key = st.key as ResultKeyView
      for (const ex of content.exams) findingItems(items, ex.findings, key.findings, d.findingAnswers, ex.firstIndex)
      labItems(items, content.labs, key.labs, (st.answer as ResultAnswer | null)?.labs ?? [])
      note = d.disagreementNote
    }
  }
  return { submitted, items: items.slice(0, 12), wrongCount: Math.min(items.length, 12) - extra, teacherNote: note }
}

function view(caseId: number, d: AiMockDetail, stageNo: number | null): TrainingAiNotes {
  const no = caseType(d) === 'STAGED' ? stageNo ?? fail('阶段无效') : 0
  const b = build(d, no || 1)
  if (!b.submitted) return { stageNo: no, submitted: false, wrongCount: 0, allCorrect: false, teacherNote: null, explain: null, followUps: [], followUpsLeft: 0 }
  const n = notes[`${caseId}:${no}`]
  return { stageNo: no, submitted: true, wrongCount: b.wrongCount, allCorrect: !b.items.length, teacherNote: b.teacherNote,
    explain: n?.explain ?? null, followUps: n?.followUps ?? [], followUpsLeft: FOLLOW_UPS - (n?.followUps.length ?? 0) }
}
function submittedView(caseId: number, d: AiMockDetail, stageNo: number | null) {
  const v = view(caseId, d, stageNo)
  if (!v.submitted) fail('提交后才能查看讲解')
  return v
}
const slot = (caseId: number, no: number) => (notes[`${caseId}:${no}`] ??= { explain: null, followUps: [] })

function labErrorTypes(expected: string, flag: string | undefined, note: string | null) {
  const out = [expected === 'NORMAL' ? '正常判为异常' : !flag || flag === 'NORMAL' ? '异常判为正常' : '偏高偏低判反']
  const n = note ?? ''
  if (n.includes('临界')) out.push('临界值')
  if (/性别|男性|女性/.test(n)) out.push('性别参考范围')
  if (/年龄|儿童|老年|新生儿/.test(n)) out.push('年龄参考范围')
  return out
}
const top = (m: Map<string, number>): TrainingCount[] => [...m].map(([label, count]) => ({ label, count }))
  .sort((a, b) => b.count - a.count || a.label.localeCompare(b.label)).slice(0, 5)
const bump = (m: Map<string, number>, k: string) => m.set(k, (m.get(k) ?? 0) + 1)

function reportView(all: AiMockDetail[]): TrainingStudyReport {
  const done = all.filter(d => d.attemptStatus === 'SUBMITTED')
  const categories = new Map<string, number>(), questions = new Map<string, number>(), orders = new Map<string, number>(), labs = new Map<string, number>()
  let wrongAccept = 0, wrongReject = 0
  const countFindings = (key: TrainingAnswerKey[], answers: TrainingAnswer[]) => {
    for (const a of answers) {
      const e = key.find(k => k.findingIndex === a.findingIndex)?.expected
      if (e && e !== a.decision) a.decision === 'ACCEPT' ? wrongAccept++ : wrongReject++
    }
  }
  const countLabs = (blocks: LabBlock[], keys: LabKey[], judges: LabJudge[]) => {
    for (const b of blocks) for (const m of b.metrics) {
      const k = keys.find(x => x.index === m.index), flag = judges.find(j => j.index === m.index)?.flag
      if (k && k.expected !== flag) labErrorTypes(k.expected, flag, k.note).forEach(t => bump(labs, t))
    }
  }
  for (const d of done) {
    if (!isStaged(d)) { countFindings(d.answerKey ?? [], d.answers); continue }
    if (caseType(d) === 'LAB_READING') {
      const st = d.stages[0], key = st.key as ReadingKey
      if (key.script) {
        // scripted readings are counted by skill rather than by metric
        const steps = new Map(((st.answer as ReadingAnswer | null)?.steps ?? []).map(c => [c.node, c]))
        for (const n of key.script.nodes) if (stepRate(n, steps.get(n.id)) < 1) bump(labs, `判读步骤：${skillOf(n)}`)
        continue
      }
      countLabs((st.content as ReadingContent).labs, (st.key as ReadingKey).labs, (st.answer as ResultAnswer | null)?.labs ?? [])
      continue
    }
    const [s1, s2, s3] = [1, 2, 3].map(no => d.stages.find(s => s.stageNo === no)!)
    const qs = (s1.content as ConsultContent).questions ?? []
    for (const id of (s1.score as ConsultScore | null)?.missedKey ?? []) {
      const q = qs.find(x => x.id === id)
      if (q) { bump(categories, q.category); bump(questions, q.prompt) }
    }
    const options = (s2.content as OrderContent).options
    for (const code of (s2.score as OrderScore).missedRequired) {
      const o = options.find(x => x.code === code)
      bump(orders, o ? `${o.name}（${o.kind === 'EXAM' ? '检查' : '检验'}）` : code)
    }
    countFindings((s3.key as ResultKeyView).findings, d.findingAnswers)
    countLabs((s3.content as ResultContent).labs, (s3.key as ResultKeyView).labs, (s3.answer as ResultAnswer | null)?.labs ?? [])
  }
  const byGroup = new Map<string, AiMockDetail[]>()
  for (const d of done) byGroup.set(`${d.track}/${d.group}`, [...(byGroup.get(`${d.track}/${d.group}`) ?? []), d])
  const avg = (xs: AiMockDetail[]) => Math.round(xs.reduce((n, d) => n + (d.scoreRate ?? 0), 0) / xs.length * 1e4) / 1e4
  const groups: TrainingGroupStat[] = [...byGroup.values()].map(xs => ({ track: xs[0].track, trackLabel: TRAINING_TRACK_LABEL[xs[0].track],
    group: xs[0].group, groupLabel: groupLabel(xs[0].track, xs[0].group), submitted: xs.length, avgRate: avg(xs) }))
    .sort((a, b) => a.avgRate - b.avgRate || a.track.localeCompare(b.track) || a.group.localeCompare(b.group))
  const weak = groups.filter(g => g.avgRate < 0.8)
  const recommendations: TrainingRecommend[] = []
  for (const g of weak.length ? weak : groups) for (const d of all) {
    if (recommendations.length >= 3) break
    if (d.attemptStatus !== 'SUBMITTED' && d.track === g.track && d.group === g.group)
      recommendations.push({ id: d.id, caseCode: d.caseCode, title: d.title, caseType: caseType(d), track: d.track, group: d.group, groupLabel: g.groupLabel, difficulty: d.difficulty })
  }
  const blocked = done.length < REPORT_MIN ? `至少提交 ${REPORT_MIN} 道题后才能生成学习报告`
    : report && done.length - report.submitted < REPORT_EVERY ? `再提交 ${REPORT_EVERY - (done.length - report.submitted)} 道题后可以更新报告` : null
  return {
    stats: { submitted: done.length, avgRate: done.length ? avg(done) : null, groups,
      missedQuestionCategories: top(categories), missedQuestions: top(questions), missedOrders: top(orders), labErrors: top(labs),
      findingWrongAccept: wrongAccept, findingWrongReject: wrongReject },
    recommendations, content: report?.content ?? null, generatedAt: report?.at ?? null, generatedAtSubmitted: report?.submitted ?? 0,
    canGenerate: !blocked, blockedReason: blocked,
  }
}

export const aiMock = {
  /** Staged demo case only: the text is mapped onto one preset question, which then counts as asked. */
  ask(caseId: number, body: { text?: string }): TrainingAskResult {
    const text = (body?.text ?? '').trim()
    if (!text) fail('请输入要问的问题')
    if (text.length > 200) fail('最多200字')
    const before = stagedMock.detail()
    const st = before.stages.find(s => s.stageNo === 1)
    if (!before.attemptStatus || before.attemptStatus === 'NOT_STARTED') fail('请先开始作答')
    if (st?.status !== 'OPEN') fail(st?.status === 'SUBMITTED' ? '该阶段已提交，不能再修改' : '请先完成上一阶段')
    const qs = (st.content as ConsultContent).questions ?? []
    if (!qs.length) fail('本题已给出完整病史，无需提问')
    if ((free[caseId] ?? 0) >= FREE_PER_ATTEMPT) fail('自由提问次数已用完，请使用问题清单')
    requireAi('AI 问诊暂不可用，请使用问题清单')
    free[caseId] = (free[caseId] ?? 0) + 1
    const q = qs.find(x => (KEYWORDS[x.id] ?? [x.prompt.replace(/[？?]/g, '')]).some(k => text.includes(k)))
    const asked = (st.answer as ConsultAnswer | null)?.asked ?? []
    const exam = EXAM_WORDS.some(w => text.includes(w))
    if (!q) return { detail: before, reply: { matchedId: null, category: exam ? '查体' : '问诊', prompt: null, text: exam ? EXAM_NONE : PATIENT_UNCLEAR, firstTime: false },
      freeLeft: FREE_PER_ATTEMPT - free[caseId] }
    const detail = stagedMock.ask(q.id)
    const answer = ((detail.stages[0].content as ConsultContent).questions ?? []).find(x => x.id === q.id)?.answer ?? ''
    return { detail, reply: { matchedId: q.id, category: q.category, prompt: q.prompt, text: answer, firstTime: !asked.includes(q.id) },
      freeLeft: FREE_PER_ATTEMPT - free[caseId] }
  },
  notes: view,
  explain(caseId: number, d: AiMockDetail, stageNo: number | null): TrainingAiNotes {
    const v = submittedView(caseId, d, stageNo)
    if (v.explain || v.allCorrect) return v
    requireAi('AI 讲解暂不可用，请稍后重试')
    const b = build(d, v.stageNo || 1)
    slot(caseId, v.stageNo).explain = {
      overview: `本阶段有 ${v.wrongCount} 处与答案不一致。（模拟讲解）`,
      items: b.items.map(i => ({ ...i, text: `模拟说明：请对照答案键和教师说明复习「${i.label}」。` })),
      takeaways: ['先看资料是否支持，再下结论'], createdAt: new Date().toISOString(),
    }
    return view(caseId, d, stageNo)
  },
  followUp(caseId: number, d: AiMockDetail, body: { stageNo?: number | null; question?: string }): TrainingAiNotes {
    const question = (body?.question ?? '').trim()
    if (!question) fail('请填写问题')
    if (question.length > 200) fail('最多200字')
    const v = submittedView(caseId, d, body?.stageNo ?? null)
    if (!v.explain && !v.allCorrect) fail('请先生成讲解')
    if (v.followUpsLeft <= 0) fail('本阶段追问次数已用完')
    requireAi('AI 暂不可用，请稍后重试')
    slot(caseId, v.stageNo).followUps.push({ question, answer: '模拟回答：本题资料只支持到这里，超出部分题目没有提供。', createdAt: new Date().toISOString() })
    return view(caseId, d, body?.stageNo ?? null)
  },
  report: reportView,
  generateReport(all: AiMockDetail[]): TrainingStudyReport {
    const r = reportView(all)
    if (!r.canGenerate) fail(r.blockedReason!)
    requireAi('AI 学习报告暂不可用，请稍后重试')
    const weak = r.stats.groups[0]
    report = { at: new Date().toISOString(), submitted: r.stats.submitted, content: {
      summary: `已提交 ${r.stats.submitted} 题。（模拟报告）`,
      weaknesses: weak ? [{ title: weak.groupLabel, text: `${weak.trackLabel}「${weak.groupLabel}」得分率最低。` }] : [],
      suggestions: ['先完成推荐题，再回看教师说明'],
    } }
    return reportView(all)
  },
  /** For tests and the demo: simulate the model being down. */
  setAvailable(v: boolean) { available = v },
  reset() { available = true; free = {}; notes = {}; report = null },
}
