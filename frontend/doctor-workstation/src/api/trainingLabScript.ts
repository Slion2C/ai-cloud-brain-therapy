/**
 * 检验判读分步剧本的 Mock 规则，与后端 LabScripts 保持一致：
 * 每步按顺序只答一次；MARK 按命中必标项减半扣误标计分，SINGLE 取所选项得分，MULTI 为必选命中比例减不必要项扣分，
 * NUMBER 在容差内满分、两倍容差内半分；参考范围 ≤2★ 显示，3★ 在第一个标记步骤答完后显示，≥4★ 提交后才显示。
 */
import type {
  LabBlock, LabNode, LabOption, LabScript, OptionFeedback, RangeMode, ReadingAnswer, ReadingContent, ReadingScore, ReadingView,
  RevealBlock, RevealedView, StepChoice, StepPrompt, StepView,
} from '@/types/training'

export const UNNECESSARY_PENALTY = 0.1
function fail(message: string): never { throw new Error(message) }
const clamp = (v: number) => Math.max(0, Math.min(1, v))
const round4 = (v: number) => Math.round(v * 1e4) / 1e4
const weightOf = (n: LabNode) => n.weight ?? 1
/** Error category of a step for the tutor and the study report (LabScripts.skillOf). */
export const skillOf = (n: LabNode) => n.skill ?? (n.type === 'MARK' ? '识别' : n.type === 'NUMBER' ? '计算' : n.type === 'SINGLE' ? '归类' : '下一步')

export function rangeMode(stars: number | null): RangeMode {
  const s = stars ?? 1
  return s <= 2 ? 'SHOWN' : s === 3 ? 'AFTER_MARK' : 'UNTIL_SUBMIT'
}

/** The normalized choice that is stored; rejects input that does not fit the node. */
export function cleanStep(n: LabNode, input: StepChoice, metricTotal: number): StepChoice {
  switch (n.type) {
    case 'MARK': {
      const marks = [...new Set(input.marks ?? [])]
      if (marks.some(i => i == null || i < 0 || i >= metricTotal)) fail('检验指标序号无效')
      if (!marks.length) fail('请至少勾选一项指标')
      return { node: n.id, picks: null, marks: marks.sort((a, b) => a - b), value: null }
    }
    case 'SINGLE': case 'MULTI': {
      const picked = new Set(input.picks ?? [])
      const ids = (n.options ?? []).map(o => o.id)
      if ([...picked].some(p => !ids.includes(p))) fail('所选项不在本步选项中')
      if (!picked.size) fail('请选择一项')
      if (n.type === 'SINGLE' && picked.size !== 1) fail('本步只能选一项')
      return { node: n.id, picks: ids.filter(id => picked.has(id)), marks: null, value: null }
    }
    case 'NUMBER':
      if (input.value == null || !Number.isFinite(input.value)) fail('请填写数值')
      return { node: n.id, picks: null, marks: null, value: input.value }
  }
}

export function stepRate(n: LabNode, c: StepChoice | undefined): number {
  if (!c) return 0
  switch (n.type) {
    case 'MARK': {
      const targets = new Set(n.targets ?? []), ok = new Set(n.acceptable ?? [])
      const marks = c.marks ?? []
      const hit = marks.filter(i => targets.has(i)).length
      const wrong = marks.filter(i => !targets.has(i) && !ok.has(i)).length
      return clamp((hit - 0.5 * wrong) / targets.size)
    }
    case 'SINGLE': return (n.options ?? []).find(o => c.picks?.includes(o.id))?.credit ?? 0
    case 'MULTI': {
      const picks = new Set(c.picks ?? [])
      const req = (n.options ?? []).filter(o => o.level === 'REQUIRED')
      const penalty = (n.options ?? []).filter(o => o.level === 'UNNECESSARY' && picks.has(o.id))
        .reduce((s, o) => s + (o.penalty ?? UNNECESSARY_PENALTY), 0)
      return clamp(req.filter(o => picks.has(o.id)).length / req.length - penalty)
    }
    case 'NUMBER': {
      if (c.value == null || !n.number) return 0
      const err = Math.abs(c.value - n.number.value), tol = n.number.tolerance
      return err <= tol + 1e-9 ? 1 : err <= 2 * tol + 1e-9 ? 0.5 : 0
    }
  }
}

const byNode = (a: ReadingAnswer | null) => new Map((a?.steps ?? []).map(s => [s.node, s]))

