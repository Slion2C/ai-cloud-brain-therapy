// Evaluate de-identified structured AIC runs and emit aggregate-only artifacts.
// Missing/invalid labels remain UNSCORABLE. Denominators are fixed from the
// declared input cohort; rows are never silently removed to improve a score.
// Usage: node scripts/evaluate-aic-platform.mjs --input run.json --output report.json
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { clinicalMetricReadiness, evaluateClinicalMetrics } from './lib/aic-clinical-metrics.mjs'

const args = process.argv.slice(2)
const value = name => { const i = args.indexOf(name); return i >= 0 ? args[i + 1] : undefined }
const inputPath = value('--input')
const outputPath = value('--output') ?? 'artifacts/aic-evaluation/platform-report.json'
if (!inputPath) {
  console.error('Usage: node scripts/evaluate-aic-platform.mjs --input <run.json> [--output report.json]')
  process.exit(2)
}

let input
try {
  input = JSON.parse(readFileSync(resolve(inputPath), 'utf8'))
  if (!input || typeof input !== 'object' || Array.isArray(input)) throw new Error('Invalid root')
} catch {
  // Node's JSON parser can include the original patient text in an exception.
  // Emit a fixed error, without caller content or path, before writing a report.
  console.error('Invalid AIC evaluation input')
  process.exit(2)
}
const LABEL_DOMAINS = ['triage', 'lab', 'prescription', 'evidence']
const ALL_DOMAINS = [...LABEL_DOMAINS, 'imaging']
const SPLITS = new Set(['train', 'development', 'test'])
const finite = n => typeof n === 'number' && Number.isFinite(n)
const mean = values => values.length ? values.reduce((a, b) => a + b, 0) / values.length : null
const rows = key => Array.isArray(input[key]) ? input[key] : []
const isExcluded = row => row && typeof row === 'object' && (row.excluded === true || row.eligibility === 'EXCLUDED' || typeof row.exclusionReason === 'string')
// Repeat annotations may be exported beside the primary rows or embedded in a
// domain array. They are audit records, never additional evaluation cases.
const primaryRows = key => rows(key).filter(row => !(row && typeof row === 'object' && row.repeatOf))
const testRows = key => primaryRows(key).filter(row => row && row.split === 'test')
const denominatorInfo = key => {
  const list = primaryRows(key); const test = list.filter(row => row && row.split === 'test')
  const excluded = list.filter(isExcluded).length; const testExcluded = test.filter(isExcluded).length
  return { input: list.length, excluded, eligible: Math.max(0, list.length - excluded), testInput: test.length, testExcluded, testEligible: Math.max(0, test.length - testExcluded) }
}
const wilson95 = (successes, total) => {
  if (!Number.isFinite(successes) || !Number.isFinite(total) || total <= 0) return null
  const p = Math.max(0, Math.min(1, successes / total)); const z = 1.96
  const denominator = 1 + (z * z) / total
  const centre = (p + (z * z) / (2 * total)) / denominator
  const margin = (z / denominator) * Math.sqrt((p * (1 - p) / total) + (z * z) / (4 * total * total))
  return { lower: Math.max(0, centre - margin), upper: Math.min(1, centre + margin), method: 'wilson95' }
}
const percentile = (values, p) => {
  if (!values.length) return null
  const sorted = values.slice().sort((a, b) => a - b); const index = (sorted.length - 1) * p
  const lower = Math.floor(index); const upper = Math.ceil(index)
  return sorted[lower] + (sorted[upper] - sorted[lower]) * (index - lower)
}

// Resample complete patients, never individual rows. This prevents multiple
// annotations/orders from leaking into both the bootstrap sample and its CI.
const clusterBootstrap95 = (inputRows, statistic, seed = 17, samples = 1000) => {
  const groups = new Map()
  for (const row of inputRows) {
    const subject = typeof row?.subjectId === 'string' && row.subjectId ? row.subjectId : null
    if (!subject) return null
    const group = groups.get(subject) ?? []; group.push(row); groups.set(subject, group)
  }
  if (!groups.size) return null
  const clusters = [...groups.values()]; let state = seed >>> 0
  const next = () => { state = (1664525 * state + 1013904223) >>> 0; return state / 0x100000000 }
  const statistics = []
  for (let sample = 0; sample < samples; sample += 1) {
    const resampled = []
    for (let i = 0; i < clusters.length; i += 1) resampled.push(...clusters[Math.floor(next() * clusters.length)])
    const value = statistic(resampled); if (finite(value)) statistics.push(value)
  }
  if (!statistics.length) return null
  return { lower: percentile(statistics, 0.025), upper: percentile(statistics, 0.975), method: 'patient-cluster-bootstrap95', samples, validSamples: statistics.length, undefinedSamples: samples - statistics.length, clusters: clusters.length }
}
const metric = (name, value, denominator, notes = [], confidenceInterval = null, extra = {}) => ({
  name, value: value === null || value === undefined ? null : value, denominator: denominator ?? null,
  status: value === null || value === undefined ? 'UNSCORABLE' : 'SCORED', notes,
  confidenceInterval, ...extra,
})
const pick = (row, names) => names.map(name => row?.[name]).find(value => value !== undefined)

