/**
 * Offline check of library case files against the server rules (lengths, ids, order codes, lab keys, privacy).
 * Usage: node validate.mjs [--strict] [cases/xxx.mjs ...]   (no file = every file in cases/)
 * Style warnings (patient jargon, old per-metric lab readings) are printed with !; --strict counts jargon as an error.
 */
import { readdirSync } from 'node:fs'
import { fileURLToPath, pathToFileURL } from 'node:url'
import { dirname, join, resolve } from 'node:path'
import { labKey } from './helpers.mjs'

const here = dirname(fileURLToPath(import.meta.url))
const TOPICS = ['RESPIRATORY', 'CARDIO', 'DIGESTIVE', 'ENDOCRINE', 'HEMATOLOGY', 'NEURO', 'NEPHRO', 'OBGYN', 'IMAGING', 'GENERAL']
const GROUPS = {
  STAGED: ['FEVER', 'CHEST', 'ABDOMEN', 'FATIGUE', 'DIZZY', 'URINE', 'COUGH', 'HEADACHE', 'EDEMA', 'JOINT'],
  LAB_READING: ['CBC', 'CHEM', 'ENDO', 'URINE_STOOL', 'INFECTION', 'COAG', 'CARDIAC', 'TUMOR'],
}
const CATEGORIES = ['NORMAL', 'ABNORMAL', 'LOW_QUALITY', 'INCOMPLETE', 'SOURCE_CONFLICT']
const LAB_ITEMS = 47, EXAM_ITEMS = 34
const FLAGS = ['HIGH', 'LOW', 'NORMAL']

export async function loadCases(files) {
  const list = files.length ? files.map(f => resolve(f)) : readdirSync(join(here, 'cases')).filter(f => f.endsWith('.mjs')).sort().map(f => join(here, 'cases', f))
  const all = []
  for (const f of list) {
    const cases = (await import(pathToFileURL(f).href)).default
    if (!Array.isArray(cases)) throw new Error(`${f} 须 export default 一个数组`)
    for (const c of cases) all.push({ ...c, file: f })
  }
  return all
}

