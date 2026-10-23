/**
 * Builders shared by the library case files. Everything built here is fictional teaching data.
 */

/** Consultation question: category is 问诊 (history) or 查体 (examination). after lists the questions that unlock it (any one). */
export const Q = (id, category, prompt, answer, ...after) => ({ id, category, prompt, answer, ...(after.length ? { after } : {}) })

/**
 * One lab metric. lo/hi are the limits that apply to this patient (null for a one-sided range); the expected flag is
 * computed from them. Pass expect only when the value is not a plain number (e.g. "<0.005"); if it disagrees with the
 * computed flag the data is wrong and the run stops.
 */
export function M(name, value, unit, reference, lo, hi, expect = null, note = null) {
  const v = Number(value)
  // "<x" printed ranges exclude x; a value exactly on a one-sided limit is ambiguous for students.
  if ((lo == null && v === hi) || (hi == null && v === lo)) throw new Error(`${name} ${value}: 恰好等于单侧界值，请改用双侧范围或换数值`)
  const computed = Number.isNaN(v) ? null : lo != null && v < lo ? 'LOW' : hi != null && v > hi ? 'HIGH' : 'NORMAL'
  if (expect && computed && expect !== computed) throw new Error(`${name} ${value}: 预期 ${expect} 与参考范围计算结果 ${computed} 不一致`)
  const flag = expect ?? computed
  if (!flag) throw new Error(`${name} ${value}: 无法按参考范围判断，请写明预期结果`)
  return { name, value: String(value), unit, reference, lo, hi, flag, note }
}

/** One lab order of the visit with its result. item is the lab_item id. */
export function lab(item, meta, metrics) {
  return { item, sample: '静脉血', timing: 'UNKNOWN', method: '', purpose: '', ...meta, metrics }
}

/** Order key from { req, opt, no } maps of code -> reason; codes not listed default to 不必要 on the server. */
export function orderKey({ req = {}, opt = {}, no = {}, note = null }) {
  const items = []
  for (const [level, map] of [['REQUIRED', req], ['OPTIONAL', opt], ['UNNECESSARY', no]])
    for (const [code, reason] of Object.entries(map)) items.push({ code, level, reason: reason || null })
  return { items, note }
}

/** Lab key over all metrics of the visit, indexed in order across lab orders (the same order the server freezes). */
export function labKey(labs) {
  return labs.flatMap(l => l.metrics).map((m, index) => ({ index, expected: m.flag, note: m.note ?? null }))
}

/** Snapshot stored in lab_result.snapshot_json, in the shape the lab workflow writes. */
export function snapshot(l, date, idPrefix) {
  return {
    sampling: { collectedAt: `${date}T08:10:00`, dateSource: '虚构教学数据', sampleType: l.sample, timing: l.timing, method: l.method, patientVerified: true },
    metrics: l.metrics.map((m, i) => ({
      id: `${idPrefix}-${i + 1}`, code: '', name: m.name, valueType: Number.isNaN(Number(m.value)) ? 'QUALITATIVE' : 'NUMERIC', rawValue: m.value, unit: m.unit, referenceText: m.reference,
      lower: m.lo == null ? '' : String(m.lo), upper: m.hi == null ? '' : String(m.hi), reportedFlag: m.flag, origin: 'DOCTOR',
      refs: [], reviewed: true, unreadableReason: '',
    })),
    verificationNote: '虚构教学数据，已由带教医生核对。',
    summary: l.summary ?? '',
    interpretation: l.interpretation ?? '',
  }
}