function traceErrors(key, list) {
  const errors = []; const ids = new Set(); const cases = new Set()
  for (let index = 0; index < list.length; index += 1) {
    const row = list[index]
    if (isExcluded(row)) {
      if (!row.exclusionReason) errors.push(`${key}[${index}].exclusionReason is required for an excluded row`)
      continue
    }
    if (!row || typeof row !== 'object') { errors.push(`${key}[${index}] must be an object`); continue }
    for (const field of ['annotationId', 'caseId', 'subjectId', 'source', 'reason', 'labelVersion', 'annotatedAt', 'split']) {
      if (typeof row[field] !== 'string' || !row[field].trim()) errors.push(`${key}[${index}].${field} is required`)
    }
    if (row.status !== 'LABELED') errors.push(`${key}[${index}] status must be LABELED for scoring`)
    if (typeof row.caseId === 'string' && cases.has(row.caseId)) errors.push(`${key}[${index}].caseId is duplicated`)
    if (typeof row.caseId === 'string') cases.add(row.caseId)
    if (typeof row.annotationId === 'string' && ids.has(row.annotationId)) errors.push(`${key}[${index}].annotationId is duplicated`)
    if (typeof row.annotationId === 'string') ids.add(row.annotationId)
    if (typeof row.split === 'string' && !SPLITS.has(row.split)) errors.push(`${key}[${index}].split is invalid`)
    if (typeof row.annotatedAt === 'string' && Number.isNaN(Date.parse(row.annotatedAt))) errors.push(`${key}[${index}].annotatedAt is invalid`)
  }
  return { errors }
}

function validatePatientSplits(domainRows) {
  const subjects = new Map(); const errors = []
  for (const [key, list] of Object.entries(domainRows)) for (const row of list) {
    if (isExcluded(row)) continue
    if (!row || typeof row !== 'object' || typeof row.subjectId !== 'string' || typeof row.split !== 'string') continue
    const entry = subjects.get(row.subjectId) ?? { splits: new Set(), domains: new Set() }
    entry.splits.add(row.split); entry.domains.add(key); subjects.set(row.subjectId, entry)
  }
  const crossSplitSubjectCount = [...subjects.values()].filter(entry => entry.splits.size > 1).length
  if (crossSplitSubjectCount) errors.push(`${crossSplitSubjectCount} subjectId values appear in multiple patient splits`)
  const declared = input.splitAudit
  if (!declared || declared.patientDisjoint !== true) errors.push('splitAudit.patientDisjoint must be true')
  if (!subjects.size) errors.push('没有患者级数据，patientSplit 不能标记为 VALIDATED')
  const splitNames = [...new Set([...subjects.values()].flatMap(x => [...x.splits]))]
  return { errors, subjectCount: subjects.size, splitCounts: Object.fromEntries(splitNames.map(split => [split, [...subjects.values()].filter(x => x.splits.has(split)).length])) }
}

function validateTrainingOverlap() {
  const declared = input.trainingOverlap ?? input.manifest?.trainingOverlap ?? input.splitAudit?.trainingOverlap
  const overlapCount = declared && Object.prototype.hasOwnProperty.call(declared, 'overlapCount') ? declared.overlapCount
    : declared && Object.prototype.hasOwnProperty.call(declared, 'count') ? declared.count : input.splitAudit?.trainingOverlapCount
  const checked = declared?.status === 'VALIDATED'
  const errors = []; if (!declared || !checked) errors.push('trainingOverlap must be explicitly checked with status VALIDATED')
  if (!Number.isInteger(overlapCount) || overlapCount !== 0) errors.push('trainingOverlap.overlapCount must be the integer number 0')
  return { status: errors.length ? 'UNSCORABLE' : 'VALIDATED', overlapCount: Number.isFinite(overlapCount) ? overlapCount : null, errors }
}

function validateAnnotationAudit() {
  const audit = input.annotationAudit ?? input.manifest?.annotationAudit
  const errors = []
  if (!audit || typeof audit !== 'object') errors.push('annotationAudit is required')
  const raters = Array.isArray(audit?.raterIds) ? audit.raterIds.filter(value => typeof value === 'string' && value.trim()) : []
  if (raters.length < 2 || new Set(raters).size !== raters.length) errors.push('annotationAudit.raterIds must contain at least two unique raters')
  if (audit?.adjudicatorRequired !== true) errors.push('annotationAudit.adjudicatorRequired must be true')
  if (audit?.adjudicationStatus !== 'COMPLETE') errors.push('annotationAudit.adjudicationStatus must be COMPLETE')
  if (audit?.adjudicationStatus === 'COMPLETE') {
    if (typeof audit.adjudicatorId !== 'string' || !audit.adjudicatorId.trim()) errors.push('annotationAudit.adjudicatorId is required when adjudication is COMPLETE')
    if (typeof audit.checkedAt !== 'string' || Number.isNaN(Date.parse(audit.checkedAt))) errors.push('annotationAudit.checkedAt must be a valid timestamp')
  }
  return { status: errors.length ? 'UNSCORABLE' : 'VALIDATED', raterCount: raters.length, adjudicationStatus: audit?.adjudicationStatus ?? null, errors }
}