/** Returns a list of problems; empty means the case can be seeded. */
export function check(c) {
  const errs = []
  const need = (cond, msg) => { if (!cond) errs.push(msg) }
  const len = (v, max, name, required = false) => {
    if (v == null || v === '') { need(!required, `${name} 必填`); return }
    need(typeof v === 'string', `${name} 须为字符串`)
    need(String(v).length <= max, `${name} 超过 ${max} 字（${String(v).length}）`)
  }
  need(/^[A-Z0-9-]{1,32}$/.test(c.code ?? ''), `code 格式无效：${c.code}`)
  need(['STAGED', 'LAB_READING'].includes(c.kind), 'kind 须为 STAGED 或 LAB_READING')
  len(c.title, 128, 'title', true)
  need(TOPICS.includes(c.topic), `topic 无效：${c.topic}`)
  need((GROUPS[c.kind] ?? []).includes(c.group), `group 不属于该专栏：${c.group}`)
  need(!c.category || CATEGORIES.includes(c.category), `category 无效：${c.category}`)
  need([1, 2, 3, 4, 5].includes(c.stars), 'stars 须为 1-5')
  len(c.starsNote, 500, 'starsNote')
  need(!c.replaces || /^[A-Z0-9-]{1,32}$/.test(c.replaces) && c.replaces !== c.code, `replaces 无效：${c.replaces}`)
  need(Number.isInteger(c.no) && c.no >= 3 && c.no <= 99, 'no 须为 3-99 的整数（用于虚构电话号码）')
  const p = c.patient ?? {}
  need(Number.isInteger(p.age) && p.age > 0 && p.age < 120, 'patient.age 无效')
  need(['男', '女'].includes(p.gender), 'patient.gender 须为 男 或 女')
  const v = c.visit ?? {}
  need(/^2026-0[1-9]-\d\d$/.test(v.date ?? ''), 'visit.date 须为 2026-MM-DD 且早于 2026-09-29')
  len(v.symptom, 200, 'visit.symptom', true)
  const r = c.record ?? {}
  len(r.chiefComplaint, 1000, 'record.chiefComplaint', true)
  len(r.presentIllness, 4000, 'record.presentIllness', c.kind === 'STAGED')
  len(r.pastHistory, 2000, 'record.pastHistory')
  len(r.physicalExam, 2000, 'record.physicalExam', c.kind === 'STAGED')
  len(r.diagnosis, 200, 'record.diagnosis', true)
  len(r.advice, 1000, 'record.advice')

  need(Array.isArray(c.labs) && c.labs.length > 0, '至少一项检验')
  const items = new Set()
  for (const l of c.labs ?? []) {
    need(Number.isInteger(l.item) && l.item >= 1 && l.item <= LAB_ITEMS, `lab item 无效：${l.item}`)
    need(!items.has(l.item), `检验项目重复：LAB:${l.item}`); items.add(l.item)
    need(['', 'UNKNOWN', 'FASTING', 'RANDOM', 'POSTPRANDIAL_2H', 'OGTT_0H', 'OGTT_1H', 'OGTT_2H'].includes(l.timing), `timing 无效：${l.timing}`)
    need(l.metrics.length > 0, `LAB:${l.item} 没有指标`)
    for (const m of l.metrics) {
      need(FLAGS.includes(m.flag), `${m.name} flag 无效`)
      len(m.note, 500, `${m.name} note`)
      need(m.reference && m.unit != null, `${m.name} 缺参考范围或单位`)
    }
  }
  const total = (c.labs ?? []).reduce((n, l) => n + l.metrics.length, 0)
  need(total >= 3 && total <= 30, `检验指标总数 ${total}，应在 3-30 之间`)

  if (c.kind === 'STAGED') {
    const k = c.consult ?? {}
    const qs = k.questions ?? []
    need(qs.length >= 10 && qs.length <= 60, `问题数 ${qs.length}，应在 10-60 之间`)
    const ids = new Set()
    for (const q of qs) {
      need(/^[A-Za-z0-9_-]{1,32}$/.test(q.id ?? ''), `问题 id 无效：${q.id}`)
      need(!ids.has(q.id), `问题 id 重复：${q.id}`); ids.add(q.id)
      need(['问诊', '查体'].includes(q.category), `问题 ${q.id} 类别须为 问诊 或 查体`)
      len(q.prompt, 100, `问题 ${q.id} prompt`, true)
      len(q.answer, 1000, `问题 ${q.id} answer`, true)
    }
    need(qs.some(q => q.category === '查体'), '至少一个查体问题')
    need((k.keyQuestions ?? []).length >= 3, '关键问题至少 3 个')
    for (const id of k.keyQuestions ?? []) need(ids.has(id), `关键问题不在列表中：${id}`)
    len(k.impression, 1000, 'consult.impression', true)
    len(k.note, 1000, 'consult.note')
    const o = c.order ?? {}
    const seen = new Set()
    for (const it of o.items ?? []) {
      const m = /^(EXAM|LAB):(\d+)$/.exec(it.code)
      need(m && (m[1] === 'LAB' ? +m[2] <= LAB_ITEMS : +m[2] <= EXAM_ITEMS) && +m[2] >= 1, `开单代码无效：${it.code}`)
      need(!seen.has(it.code), `开单代码重复：${it.code}`); seen.add(it.code)
      len(it.reason, 200, `${it.code} reason`)
    }
    need((o.items ?? []).some(i => i.level === 'REQUIRED'), '开单答案键至少一项必要')
    for (const it of items) {
      const level = (o.items ?? []).find(i => i.code === `LAB:${it}`)?.level
      need(level === 'REQUIRED' || level === 'OPTIONAL', `已开的检验 LAB:${it} 须在开单答案键里标为必要或可选`)
    }
    len(o.note, 1000, 'order.note')
    // follow-up questions: after must name existing questions and every question must be reachable from the opening ones
    for (const q of qs) for (const p of q.after ?? []) {
      need(p !== q.id, `问题 ${q.id} 不能由自己解锁`)
      need(ids.has(p), `问题 ${q.id} 的解锁条件 ${p} 不存在`)
    }
    const reached = new Set()
    for (let grew = true; grew;) {
      grew = false
      for (const q of qs) if (!reached.has(q.id) && (!(q.after ?? []).length || q.after.some(p => reached.has(p)))) { reached.add(q.id); grew = true }
    }
    const stuck = qs.filter(q => !reached.has(q.id)).map(q => q.id)
    need(!stuck.length, `以下问题永远无法解锁：${stuck.join('、')}`)
  } else {
    len(c.context, 500, 'context', true)
    len(c.labNote, 1000, 'labNote', !c.script)
    if (c.script) checkScript(c.script, total, need, len)
    for (const p of c.priors ?? []) {
      len(p.label, 32, '前次结果标签', true)
      need(p.labs?.length && p.labs.every(b => b.itemName && b.metrics?.length && b.metrics.every(m => m.name && m.value)), `前次结果 ${p.label} 格式无效`)
    }
    need((c.priors ?? []).length <= 3, '前次结果最多 3 组')
  }

  // Student-visible text must never carry the fictional identifiers the seed creates.
  const visible = JSON.stringify([c.title, c.context, c.record, c.consult, c.order, labKey(c.labs ?? []), c.labNote, c.labs])
  for (const bad of ['实训虚构', 'vp-train', 'REGTRAIN', 'LABTRAIN', '199000099']) need(!visible.includes(bad), `学生可见文本含虚构标识：${bad}`)
  return errs
}