// Reference ranges used by several cases (adult, as commonly printed on Chinese lab reports).
export const SEX = {
  hb: ['男 130-175；女 115-150 g/L', { 男: [130, 175], 女: [115, 150] }],
  hct: ['男 40-50；女 35-45 %', { 男: [40, 50], 女: [35, 45] }],
  rbc: ['男 4.3-5.8；女 3.8-5.1 ×10^12/L', { 男: [4.3, 5.8], 女: [3.8, 5.1] }],
  alt: ['男 9-50；女 7-40 U/L', { 男: [9, 50], 女: [7, 40] }],
  ast: ['男 15-40；女 13-35 U/L', { 男: [15, 40], 女: [13, 35] }],
  alp: ['男 45-125；女 35-100 U/L', { 男: [45, 125], 女: [35, 100] }],
  ggt: ['男 10-60；女 7-45 U/L', { 男: [10, 60], 女: [7, 45] }],
  cr: ['男 57-111；女 41-73 μmol/L', { 男: [57, 111], 女: [41, 73] }],
  ua: ['男 208-428；女 155-357 μmol/L', { 男: [208, 428], 女: [155, 357] }],
  uwbc: ['男 0-12；女 0-26 /μL', { 男: [0, 12], 女: [0, 26] }],
  urbc: ['男 0-12；女 0-24 /μL', { 男: [0, 12], 女: [0, 24] }],
  ck: ['男 50-310；女 40-200 U/L', { 男: [50, 310], 女: [40, 200] }],
  mb: ['男 28-72；女 25-58 ng/mL', { 男: [28, 72], 女: [25, 58] }],
  esr: ['男 0-15；女 0-20 mm/h', { 男: [0, 15], 女: [0, 20] }],
}
/** Metric with a sex-specific range: the printed text shows both, the limits follow the patient's sex. */
export function MS(sex, name, value, unit, range, note = null) {
  const [text, limits] = SEX[range]
  const [lo, hi] = limits[sex]
  return M(name, value, unit, text, lo, hi, null, note)
}

// ---------- step scripts for lab readings (StagedContracts.LabScript) ----------

/** Result block in the frozen shape; metrics come from M/MS. Used for revealed results and earlier results. */
export const block = (itemName, metrics) => ({ itemName, metrics: metrics.map((m, index) => ({ index, name: m.name, value: m.value, unit: m.unit, reference: m.reference })) })
/** Earlier results shown as an extra column; metrics are matched to the report by item and metric name. */
export const prior = (label, ...blocks) => ({ label, labs: blocks })

/** SINGLE option: credit 1 / 0.5 / 0. */
export const opt = (id, text, credit, feedback = null, reveal = null) => ({ id, text, credit, feedback, reveal })
/** MULTI option: level REQUIRED / OPTIONAL / UNNECESSARY; reveal lists block ids shown when picked (or ordered for the student). */
export const pick = (id, text, level, feedback = null, reveal = null, penalty = null) => ({ id, text, level, feedback, reveal, penalty })
/** Preset result and/or reaction ("上级医生：……", "患者：……"). Values never depend on the path. */
export const reveal = (id, { title = null, lab = null, reaction = null }) => ({ id, title, lab, reaction })

/** MARK targets/acceptable may be metric names; script() turns them into indexes over the visit's metrics. */
export const mark = (id, prompt, targets, more = {}) => ({ id, type: 'MARK', prompt, targets, ...more })
export const single = (id, prompt, options, more = {}) => ({ id, type: 'SINGLE', prompt, options, ...more })
export const multi = (id, prompt, options, more = {}) => ({ id, type: 'MULTI', prompt, options, ...more })
export const number = (id, prompt, value, tolerance, unit = null, more = {}) => ({ id, type: 'NUMBER', prompt, number: { value, tolerance, unit }, ...more })

/** Builds the script of a case, resolving metric names to the global metric index (same order the server freezes). */
export function script(kind, labs, nodes, blocks = []) {
  const names = labs.flatMap(l => l.metrics.map(m => m.name))
  const at = x => {
    if (typeof x === 'number') return x
    const i = names.indexOf(x)
    if (i < 0 || names.lastIndexOf(x) !== i) throw new Error(`指标「${x}」不存在或重名`)
    return i
  }
  return { kind, blocks, nodes: nodes.map(n => n.type !== 'MARK' ? n : { ...n, targets: n.targets.map(at), acceptable: n.acceptable ? n.acceptable.map(at) : null }) }
}