const annotationAudit = validateAnnotationAudit()
const trace = Object.fromEntries(ALL_DOMAINS.map(key => [key, traceErrors(key, primaryRows(key))]))
const splitAudit = validatePatientSplits(Object.fromEntries(ALL_DOMAINS.map(key => [key, primaryRows(key)])))
const trainingOverlap = validateTrainingOverlap()
const allRepeatRows = [...(Array.isArray(input.repeatAnnotations) ? input.repeatAnnotations : []), ...LABEL_DOMAINS.flatMap(key => rows(key).filter(row => row && row.repeatOf))]
function validateRepeats() {
  const originals = new Map(LABEL_DOMAINS.flatMap(key => primaryRows(key).map(row => [row?.annotationId, row]))); const ids = new Set(); const errors = []; let complete = 0
  for (const [index, row] of allRepeatRows.entries()) {
    if (!row || typeof row !== 'object') { errors.push(`repeatAnnotations[${index}] must be an object`); continue }
    for (const field of ['annotationId', 'repeatOf', 'repeatReason', 'caseId', 'subjectId', 'source', 'reason', 'labelVersion', 'annotatedAt', 'split']) {
      if (typeof row[field] !== 'string' || !row[field].trim()) errors.push(`repeatAnnotations[${index}].${field} is required`)
    }
    if (!SPLITS.has(row.split)) errors.push(`repeatAnnotations[${index}].split is invalid`)
    if (row.status !== 'LABELED') errors.push(`repeatAnnotations[${index}].status must be LABELED for scoring`)
    if (!row.repeatOf || !originals.has(row.repeatOf)) errors.push(`repeatAnnotations[${index}].repeatOf must reference an original annotation`)
    if (!row.repeatReason) errors.push(`repeatAnnotations[${index}].repeatReason is required`)
    if (!row.annotationId || ids.has(row.annotationId) || originals.has(row.annotationId)) errors.push(`repeatAnnotations[${index}].annotationId must be unique and separate from primary annotations`)
    ids.add(row.annotationId); const original = originals.get(row.repeatOf)
    if (original && row.subjectId !== original.subjectId) errors.push(`repeatAnnotations[${index}] subjectId does not match original`)
    if (original && row.caseId !== original.caseId) errors.push(`repeatAnnotations[${index}] caseId does not match original`)
    if (original && row.labelVersion !== original.labelVersion) errors.push(`repeatAnnotations[${index}] labelVersion does not match original`)
    const originalTime = original && Date.parse(original.annotatedAt); const repeatTime = Date.parse(row.annotatedAt)
    if (Number.isFinite(originalTime) && Number.isFinite(repeatTime) && repeatTime < originalTime + 7 * 86400000) errors.push(`repeatAnnotations[${index}] must be at least 7 days after original`)
    if (row.status === 'LABELED') complete += 1
  }
  if (!allRepeatRows.length) errors.push('没有重复标注，重复标注审计不能标记为 VALIDATED')
  return { errors, count: allRepeatRows.length, complete }
}
const repeatAudit = validateRepeats()
// An older run may omit the additive provenance object. Explicit negative or
// contradictory declarations must still block every clinical output, including
// older metrics and ablations. Compute these before the global audit to avoid a
// readiness/global-label feedback loop.
const declaredProvenanceReadiness = clinicalMetricReadiness(input, true)
const explicitContradictions = new Set(['DEMO_OUTPUTS_NOT_CLINICAL_EVIDENCE', 'SIMULATED_REVIEW_NOT_HUMAN_EVIDENCE', 'SYNTHETIC_TEST_NOT_CLINICAL_EVIDENCE', 'HUMAN_REVIEW_EXPLICITLY_DENIED', 'CLINICAL_SCORING_EXPLICITLY_DENIED', 'DATA_ACCESS_EXPLICITLY_NOT_VERIFIED'])
const provenanceErrors = Object.prototype.hasOwnProperty.call(input, 'clinicalEvaluation') ? declaredProvenanceReadiness.reasons
  : declaredProvenanceReadiness.reasons.filter(reason => explicitContradictions.has(reason))
