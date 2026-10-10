// Validate the committed AIC JSON contracts.
//
// Dependency-free schema-contract checks (JSON syntax + the structural rules
// required by docs/evaluation/aic/*). It complements the traceability gate in
// scripts/verify-aic-p0.mjs and reuses the same field expectations as
// services/lesion-imaging/scripts/validate_review_labels.py.
//
// clinical-labels.json is OPTIONAL for the technical CI gate: when it is absent
// this script records a warning and a MISSING_UNSCORABLE status instead of a
// failure, so the provider-neutral runner still passes. The strict gate that
// MUST fail while labels are missing is scripts/verify-aic-clinical-release.mjs.
//
// Domain-specific label bundles may span multiple patient splits in one file
// via an array root split; every annotation/repeat split must belong to the
// declared root split set (single string or array).
//
// Usage: node scripts/validate-aic-schemas.mjs
import { existsSync, readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { pathToFileURL } from 'node:url'

const root = resolve(process.cwd())
const failures = []
const warnings = []
const fail = message => failures.push(message)
const warn = message => warnings.push(message)

function readJson(relativePath) {
  const file = resolve(root, relativePath)
  if (!existsSync(file)) { fail(`${relativePath} 不存在`); return null }
  try { return JSON.parse(readFileSync(file, 'utf8')) }
  catch (error) { fail(`${relativePath} 不是有效 JSON：${error.message}`); return null }
}

function readOptionalJson(relativePath) {
  const file = resolve(root, relativePath)
  if (!existsSync(file)) { warn(`${relativePath} 不存在；临床指标保持 UNSCORABLE`); return null }
  try { return JSON.parse(readFileSync(file, 'utf8')) }
  catch (error) { fail(`${relativePath} 不是有效 JSON：${error.message}`); return null }
}

function checkManifest(manifest) {
  if (manifest.schema !== 'aic-case-manifest-v2') fail('case-manifest.json schema 必须为 aic-case-manifest-v2')
  if (!['TEMPLATE_PENDING_CLINICAL_LABELS', 'LABELED', 'FROZEN'].includes(manifest.status)) fail('case-manifest.json status 无效')
  if (typeof manifest.clinicalUse !== 'boolean') fail('case-manifest.json clinicalUse 必须是布尔值')
  const split = manifest.patientLevelSplit
  if (!split || split.strategy !== 'subject_disjoint') fail('case-manifest.json patientLevelSplit.strategy 必须为 subject_disjoint')
  if (!Array.isArray(split?.splits) || !['train', 'development', 'test'].every(s => split.splits.includes(s))) fail('case-manifest.json patientLevelSplit.splits 必须包含 train/development/test')
  if (!Array.isArray(manifest.cases)) fail('case-manifest.json cases 必须是数组')
  for (const [index, item] of (manifest.cases ?? []).entries()) {
    for (const field of ['caseId', 'subjectId', 'labelVersion', 'source', 'reason', 'annotatedAt', 'status', 'split']) {
      if (typeof item?.[field] !== 'string' || !item[field].trim()) fail(`case-manifest.json cases[${index}] 缺少 ${field}`)
    }
    if (!['train', 'development', 'test'].includes(item?.split)) fail(`case-manifest.json cases[${index}].split 无效`)
  }
}

function checkClinicalSchema(schema) {
  if (schema?.properties?.schema?.const !== 'aic-clinical-labels-v2') fail('clinical-labels.schema.json schema 版本必须为 aic-clinical-labels-v2')
  const required = new Set(schema?.required ?? [])
  for (const field of ['schema', 'labelVersion', 'domain', 'split', 'expert', 'annotationAudit', 'annotations', 'repeatAnnotations', 'splitAudit', 'trainingOverlap']) {
    if (!required.has(field)) fail(`clinical-labels.schema.json 缺少顶层必填字段：${field}`)
  }
  const annotationRequired = new Set(schema?.$defs?.annotation?.required ?? [])
  for (const field of ['annotationId', 'caseId', 'subjectId', 'source', 'reason', 'labelVersion', 'status', 'annotatedAt', 'split']) {
    if (!annotationRequired.has(field)) fail(`clinical-labels.schema.json annotation 缺少必填字段：${field}`)
  }
}

export function checkClinicalLabels(labels) {
  const errors = []
  const push = message => errors.push(message)
  if (labels?.schema !== 'aic-clinical-labels-v2') push('clinical-labels.json schema 必须为 aic-clinical-labels-v2')
  if (!['triage', 'lab', 'prescription', 'imaging', 'evidence'].includes(labels?.domain)) push('clinical-labels.json domain 无效')

  const validSplits = ['train', 'development', 'test']
  const rootSplits = Array.isArray(labels?.split) ? labels.split : (labels?.split ? [labels.split] : [])
  if (!rootSplits.length) push('clinical-labels.json split 必须是字符串或字符串数组')
  else if (rootSplits.some(split => !validSplits.includes(split))) push('clinical-labels.json split 含无效值')

  const annotations = Array.isArray(labels?.annotations) ? labels.annotations : []
  if (!annotations.length) push('clinical-labels.json annotations 不能为空')
  const subjects = new Set()
  for (const [index, item] of annotations.entries()) {
    for (const field of ['annotationId', 'caseId', 'subjectId', 'source', 'reason', 'labelVersion', 'annotatedAt', 'split']) {
      if (typeof item?.[field] !== 'string' || !item[field].trim()) push(`clinical-labels.json annotations[${index}] 缺少 ${field}`)
    }
    if (item?.split && !rootSplits.includes(item.split)) push(`clinical-labels.json annotations[${index}].split 不在根 split 声明内`)
    if (item?.status === 'LABELED' && (typeof item?.label !== 'object' || item?.label === null || !Object.keys(item.label).length)) push(`clinical-labels.json annotations[${index}] LABELED 必须有非空 label`)
    if (subjects.has(item?.subjectId)) push(`clinical-labels.json annotations[${index}] subjectId 重复`)
    if (item?.subjectId) subjects.add(item.subjectId)
  }
  return errors
}

const isMain = process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href
if (isMain) {
  const manifest = readJson('docs/evaluation/aic/case-manifest.json')
  if (manifest) checkManifest(manifest)
  const schema = readJson('docs/evaluation/aic/clinical-labels.schema.json')
  if (schema) checkClinicalSchema(schema)
  const labels = readOptionalJson('docs/evaluation/aic/clinical-labels.json')
  const clinicalLabelsStatus = labels ? 'PRESENT' : 'MISSING_UNSCORABLE'
  if (labels) failures.push(...checkClinicalLabels(labels))
  readJson('artifacts/aic-evaluation/platform-report.json')
  readJson('artifacts/aic-evaluation/checksums.json')

  const result = { schema: 'aic-schema-validation-v1', ok: failures.length === 0, clinicalLabelsStatus, failures, warnings }
  console.log(JSON.stringify(result, null, 2))
  if (failures.length) process.exitCode = 1
}
