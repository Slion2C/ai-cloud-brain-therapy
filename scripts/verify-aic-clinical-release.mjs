// Strict clinical release gate.
//
// Unlike scripts/verify-aic-p0.mjs (the technical P0 gate, which may pass while
// every metric is UNSCORABLE), this gate MUST fail while clinical labels are
// missing, incomplete or unaudited. It is the only gate that authorizes a
// clinical claim. No invented reviewers, training-overlap proofs or template
// rows are accepted.
//
// Usage: node scripts/verify-aic-clinical-release.mjs
import { existsSync, readFileSync } from 'node:fs'
import { resolve } from 'node:path'

const root = resolve(process.cwd())
const failures = []
const fail = message => failures.push(message)

function readJson(relativePath) {
  const file = resolve(root, relativePath)
  if (!existsSync(file)) { fail(`${relativePath} 不存在`); return null }
  try { return JSON.parse(readFileSync(file, 'utf8')) }
  catch (error) { fail(`${relativePath} 不是有效 JSON：${error.message}`); return null }
}

const manifest = readJson('docs/evaluation/aic/case-manifest.json')
if (manifest) {
  if (!Array.isArray(manifest.cases) || manifest.cases.length === 0) {
    fail('case-manifest.json cases 为空；本临床门禁尚未加载可作临床声称的私有冻结清单，独立工程运行回执不能代替审核材料')
  }
  if (manifest.clinicalUse !== true) fail('case-manifest.json clinicalUse 必须为 true 才能作临床声称')
  const split = manifest.patientLevelSplit
  if (!split || split.status !== 'FROZEN') fail('case-manifest.json patientLevelSplit.status 必须为 FROZEN')
  if (!Number.isInteger(split?.overlapCount) || split.overlapCount !== 0) fail('case-manifest.json patientLevelSplit.overlapCount 必须为 0')
  if (!split?.checkedAt || !split?.checkerVersion) fail('case-manifest.json patientLevelSplit 必须记录 checkedAt 与 checkerVersion')
}

const labels = readJson('docs/evaluation/aic/clinical-labels.json')
if (labels) {
  const audit = labels.annotationAudit
  const raters = Array.isArray(audit?.raterIds) ? audit.raterIds.filter(value => typeof value === 'string' && value.trim()) : []
  if (raters.length < 2 || new Set(raters).size !== raters.length) fail('clinical-labels.json annotationAudit.raterIds 必须包含至少两名不同标注者')
  if (audit?.adjudicatorRequired !== true) fail('clinical-labels.json annotationAudit.adjudicatorRequired 必须为 true')
  if (audit?.adjudicationStatus !== 'COMPLETE') fail('clinical-labels.json annotationAudit.adjudicationStatus 必须为 COMPLETE')
  if (labels.trainingOverlap?.status !== 'VALIDATED' || labels.trainingOverlap?.overlapCount !== 0) fail('clinical-labels.json trainingOverlap 必须为 VALIDATED 且 overlapCount=0')
  const annotations = Array.isArray(labels.annotations) ? labels.annotations : []
  if (!annotations.length || annotations.some(row => row?.status !== 'LABELED')) fail('clinical-labels.json 必须包含至少一条且全部为 LABELED 的标注')
}

const imaging = readJson('docs/evaluation/aic/imaging-relevance-labels.json')
if (imaging) {
  const pairs = Array.isArray(imaging.pairs) ? imaging.pairs : []
  if (!pairs.length || pairs.some(pair => pair?.labelStatus !== 'ADJUDICATED')) fail('imaging-relevance-labels.json 所有候选对必须完成 ADJUDICATED')
}

const report = readJson('artifacts/aic-evaluation/platform-report.json')
if (report) {
  if (report.clinicalUse !== true) fail('platform-report.json clinicalUse 必须为 true')
  if (report.labelStatus !== 'LABELED') fail('platform-report.json labelStatus 必须为 LABELED')
  const metrics = report.metrics ?? {}
  const scored = Object.entries(metrics).filter(([, metric]) => metric?.status === 'SCORED')
  if (!scored.length) fail('platform-report.json 没有任何 SCORED 临床指标')
  const ablations = report.gateAblations
  if (ablations?.paired !== true) fail('platform-report.json gateAblations.paired 必须为 true（尚无可评分的临床配对对照；工程候选配对不等于审核标签完备）')
}

const result = { schema: 'aic-clinical-release-gate-v1', ok: failures.length === 0, failures }
console.log(JSON.stringify(result, null, 2))
if (failures.length) process.exitCode = 1