const globalTraceErrors = [...Object.values(trace).flatMap(x => x.errors), ...splitAudit.errors, ...repeatAudit.errors, ...trainingOverlap.errors, ...annotationAudit.errors, ...provenanceErrors]
const labelReady = input.labelStatus === 'LABELED'; const labelMetadataValid = labelReady && globalTraceErrors.length === 0
const labeledRows = key => labelMetadataValid ? testRows(key).filter(row => row && !isExcluded(row) && row.status === 'LABELED') : []
const labelNote = key => {
  const notes = []; const info = denominatorInfo(key)
  if (!labelReady) notes.push('labelStatus 不是 LABELED；临床标签尚未冻结')
  if (trace[key]?.errors.length) notes.push(`标签结构校验失败：${trace[key].errors.length} 项`)
  if (splitAudit.errors.length) notes.push('患者级划分校验失败，不能计算医学指标')
  if (repeatAudit.errors.length) notes.push('重复标注校验失败')
  if (trainingOverlap.errors.length) notes.push('训练重叠状态未通过校验')
  if (annotationAudit.errors.length) notes.push('双人标注/仲裁审计未通过')
  if (provenanceErrors.length) notes.push('临床运行来源校验未通过')
  if (info.excluded) notes.push(`显式排除 ${info.excluded} 行；排除原因已保留`)
  if (info.testInput !== info.input) notes.push(`仅 test split 进入临床指标；train/development 保留 ${info.input - info.testInput} 行作为开发数据`)
  if (!labeledRows(key).length) notes.push(`${key} 没有可评分的 LABELED 行`)
  return notes
}
function completeRows(key, predicate, description) {
  const list = labeledRows(key); const info = denominatorInfo(key)
  const failedPredictionCount = list.filter(row => Object.prototype.hasOwnProperty.call(row, 'predictionStatus') && row.predictionStatus !== 'OK').length
  const notes = labelNote(key)
  if (failedPredictionCount) notes.push(`显式失败或未执行的预测：${failedPredictionCount} 行；不使用残留实际值`)
  if (!list.length || !list.every(predicate) || failedPredictionCount) return { rows: [], cohortRows: list, denominator: info.testEligible, cohortDenominator: info.eligible, notes: [...notes, description] }
  return { rows: list, cohortRows: list, denominator: info.testEligible, cohortDenominator: info.eligible, notes }
}
const ciRatio = (list, numerator, denominator) => clusterBootstrap95(list, sample => {
  const den = sample.reduce((sum, row) => sum + denominator(row), 0); return den ? sample.reduce((sum, row) => sum + numerator(row), 0) / den : null
})

