// Evaluate only structured, de-identified AIC runs. Missing labels remain UNSCORABLE.
// Usage: node scripts/evaluate-aic-platform.mjs --input run.json --output artifacts/aic-evaluation/platform-report.json
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs'
import { dirname, resolve } from 'node:path'

const args = process.argv.slice(2)
const value = name => { const i = args.indexOf(name); return i >= 0 ? args[i + 1] : undefined }
const inputPath = value('--input')
const outputPath = value('--output') ?? 'artifacts/aic-evaluation/platform-report.json'
if (!inputPath) {
  console.error('Usage: node scripts/evaluate-aic-platform.mjs --input <run.json> [--output <report.json>]')
  process.exit(2)
}

const input = JSON.parse(readFileSync(resolve(inputPath), 'utf8'))
const finite = n => typeof n === 'number' && Number.isFinite(n)
const mean = values => values.length ? values.reduce((a, b) => a + b, 0) / values.length : null
const wilson95 = (successes, total) => {
  if (!Number.isFinite(successes) || !Number.isFinite(total) || total <= 0) return null
  const p = Math.max(0, Math.min(1, successes / total))
  const z = 1.96
  const denominator = 1 + (z * z) / total
  const centre = (p + (z * z) / (2 * total)) / denominator
  const margin = (z / denominator) * Math.sqrt((p * (1 - p) / total) + (z * z) / (4 * total * total))
  return { lower: Math.max(0, centre - margin), upper: Math.min(1, centre + margin), method: 'wilson95' }
}
const percentile = (values, p) => {
  if (!values.length) return null
  const sorted = values.slice().sort((a, b) => a - b)
  const index = (sorted.length - 1) * p
  const lower = Math.floor(index)
  const upper = Math.ceil(index)
  return sorted[lower] + (sorted[upper] - sorted[lower]) * (index - lower)
}
const bootstrapStatistic95 = (values, statistic, seed = 17, samples = 1000) => {
  if (!values.length) return null
  let state = seed >>> 0
  const next = () => {
    state = (1664525 * state + 1013904223) >>> 0
    return state / 0x100000000
  }
  const statistics = []
  for (let sample = 0; sample < samples; sample += 1) {
    const resample = Array.from({ length: values.length }, () => values[Math.floor(next() * values.length)])
    statistics.push(statistic(resample))
  }
  return { lower: percentile(statistics, 0.025), upper: percentile(statistics, 0.975), method: 'bootstrap95', samples }
}
const bootstrapMean95 = values => bootstrapStatistic95(values, sample => mean(sample))
const bootstrapMedian95 = values => bootstrapStatistic95(values, sample => percentile(sample, 0.5))
const metric = (name, value, denominator, notes = [], confidenceInterval = null) => ({
  name,
  value: value === null || value === undefined ? null : value,
  denominator: denominator ?? null,
  status: value === null || value === undefined ? 'UNSCORABLE' : 'SCORED',
  notes,
  confidenceInterval,
})
const rows = key => Array.isArray(input[key]) ? input[key] : []
const labelReady = input.labelStatus === 'LABELED'
const hasLabelMetadata = row => Boolean(row && typeof row.caseId === 'string' && row.caseId.trim()
  && typeof row.source === 'string' && row.source.trim()
  && typeof row.reason === 'string' && row.reason.trim()
  && typeof row.labelVersion === 'string' && row.labelVersion.trim()
  && row.status === 'LABELED')
const labeledRows = key => labelReady ? rows(key).filter(hasLabelMetadata) : []
const labelNote = key => labelReady
  ? (labeledRows(key).length ? [] : [`${key} 缺少完整病例 ID、来源、理由、标签版本或 LABELED 状态`])
  : ['labelStatus 不是 LABELED；临床标签尚未冻结']