const ID = /^[A-Za-z0-9_-]{1,16}$/
/** Mirrors LabScripts.validate on the server. */
function checkScript(s, metricTotal, need, len) {
  need(['MAIN', 'CALC', 'CREDIBILITY', 'TREND'].includes(s.kind), `剧本类型无效：${s.kind}`)
  const nodes = s.nodes ?? []
  need(nodes.length >= 1 && nodes.length <= 12, `剧本步骤 ${nodes.length}，应为 1-12 步`)
  const blocks = new Set()
  for (const b of s.blocks ?? []) {
    need(ID.test(b.id ?? '') && !blocks.has(b.id), `揭示内容编号无效或重复：${b.id}`); blocks.add(b.id)
    need(b.lab || b.reaction, `揭示内容 ${b.id} 需要结果或反应`)
    len(b.title, 64, `揭示 ${b.id} 标题`); len(b.reaction, 300, `揭示 ${b.id} 反应`)
    if (b.lab) need(b.lab.itemName && b.lab.metrics?.length && b.lab.metrics.every(m => m.name && m.value), `揭示 ${b.id} 的检验结果格式无效`)
  }
  const used = new Set(), ids = new Set()
  const idx = (i, what) => need(Number.isInteger(i) && i >= 0 && i < metricTotal, `${what}指标序号无效：${i}`)
  for (const n of nodes) {
    const at = `步骤 ${n.id} `
    need(ID.test(n.id ?? '') && !ids.has(n.id), `剧本步骤编号无效或重复：${n.id}`); ids.add(n.id)
    need(!n.skill || ['识别', '归类', '鉴别', '计算', '可信度', '对比', '下一步'].includes(n.skill), `${at}能力标签无效：${n.skill}`)
    len(n.prompt, 300, `${at}题干`, true); len(n.intro, 500, `${at}引入`); len(n.explain, 1000, `${at}讲解`)
    need(n.weight == null || (n.weight > 0 && n.weight <= 5), `${at}权重为 0-5`)
    if (n.type === 'MARK') {
      need(n.targets?.length, `${at}至少设一个必标指标`)
      const seen = new Set()
      for (const i of [...(n.targets ?? []), ...(n.acceptable ?? [])]) { idx(i, at); need(!seen.has(i), `${at}指标 ${i} 重复`); seen.add(i) }
    } else if (n.type === 'SINGLE' || n.type === 'MULTI') {
      const opts = n.options ?? []
      need(opts.length >= 2 && opts.length <= 12, `${at}选项为 2-12 个`)
      const oids = new Set()
      for (const o of opts) {
        need(ID.test(o.id ?? '') && !oids.has(o.id), `${at}选项编号无效或重复：${o.id}`); oids.add(o.id)
        len(o.text, 100, `${at}选项 ${o.id}`, true); len(o.feedback, 300, `${at}选项 ${o.id} 反馈`)
        for (const r of o.reveal ?? []) { need(blocks.has(r), `${at}选项 ${o.id} 揭示的 ${r} 不存在`); used.add(r) }
        if (n.type === 'SINGLE') need(typeof o.credit === 'number' && o.credit >= 0 && o.credit <= 1, `${at}选项 ${o.id} 得分为 0-1`)
        else {
          need(['REQUIRED', 'OPTIONAL', 'UNNECESSARY'].includes(o.level), `${at}选项 ${o.id} 须标明 REQUIRED/OPTIONAL/UNNECESSARY`)
          need(o.penalty == null || (o.penalty >= 0 && o.penalty <= 1), `${at}选项 ${o.id} 扣分为 0-1`)
        }
      }
      if (n.type === 'SINGLE') need(opts.some(o => o.credit >= 1), `${at}至少一个满分选项`)
      else need(opts.some(o => o.level === 'REQUIRED'), `${at}至少一个必选项`)
    } else if (n.type === 'NUMBER') {
      const k = n.number ?? {}
      need(Number.isFinite(k.value) && Number.isFinite(k.tolerance) && k.tolerance >= 0, `${at}请填写答案数值和容差`)
      len(k.unit, 16, `${at}单位`)
    } else need(false, `${at}类型无效：${n.type}`)
  }
  for (const b of blocks) need(used.has(b), `揭示内容 ${b} 没有被任何选项引用`)
}