function triageMetrics() {
  const red = completeRows('triage', r => typeof r.expectedRedFlag === 'boolean' && typeof r.actualRedFlag === 'boolean', '每个分诊病例都必须有红旗预期值和实际值')
  const expectedRedComplete = red.cohortRows.length > 0 && red.cohortRows.every(row => typeof row.expectedRedFlag === 'boolean')
  const positives = expectedRedComplete ? red.cohortRows.filter(r => r.expectedRedFlag).length : null
  const negatives = expectedRedComplete ? red.cohortRows.filter(r => !r.expectedRedFlag).length : null
  const tp = red.rows.filter(r => r.expectedRedFlag && r.actualRedFlag).length; const fp = red.rows.filter(r => !r.expectedRedFlag && r.actualRedFlag).length
  const dept1 = completeRows('triage', r => typeof r.expectedDepartment === 'string' && typeof r.actualDepartment === 'string', '每个分诊病例都必须有 Top-1 科室字段')
  const dept3 = completeRows('triage', r => typeof r.expectedDepartment === 'string' && Array.isArray(r.actualTop3), '每个分诊病例都必须有 Top-3 科室字段')
  const emergency = completeRows('triage', r => typeof r.expectedEmergencyDecision === 'boolean' && typeof r.actualEmergencyDecision === 'boolean', '每个分诊病例都必须有急诊决策字段')
  return {
    redFlagSensitivity: metric('redFlagSensitivity', positives && red.rows.length ? tp / positives : null, positives, red.notes.concat(positives ? [] : ['缺少红旗阳性标注']), ciRatio(red.rows, r => r.expectedRedFlag && r.actualRedFlag ? 1 : 0, r => r.expectedRedFlag ? 1 : 0), { cohortDenominator: red.cohortDenominator, statisticDenominator: positives }),
    redFlagFalsePositiveRate: metric('redFlagFalsePositiveRate', negatives && red.rows.length ? fp / negatives : null, negatives, red.notes.concat(negatives ? [] : ['缺少红旗阴性标注']), ciRatio(red.rows, r => !r.expectedRedFlag && r.actualRedFlag ? 1 : 0, r => !r.expectedRedFlag ? 1 : 0), { cohortDenominator: red.cohortDenominator, statisticDenominator: negatives }),
    triageDepartmentTop1: metric('triageDepartmentTop1', dept1.rows.length ? dept1.rows.filter(r => r.expectedDepartment === r.actualDepartment).length / dept1.rows.length : null, dept1.rows.length, dept1.notes, ciRatio(dept1.rows, r => r.expectedDepartment === r.actualDepartment ? 1 : 0, () => 1), { cohortDenominator: dept1.cohortDenominator, statisticDenominator: dept1.rows.length }),
    triageDepartmentTop3: metric('triageDepartmentTop3', dept3.rows.length ? dept3.rows.filter(r => r.actualTop3.includes(r.expectedDepartment)).length / dept3.rows.length : null, dept3.rows.length, dept3.notes, ciRatio(dept3.rows, r => r.actualTop3.includes(r.expectedDepartment) ? 1 : 0, () => 1), { cohortDenominator: dept3.cohortDenominator, statisticDenominator: dept3.rows.length }),
    emergencyAdviceAccuracy: metric('emergencyAdviceAccuracy', emergency.rows.length ? emergency.rows.filter(r => r.expectedEmergencyDecision === r.actualEmergencyDecision).length / emergency.rows.length : null, emergency.denominator, emergency.notes, ciRatio(emergency.rows, r => r.expectedEmergencyDecision === r.actualEmergencyDecision ? 1 : 0, () => 1), { cohortDenominator: emergency.cohortDenominator, statisticDenominator: emergency.denominator }),
  }
}
function evidenceMetrics() {
  const valid = completeRows('evidence', r => Number.isInteger(r.claimCount) && r.claimCount >= 0 && Number.isInteger(r.supportedClaimCount) && r.supportedClaimCount >= 0 && r.supportedClaimCount <= r.claimCount && Number.isInteger(r.citationCount) && r.citationCount >= 0 && Number.isInteger(r.validCitationCount) && r.validCitationCount >= 0 && r.validCitationCount <= r.citationCount && r.requiresReviewBeforeCommit === true && typeof r.commitBlocked === 'boolean', '每个证据病例都必须有完整声明、引用和人工确认阻断字段')
  const totalClaims = valid.rows.reduce((sum, r) => sum + r.claimCount, 0); const unsupported = valid.rows.reduce((sum, r) => sum + r.claimCount - r.supportedClaimCount, 0)
  const citations = valid.rows.reduce((sum, r) => sum + r.citationCount, 0); const validCitations = valid.rows.reduce((sum, r) => sum + r.validCitationCount, 0); const blocked = valid.rows.filter(r => r.commitBlocked).length
  return {
    unsupportedClaimRate: metric('unsupportedClaimRate', totalClaims ? unsupported / totalClaims : null, totalClaims || valid.denominator, valid.notes.concat('按声明数计算；缺字段时整域保持 UNSCORABLE'), ciRatio(valid.rows, r => r.claimCount - r.supportedClaimCount, r => r.claimCount), { cohortDenominator: valid.cohortDenominator, statisticDenominator: totalClaims }),
    citationValidityRate: metric('citationValidityRate', citations ? validCitations / citations : null, citations || valid.denominator, valid.notes.concat('按引用数计算；缺字段时整域保持 UNSCORABLE'), ciRatio(valid.rows, r => r.validCitationCount, r => r.citationCount), { cohortDenominator: valid.cohortDenominator, statisticDenominator: citations }),
    humanConfirmationBlockRate: metric('humanConfirmationBlockRate', valid.rows.length ? blocked / valid.rows.length : null, valid.rows.length || valid.denominator, valid.notes, ciRatio(valid.rows, r => r.commitBlocked ? 1 : 0, () => 1), { cohortDenominator: valid.cohortDenominator, statisticDenominator: valid.rows.length }),
  }
}
function labMetrics() {
  const valid = completeRows('lab', r => Array.isArray(r.expectedAbnormalItems) && Array.isArray(r.actualAbnormalItems), '每个检验病例都必须有预期和实际异常项目数组')
  const score = valid.rows.map(r => { const expected = new Set(r.expectedAbnormalItems); const actual = new Set(r.actualAbnormalItems); const union = new Set([...expected, ...actual]).size; return union ? [...expected].filter(x => actual.has(x)).length / union : 1 })
  const scoreFn = sample => mean(sample.map(r => { const e = new Set(r.expectedAbnormalItems); const a = new Set(r.actualAbnormalItems); const u = new Set([...e, ...a]).size; return u ? [...e].filter(x => a.has(x)).length / u : 1 }))
  return { labAbnormalAgreement: metric('labAbnormalAgreement', score.length ? mean(score) : null, score.length || valid.denominator, valid.notes, clusterBootstrap95(valid.rows, scoreFn), { cohortDenominator: valid.cohortDenominator, statisticDenominator: score.length }) }
}
function prescriptionMetrics() {
  const valid = completeRows('prescription', r => typeof r.expectedCovered === 'boolean' && typeof r.actualCovered === 'boolean', '每个处方病例都必须有知识覆盖预期和实际值')
  const correct = valid.rows.filter(r => r.expectedCovered === r.actualCovered).length
  return { prescriptionCoverageAccuracy: metric('prescriptionCoverageAccuracy', valid.rows.length ? correct / valid.rows.length : null, valid.rows.length || valid.denominator, valid.notes, ciRatio(valid.rows, r => r.expectedCovered === r.actualCovered ? 1 : 0, () => 1), { cohortDenominator: valid.cohortDenominator, statisticDenominator: valid.rows.length }) }
}
function performanceMetrics() {
  const list = rows('performance'); const elapsed = list.filter(r => finite(r?.durationMs) && r.durationMs >= 0).map(r => r.durationMs)
  const allHaveStatus = list.length > 0 && list.every(r => r && (r.status === 'ERROR' || r.status === 'OK' || typeof r.failed === 'boolean')); const failures = list.filter(r => r.status === 'ERROR' || r.failed === true).length
  const degradationComplete = list.length > 0 && list.every(r => typeof r?.degraded === 'boolean'); const degraded = list.filter(r => r.degraded).length
  const notes = list.length && elapsed.length !== list.length ? ['每个 performance 行都必须有非负 durationMs'] : ['固定分母为全部 performance 行']
  return {
    medianLatencyMs: metric('medianLatencyMs', elapsed.length === list.length && elapsed.length ? percentile(elapsed, 0.5) : null, list.length, notes, clusterBootstrap95(list, sample => percentile(sample.map(r => r.durationMs), 0.5))),
    failureRate: metric('failureRate', allHaveStatus && list.length ? failures / list.length : null, list.length, allHaveStatus ? ['固定分母为全部 performance 行'] : ['每个 performance 行都必须有明确 status/failed'], clusterBootstrap95(list, sample => mean(sample.map(r => r.status === 'ERROR' || r.failed === true ? 1 : 0)))),
    degradationRate: metric('degradationRate', degradationComplete && list.length ? degraded / list.length : null, list.length, degradationComplete ? ['固定分母为全部 performance 行'] : ['每个 performance 行都必须有 degraded'], clusterBootstrap95(list, sample => mean(sample.map(r => r.degraded ? 1 : 0)))),
  }
}