export function scoreScript(s: LabScript, a: ReadingAnswer | null): ReadingScore {
  const m = byNode(a)
  let sum = 0, weights = 0
  const steps = s.nodes.map(n => {
    const rate = round4(stepRate(n, m.get(n.id))), weight = weightOf(n)
    sum += rate * weight; weights += weight
    return { node: n.id, rate, weight }
  })
  return { steps, rate: weights ? round4(sum / weights) : 0 }
}

export function promptOf(n: LabNode): StepPrompt {
  const choice = n.type === 'SINGLE' || n.type === 'MULTI'
  return { id: n.id, type: n.type, intro: n.intro ?? null, prompt: n.prompt,
    options: choice ? (n.options ?? []).map(o => ({ id: o.id, text: o.text })) : null,
    unit: n.type === 'NUMBER' ? n.number?.unit ?? null : null }
}

export function hideRanges(labs: LabBlock[]): LabBlock[] {
  return labs.map(b => ({ itemName: b.itemName, metrics: b.metrics.map(m => ({ ...m, reference: null })) }))
}

/** Answered steps with feedback, the next prompt only, and ranges blanked while hidden. */
export function readingView(content: ReadingContent, s: LabScript, a: ReadingAnswer | null, stars: number | null, done: boolean): ReadingView {
  const mode = rangeMode(stars)
  const answered = a?.steps ?? []
  const firstMark = Math.max(0, s.nodes.findIndex(n => n.type === 'MARK'))
  const visible = done || mode === 'SHOWN' || (mode === 'AFTER_MARK' && answered.length > firstMark)
  const blocks = new Map((s.blocks ?? []).map(b => [b.id, b]))
  const m = byNode(a), shown = new Set<string>()
  const steps: StepView[] = []
  let current: StepPrompt | null = null
  for (const n of s.nodes) {
    const c = m.get(n.id)
    if (!c) { if (!done) current = promptOf(n); break }
    steps.push(stepView(n, c, blocks, shown, visible))
  }
  return { age: content.age, gender: content.gender, context: content.context, kind: s.kind, rangeMode: mode, rangesVisible: visible,
    labs: visible ? content.labs : hideRanges(content.labs),
    priors: content.priors?.map(p => ({ label: p.label, labs: visible ? p.labs : hideRanges(p.labs) })) ?? null,
    steps, current, total: s.nodes.length }
}

function stepView(n: LabNode, c: StepChoice, blocks: Map<string, RevealBlock>, shown: Set<string>, visible: boolean): StepView {
  let correct: string[] = [], feedback: OptionFeedback[] = []
  const revealed: RevealedView[] = []
  if (n.type === 'SINGLE' || n.type === 'MULTI') {
    const opts = n.options ?? [], picks = new Set(c.picks ?? []), single = n.type === 'SINGLE'
    const best = (o: LabOption) => single ? (o.credit ?? 0) >= 1 : o.level === 'REQUIRED'
    correct = opts.filter(best).map(o => o.id)
    feedback = opts.map(o => ({ id: o.id, text: o.text, picked: picks.has(o.id), feedback: o.feedback ?? null,
      level: single ? ((o.credit ?? 0) >= 1 ? 'BEST' : (o.credit ?? 0) > 0 ? 'PARTIAL' : 'WRONG') : o.level ?? 'UNNECESSARY' }))
    for (const o of opts) if (picks.has(o.id)) reveal(o.reveal, blocks, shown, visible, false, revealed)
    // required items the student left out are ordered by the supervisor, so later steps see the same results
    if (!single) for (const o of opts) if (o.level === 'REQUIRED' && !picks.has(o.id)) reveal(o.reveal, blocks, shown, visible, true, revealed)
  }
  const number = n.type === 'NUMBER'
  return { prompt: promptOf(n), answer: c, rate: round4(stepRate(n, c)), correct, targets: n.type === 'MARK' ? n.targets ?? [] : null,
    expectedValue: number ? n.number?.value ?? null : null, tolerance: number ? n.number?.tolerance ?? null : null,
    feedback, revealed, explain: n.explain ?? null }
}
function reveal(ids: string[] | null | undefined, blocks: Map<string, RevealBlock>, shown: Set<string>, visible: boolean, supervisor: boolean, out: RevealedView[]) {
  for (const id of ids ?? []) {
    const b = blocks.get(id)
    if (!b || shown.has(id)) continue
    shown.add(id)
    out.push({ id: b.id, title: b.title ?? null, lab: b.lab ? (visible ? b.lab : hideRanges([b.lab])[0]) : null, reaction: b.reaction ?? null, supervisor })
  }
}