// Words a patient would not normally say. Skipped when the doctor's question uses the word first, or when the patient
// reports what someone else said ("医生说…").
const JARGON = ['肌酐', '转氨酶', '溃疡', '反流', 'mmHg', '激素替代', '肝功能', '肾功能', '彩超', '二尖瓣', '脱垂',
  '心悸', '盗汗', '畏寒', '寒战', '咯血', '呕血', '黑便', '里急后重', '放射痛', '压榨', '端坐', '夜间阵发', '尿潴留', '蛋白尿',
  '房颤', '早搏', '慢阻肺', 'COPD', 'INR', 'ALT', 'Hb', 'eGFR', '糖化', '间歇性跛行', '心绞痛', '晕厥']
/** Style warnings for the patient's own words; errors under --strict. */
export function lint(c) {
  const out = []
  for (const q of c.consult?.questions ?? []) {
    if (q.category !== '问诊') continue
    for (const t of JARGON) {
      if (!q.answer.includes(t) || q.prompt.includes(t)) continue
      const i = q.answer.indexOf(t)
      if (/(说|讲|告诉我|诊断|查出来?)[^。；]*$/.test(q.answer.slice(0, i))) continue
      out.push(`问题 ${q.id} 的回答里有术语「${t}」，病人的原话应口语化`)
    }
  }
  if (c.kind === 'LAB_READING' && !c.script) out.push('旧格式检验题（逐项比大小），待改为分步剧本')
  return out
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const strict = process.argv.includes('--strict')
  const cases = await loadCases(process.argv.slice(2).filter(a => !a.startsWith('--')))
  let bad = 0, warned = 0
  const codes = new Map(), nos = new Map()
  for (const c of cases) {
    const errs = check(c)
    const warns = lint(c)
    if (strict) errs.push(...warns.filter(w => w.includes('术语')))
    if (codes.has(c.code)) errs.push(`code 与 ${codes.get(c.code)} 重复`)
    if (nos.has(c.no)) errs.push(`no ${c.no} 与 ${nos.get(c.no)} 重复`)
    codes.set(c.code, c.code); nos.set(c.no, c.code)
    const metrics = (c.labs ?? []).reduce((n, l) => n + l.metrics.length, 0)
    console.log(`${errs.length ? '✗' : '✓'} ${c.code} ${c.kind} ${c.group} ${c.stars}★ 指标 ${metrics}${c.consult ? ` 问题 ${c.consult.questions.length}` : ''}`)
    for (const e of errs) console.log(`    - ${e}`)
    for (const w of warns.filter(w => !errs.includes(w))) console.log(`    ! ${w}`)
    warned += warns.length ? 1 : 0
    bad += errs.length ? 1 : 0
  }
  console.log(`${cases.length} 题，${bad} 题有问题，${warned} 题有提醒`)
  process.exit(bad ? 1 : 0)
}