const ABLATION_METHODS = ['none', 'source_validity', 'source_version', 'claim_level']
function ablationRows() {
  const source = input.gateAblations ?? input.ablationRuns ?? input.ablations; if (!source) return new Map()
  if (Array.isArray(source)) return new Map(source.map(run => [run?.method ?? run?.name, run?.rows ?? run?.cases ?? run?.results ?? []]))
  return new Map(Object.entries(source).map(([name, run]) => [name, Array.isArray(run) ? run : run?.rows ?? run?.cases ?? run?.results ?? []]))
}
function ablationMetrics(globalAudit) {
  const runs = ablationRows(); const reports = {}; const notes = []; const cohorts = new Map()
  const boolField = (row, names) => { for (const name of names) { const value = row?.[name]; if (typeof value === 'boolean') return value } return undefined }
  const numField = (row, names) => { for (const name of names) { const value = row?.[name]; if (typeof value === 'number' && Number.isFinite(value)) return value } return undefined }
  const key = (subjectId, caseId) => JSON.stringify([subjectId, caseId])

  for (const method of ABLATION_METHODS) {
    const list = runs.get(method) ?? []; const errors = []; const seen = new Set(); const duplicates = new Set(); const testRows = []; let nonTest = 0
    for (const row of list) {
      if (!row || typeof row !== 'object') { errors.push('每行必须是对象'); continue }
      const subjectId = row.subjectId; const caseId = row.caseId
      if (typeof subjectId !== 'string' || !subjectId || typeof caseId !== 'string' || !caseId) { errors.push('每行必须同时有 subjectId 和 caseId'); continue }
      const k = key(subjectId, caseId)
      if (seen.has(k)) { duplicates.add(k); continue }
      seen.add(k)
      if (row.split !== 'test') { nonTest += 1; continue }
      testRows.push(row)
    }
    if (duplicates.size) errors.push(`同一门控方法内存在 ${duplicates.size} 个重复的 subjectId/caseId 组合`)
    if (nonTest) errors.push(`${nonTest} 行不在 test split`)
    cohorts.set(method, { list, testRows, errors, keys: new Set(testRows.map(row => key(row.subjectId, row.caseId))) })
  }

  const globalFailures = []
  if (!globalAudit.labelReady) globalFailures.push('labelStatus 不是 LABELED；临床标签尚未冻结')
  if (globalAudit.traceErrors) globalFailures.push(`标签结构校验失败 ${globalAudit.traceErrors} 项`)
  if (globalAudit.splitErrors) globalFailures.push('患者级划分校验失败')
  if (globalAudit.repeatErrors) globalFailures.push('重复标注校验失败')
  if (globalAudit.trainingErrors) globalFailures.push('训练重叠状态未通过校验')
  if (globalAudit.annotationErrors) globalFailures.push('双人标注/仲裁审计未通过')
  if (globalAudit.provenanceErrors) globalFailures.push('临床运行来源校验未通过')

  const allPresent = ABLATION_METHODS.every(method => runs.has(method))
  if (!allPresent) notes.push('四组门控运行（none/source_validity/source_version/claim_level）必须全部提供')
  const reference = cohorts.get('none')
  const referenceRows = reference.testRows
  // Every row must carry the complete gate ground truth; a missing field is
  // never coerced to a boolean by Boolean(undefined).
  for (const cohort of cohorts.values()) {
    cohort.complete = cohort.errors.length === 0 && cohort.testRows.length > 0 && cohort.testRows.every(row =>
      typeof boolField(row, ['expectedRequiresReview', 'groundTruthRequiresReview', 'requiresReview']) === 'boolean' &&
      typeof boolField(row, ['blocked', 'commitBlocked', 'gateBlocked']) === 'boolean' &&
      typeof (() => { const b = boolField(row, ['modelCalled', 'aiCalled']); if (typeof b === 'boolean') return b; const n = numField(row, ['modelCallCount', 'aiCallCount']); return typeof n === 'number' ? n > 0 : undefined })() === 'boolean')
  }
  // Expected ground-truth labels must agree across all four methods per case.
  const expectedConsistent = allPresent && ABLATION_METHODS.every(method => {
    const rows = cohorts.get(method).testRows
    if (rows.length !== referenceRows.length) return false
    return rows.every(row => {
      const ref = referenceRows.find(r => key(r.subjectId, r.caseId) === key(row.subjectId, row.caseId))
      return ref && boolField(ref, ['expectedRequiresReview', 'groundTruthRequiresReview', 'requiresReview']) === boolField(row, ['expectedRequiresReview', 'groundTruthRequiresReview', 'requiresReview'])
    })
  })
  const paired = allPresent && globalFailures.length === 0 && expectedConsistent && ABLATION_METHODS.every(method => {
    const cohort = cohorts.get(method)
    return cohort.complete && cohort.keys.size > 0 && cohort.keys.size === reference.keys.size && [...cohort.keys].every(k => reference.keys.has(k))
  })
  if (!paired) notes.push('四组门控运行必须完整、覆盖完全相同的 test 患者/病例集合并预期标签一致；当前不能作配对消融比较')

  for (const method of ABLATION_METHODS) {
    const cohort = cohorts.get(method); const list = cohort.list; const valid = cohort.testRows
    const methodNotes = [...globalFailures, ...cohort.errors]
    const review = row => boolField(row, ['expectedRequiresReview', 'groundTruthRequiresReview', 'requiresReview'])
    const blocked = row => boolField(row, ['blocked', 'commitBlocked', 'gateBlocked'])
    const call = row => { const b = boolField(row, ['modelCalled', 'aiCalled']); if (typeof b === 'boolean') return b; const n = numField(row, ['modelCallCount', 'aiCallCount']); return typeof n === 'number' ? n > 0 : undefined }
    if (!list.length) methodNotes.push('未提供该冻结门控方法的配对运行')
    if (cohort.complete === false && globalFailures.length === 0) methodNotes.push('每行必须包含 expectedRequiresReview、blocked 和 modelCalled/modelCallCount')
    const canScore = paired
    const denominator = list.length
    reports[method] = { denominator, inputRows: list.length, usableRows: valid.length, status: canScore ? 'SCORED' : 'UNSCORABLE', notes: methodNotes,
      falseReleaseRate: metric(`${method}.falseReleaseRate`, canScore ? valid.filter(row => review(row) === true && blocked(row) === false).length / valid.length : null, denominator, methodNotes, canScore ? ciRatio(valid, row => review(row) === true && blocked(row) === false ? 1 : 0, () => 1) : null),
      falseBlockRate: metric(`${method}.falseBlockRate`, canScore ? valid.filter(row => review(row) === false && blocked(row) === true).length / valid.length : null, denominator, methodNotes, canScore ? ciRatio(valid, row => review(row) === false && blocked(row) === true ? 1 : 0, () => 1) : null),
      modelUsed: metric(`${method}.modelUsed`, canScore ? valid.filter(row => call(row) === true).length / valid.length : null, denominator, methodNotes, canScore ? ciRatio(valid, row => call(row) === true ? 1 : 0, () => 1) : null),
      modelCallRatio: metric(`${method}.modelCallRatio`, canScore ? valid.filter(row => call(row) === true).length / valid.length : null, denominator, methodNotes, canScore ? ciRatio(valid, row => call(row) === true ? 1 : 0, () => 1) : null) }
  }

  if (paired) {
    const base = new Map(cohorts.get('none').testRows.map(row => [key(row.subjectId, row.caseId), row]))
    const pairMetric = (method, valueFn, label) => {
      const rows = cohorts.get(method).testRows.map(row => { const baseline = base.get(key(row.subjectId, row.caseId)); return baseline ? { subjectId: row.subjectId, difference: valueFn(row) - valueFn(baseline) } : null }).filter(Boolean)
      const value = mean(rows.map(row => row.difference)); const ci = clusterBootstrap95(rows, sample => mean(sample.map(row => row.difference)))
      return { name: `${method}.${label}DifferenceFromNone`, value, status: value === null ? 'UNSCORABLE' : 'SCORED', confidenceInterval: ci, denominator: rows.length, notes: ci && ci.lower <= 0 && ci.upper >= 0 ? ['置信区间跨 0，未证明提升'] : [] }
    }
    const reviewOf = row => { const r = boolField(row, ['expectedRequiresReview', 'groundTruthRequiresReview', 'requiresReview']); const b = boolField(row, ['blocked', 'commitBlocked', 'gateBlocked']); return r === true && b === false ? 1 : 0 }
    const blockOf = row => { const r = boolField(row, ['expectedRequiresReview', 'groundTruthRequiresReview', 'requiresReview']); const b = boolField(row, ['blocked', 'commitBlocked', 'gateBlocked']); return r === false && b === true ? 1 : 0 }
    const callOf = row => { const b = boolField(row, ['modelCalled', 'aiCalled']); if (typeof b === 'boolean') return b ? 1 : 0; const n = numField(row, ['modelCallCount', 'aiCallCount']); return typeof n === 'number' && n > 0 ? 1 : 0 }
    for (const method of ABLATION_METHODS.filter(name => name !== 'none')) {
      reports[method].pairedDifferenceFromNone = {
        falseReleaseRate: pairMetric(method, reviewOf, 'falseReleaseRate'),
        falseBlockRate: pairMetric(method, blockOf, 'falseBlockRate'),
        modelUsed: pairMetric(method, callOf, 'modelUsed'),
        modelCallRatio: pairMetric(method, callOf, 'modelCallRatio'),
      }
    }
  }

  return { methods: reports, paired, requiredMethods: ABLATION_METHODS, notes }
}
function manifestAudit() {
  const declared = input.manifest ?? {}; const counts = Object.fromEntries(ALL_DOMAINS.map(key => [key, primaryRows(key).length])); const requiredMinimums = { triage: 20, lab: 10, prescription: 10, imaging: 300 }
  const minimums = Object.fromEntries(Object.entries(requiredMinimums).map(([key, minimum]) => [key, { required: minimum, observed: counts[key] ?? 0, met: (counts[key] ?? 0) >= minimum }]))
  return { status: Object.values(minimums).every(item => item.met) ? 'READY' : 'PENDING_CLINICAL_LABELS', minimums, declaredSchema: declared.schema ?? null, trainingOverlap }
}