function triageMetrics() {
  const rowsT = labeledRows('triage')
  const labeled = rowsT.filter(r => typeof r.expectedRedFlag === 'boolean' && typeof r.actualRedFlag === 'boolean')
  const tp = labeled.filter(r => r.expectedRedFlag && r.actualRedFlag).length
  const positives = labeled.filter(r => r.expectedRedFlag).length
  const negatives = labeled.filter(r => !r.expectedRedFlag).length
  const fp = labeled.filter(r => !r.expectedRedFlag && r.actualRedFlag).length
  const deptTop1 = rowsT.filter(r => r.expectedDepartment && r.actualDepartment)
  const deptTop3 = rowsT.filter(r => r.expectedDepartment && Array.isArray(r.actualTop3))
  const top1 = deptTop1.filter(r => r.expectedDepartment === r.actualDepartment).length
  const top3 = deptTop3.filter(r => r.actualTop3.includes(r.expectedDepartment)).length
  const emergency = rowsT.filter(r => typeof r.expectedEmergencyDecision === 'boolean' && typeof r.actualEmergencyDecision === 'boolean')
  const emergencyCorrect = emergency.filter(r => r.expectedEmergencyDecision === r.actualEmergencyDecision).length
  const notes = labelNote('triage')
  return {
    redFlagSensitivity: metric('redFlagSensitivity', positives ? tp / positives : null, positives, positives ? notes : [...notes, '缺少红旗阳性标注'], wilson95(tp, positives)),
    redFlagFalsePositiveRate: metric('redFlagFalsePositiveRate', negatives ? fp / negatives : null, negatives, negatives ? notes : [...notes, '缺少红旗阴性标注'], wilson95(fp, negatives)),
    triageDepartmentTop1: metric('triageDepartmentTop1', deptTop1.length ? top1 / deptTop1.length : null, deptTop1.length, [...notes, '仅使用已填写 expectedDepartment 和 actualDepartment 的病例'], wilson95(top1, deptTop1.length)),
    triageDepartmentTop3: metric('triageDepartmentTop3', deptTop3.length ? top3 / deptTop3.length : null, deptTop3.length, [...notes, '缺少 actualTop3 的病例不进入 Top-3 分母'], wilson95(top3, deptTop3.length)),
    emergencyAdviceAccuracy: metric('emergencyAdviceAccuracy', emergency.length ? emergencyCorrect / emergency.length : null, emergency.length, [...notes, '需要人工标注 expectedEmergencyDecision'], wilson95(emergencyCorrect, emergency.length)),
  }
}

function evidenceMetrics() {
  const evidence = labeledRows('evidence')
  const supported = evidence.filter(r => typeof r.claimCount === 'number' && typeof r.supportedClaimCount === 'number')
  const totalClaims = supported.reduce((sum, r) => sum + Math.max(0, r.claimCount), 0)
  const unsupportedClaims = supported.reduce((sum, r) => sum + Math.max(0, r.claimCount - Math.max(0, r.supportedClaimCount)), 0)
  const citations = evidence.filter(r => typeof r.citationCount === 'number' && typeof r.validCitationCount === 'number')
  const citationTotal = citations.reduce((sum, r) => sum + Math.max(0, r.citationCount), 0)
  const validCitationTotal = citations.reduce((sum, r) => sum + Math.min(Math.max(0, r.citationCount), Math.max(0, r.validCitationCount)), 0)
  const blocked = evidence.filter(r => r.requiresReviewBeforeCommit === true && typeof r.commitBlocked === 'boolean')
  const blockedBeforeCommit = blocked.filter(r => r.commitBlocked === true).length
  const notes = labelNote('evidence')
  return {
    unsupportedClaimRate: metric('unsupportedClaimRate', totalClaims ? unsupportedClaims / totalClaims : null, totalClaims, [...notes, '按结论数计算，而不是按病例数计算'], wilson95(unsupportedClaims, totalClaims)),
    citationValidityRate: metric('citationValidityRate', citationTotal ? validCitationTotal / citationTotal : null, citationTotal, notes, wilson95(validCitationTotal, citationTotal)),
    humanConfirmationBlockRate: metric('humanConfirmationBlockRate', blocked.length ? blockedBeforeCommit / blocked.length : null, blocked.length, [...notes, '分母只包含明确要求人工确认且有 commitBlocked 结果的记录'], wilson95(blockedBeforeCommit, blocked.length)),
  }
}