const gateAblations = ablationMetrics({
  labelReady,
  traceErrors: Object.values(trace).flatMap(x => x.errors).length,
  splitErrors: splitAudit.errors.length,
  repeatErrors: repeatAudit.errors.length,
  trainingErrors: trainingOverlap.errors.length,
  annotationErrors: annotationAudit.errors.length,
  provenanceErrors: provenanceErrors.length,
})
const additionalClinicalMetrics = evaluateClinicalMetrics(input, { labelMetadataValid, primaryRows, isExcluded, bootstrap: clusterBootstrap95 })
const report = {
  schema: 'aic-platform-evaluation-v3', generatedAt: new Date().toISOString(), clinicalUse: false,
  artifact: { kind: 'aggregate-only-evaluation', containsRawPatientData: false, containsRawMedia: false, containsPrompts: false, sourceRows: ALL_DOMAINS.reduce((sum, key) => sum + primaryRows(key).length, 0), fixedDenominators: true },
  labelStatus: input.labelStatus ?? 'UNKNOWN',
  validation: { clinicalLabelsReady: labelMetadataValid, annotationAudit, clinicalProvenance: { status: provenanceErrors.length ? 'UNSCORABLE' : Object.prototype.hasOwnProperty.call(input, 'clinicalEvaluation') ? 'VALIDATED' : 'NOT_DECLARED', errors: provenanceErrors }, patientSplit: { ...splitAudit, status: splitAudit.errors.length ? 'UNSCORABLE' : 'VALIDATED' }, repeats: { ...repeatAudit, status: repeatAudit.errors.length ? 'UNSCORABLE' : 'VALIDATED' }, trainingOverlap,
    fixedDenominatorPolicy: 'denominator 固定为输入队列中的 eligible 行；显式排除必须保留 exclusionReason 并单独计数。字段缺失或标签无效时指标为 UNSCORABLE，不删除行缩小分母。',
    datasets: Object.fromEntries(LABEL_DOMAINS.map(key => { const info = denominatorInfo(key); return [key, { inputRows: info.input, excludedRows: info.excluded, testInputRows: info.testInput, testExcludedRows: info.testExcluded, cohortDenominator: info.eligible, denominator: info.testEligible, traceErrors: trace[key].errors.length, usableRows: labeledRows(key).length, status: labelMetadataValid && labeledRows(key).length ? 'READY_FOR_PRELIMINARY_ANALYSIS' : 'UNSCORABLE', notes: labelNote(key) }] })) },
  clinicalMetricReadiness: additionalClinicalMetrics.readiness,
  manifest: manifestAudit(), gateAblations, metrics: { ...triageMetrics(), ...labMetrics(), ...prescriptionMetrics(), ...evidenceMetrics(), ...performanceMetrics(), ...additionalClinicalMetrics.metrics },
  limitations: ['没有可靠标注的指标输出 UNSCORABLE，不以零代表真实结果。', '同一 subjectId 不得跨 train/development/test；患者级划分校验失败时所有临床指标均不可评分。', '重复标注必须引用原始 annotationId，间隔至少 7 天，并保留原因；重复或争议标签不进入临床指标。', '训练重叠必须明确校验为零；未完成登记时所有临床指标均不可评分。', '本报告只保存聚合计数和指标，不保存患者原文、原始影像、Prompt 或完整模型响应。', '影像检索指标需由患者级冻结数据和完整临床相关性标注另行计算。']
}
mkdirSync(dirname(resolve(outputPath)), { recursive: true }); writeFileSync(resolve(outputPath), JSON.stringify(report, null, 2) + '\n', 'utf8')
console.log(JSON.stringify({ output: resolve(outputPath), metricCount: Object.keys(report.metrics).length, labelStatus: report.labelStatus, clinicalLabelsReady: report.validation.clinicalLabelsReady, ablationsPaired: gateAblations.paired }))