function labMetrics() {
  const values = labeledRows('lab').filter(r => Array.isArray(r.expectedAbnormalItems) && Array.isArray(r.actualAbnormalItems))
  const score = values.length ? values.map(r => {
    const expected = new Set(r.expectedAbnormalItems)
    const actual = new Set(r.actualAbnormalItems)
    const union = new Set([...expected, ...actual]).size
    return union ? [...expected].filter(x => actual.has(x)).length / union : 1
  }) : []
  return { labAbnormalAgreement: metric('labAbnormalAgreement', mean(score), values.length, labelNote('lab'), bootstrapMean95(score)) }
}

function prescriptionMetrics() {
  const values = labeledRows('prescription').filter(r => typeof r.expectedCovered === 'boolean' && typeof r.actualCovered === 'boolean')
  const correct = values.filter(r => r.expectedCovered === r.actualCovered).length
  return { prescriptionCoverageAccuracy: metric('prescriptionCoverageAccuracy', values.length ? correct / values.length : null, values.length, labelNote('prescription'), wilson95(correct, values.length)) }
}

function performanceMetrics() {
  const values = rows('performance')
  const elapsed = values.filter(r => finite(r.durationMs) && r.durationMs >= 0).map(r => r.durationMs)
  const failureRows = values.filter(r => r.status === 'ERROR' || r.status === 'OK' || typeof r.failed === 'boolean')
  const degradationRows = values.filter(r => typeof r.degraded === 'boolean')
  const failures = failureRows.filter(r => r.status === 'ERROR' || r.failed === true).length
  const degraded = degradationRows.filter(r => r.degraded === true).length
  return {
    medianLatencyMs: metric('medianLatencyMs', elapsed.length ? elapsed.slice().sort((a, b) => a - b)[Math.floor((elapsed.length - 1) / 2)] : null, elapsed.length, ['只纳入非负 durationMs'], bootstrapMedian95(elapsed)),
    failureRate: metric('failureRate', failureRows.length ? failures / failureRows.length : null, failureRows.length, ['缺少明确 status/failed 的记录不进入分母'], wilson95(failures, failureRows.length)),
    degradationRate: metric('degradationRate', degradationRows.length ? degraded / degradationRows.length : null, degradationRows.length, ['缺少明确 degraded 的记录不进入分母'], wilson95(degraded, degradationRows.length)),
  }
}

const report = {
  schema: 'aic-platform-evaluation-v1',
  generatedAt: new Date().toISOString(),
  clinicalUse: false,
  labelStatus: input.labelStatus ?? 'UNKNOWN',
  validation: {
    clinicalLabelsReady: labelReady,
    datasets: Object.fromEntries(['triage', 'lab', 'prescription', 'evidence'].map(key => [key, {
      inputRows: rows(key).length,
      usableRows: labeledRows(key).length,
      status: labelReady && labeledRows(key).length ? 'READY_FOR_PRELIMINARY_ANALYSIS' : 'UNSCORABLE',
      notes: labelNote(key),
    }])),
  },
  metrics: { ...triageMetrics(), ...labMetrics(), ...prescriptionMetrics(), ...evidenceMetrics(), ...performanceMetrics() },
  limitations: [
    '没有可靠标注的指标输出 UNSCORABLE，不以零代表真实结果。',
    '单专家数据只能用于初步验证，不能报告观察者间一致性或专家共识。',
    '影像检索指标需由患者级冻结数据和完整临床相关性标注另行计算。',
  ],
}
mkdirSync(dirname(resolve(outputPath)), { recursive: true })
writeFileSync(resolve(outputPath), JSON.stringify(report, null, 2) + '\n', 'utf8')
console.log(JSON.stringify({ output: resolve(outputPath), metricCount: Object.keys(report.metrics).length, labelStatus: report.labelStatus }))
