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

const CLINICAL_ENUMS = {
  predictionMode: ['REAL_MODEL', 'LOCAL_CPU_DEMO', 'CPU_DEMO', 'DEMO_ONLY', 'AI_SIMULATED', 'SYNTHETIC_TEST', 'UNKNOWN'],
  reviewMode: ['HUMAN_REVIEWED', 'SOURCE_EXPERT_LABELS', 'AI_SIMULATED', 'PENDING', 'UNKNOWN'],
  dataAccessStatus: ['VERIFIED', 'PROJECT_OWNED', 'NOT_VERIFIED', 'REJECTED'],
}
const PREDICTION_STATUSES = ['OK', 'ERROR', 'FAILED', 'NOT_RUN', 'DEMO_ONLY']
const CLINICAL_BOOLEAN_FIELDS = {
  triage: ['expectedRedFlag', 'actualRedFlag', 'expectedEmergencyDecision', 'actualEmergencyDecision'],
  lab: ['expectedCritical', 'actualCritical'],
  prescription: ['expectedUnsafe', 'actualUnsafe'],
}
const SHA256_PATTERN = '^[a-f0-9]{64}$'
const isObject = value => value !== null && typeof value === 'object' && !Array.isArray(value)
const owns = (value, field) => Object.prototype.hasOwnProperty.call(value, field)
const isSha256 = value => typeof value === 'string' && value.length === 64 && /^[a-f0-9]{64}$/.test(value)
const sameValues = (actual, expected) => Array.isArray(actual) && actual.length === expected.length && expected.every(value => actual.includes(value))
const optionalFields = (definition, fields) => definition?.required === undefined ||
  (Array.isArray(definition.required) && definition.required.every(field => !fields.includes(field)))

function readJson(relativePath) {
  const file = resolve(root, relativePath)
  if (!existsSync(file)) { fail(`${relativePath} 不存在`); return null }
  try { return JSON.parse(readFileSync(file, 'utf8')) }
  catch { fail(`${relativePath} 不是有效 JSON`); return null }
}

function readOptionalJson(relativePath) {
  const file = resolve(root, relativePath)
  if (!existsSync(file)) { warn(`${relativePath} 不存在；临床指标保持 UNSCORABLE`); return null }
  try { return JSON.parse(readFileSync(file, 'utf8')) }
  catch { fail(`${relativePath} 不是有效 JSON`); return null }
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

function checkClinicalMetricsSchema(schema) {
  const prefix = 'clinical-metrics-input.schema.json'
  const check = (valid, path) => { if (!valid) fail(`${prefix} ${path} 合约无效`) }
  if (!isObject(schema)) { check(false, 'root'); return }
  check(schema?.type === 'object', 'type')
  check(schema?.properties?.schema?.const === 'aic-platform-evaluation-v3', 'properties.schema.const')
  check(optionalFields(schema, ['clinicalEvaluation', 'triage', 'lab', 'prescription']), 'required')
  check(schema?.properties?.clinicalEvaluation?.$ref === '#/$defs/clinicalEvaluation', 'properties.clinicalEvaluation.$ref')
  const evaluation = schema?.$defs?.clinicalEvaluation
  check(evaluation?.type === 'object', '$defs.clinicalEvaluation.type')
  check(evaluation?.additionalProperties === false, '$defs.clinicalEvaluation.additionalProperties')
  check(sameValues(evaluation?.required, Object.keys(CLINICAL_ENUMS)), '$defs.clinicalEvaluation.required')
  for (const [field, values] of Object.entries(CLINICAL_ENUMS)) {
    check(sameValues(evaluation?.properties?.[field]?.enum, values), `$defs.clinicalEvaluation.properties.${field}.enum`)
  }
  check(sameValues(evaluation?.properties?.modelRevision?.type, ['string', 'null']), '$defs.clinicalEvaluation.properties.modelRevision.type')
  const hashVariants = evaluation?.properties?.frozenTestSetSha256?.anyOf
  check(Array.isArray(hashVariants) && hashVariants.length === 2 &&
    hashVariants.some(item => item?.type === 'string' && item.minLength === 64 && item.maxLength === 64 && item.pattern === SHA256_PATTERN) &&
    hashVariants.some(item => item?.type === 'null'), '$defs.clinicalEvaluation.properties.frozenTestSetSha256.anyOf')
  const realModel = Array.isArray(evaluation?.allOf) && evaluation.allOf.length === 1 ? evaluation.allOf[0] : null
  check(realModel?.if?.properties?.predictionMode?.const === 'REAL_MODEL' &&
    sameValues(realModel?.if?.required, ['predictionMode']), '$defs.clinicalEvaluation.allOf.if')
  check(sameValues(realModel?.then?.required, ['modelRevision', 'frozenTestSetSha256']), '$defs.clinicalEvaluation.allOf.then.required')
  check(realModel?.then?.properties?.modelRevision?.type === 'string' &&
    realModel.then.properties.modelRevision.pattern === '\\S', '$defs.clinicalEvaluation.allOf.then.properties.modelRevision')
  check(realModel?.then?.properties?.frozenTestSetSha256?.type === 'string' &&
    realModel.then.properties.frozenTestSetSha256.minLength === 64 &&
    realModel.then.properties.frozenTestSetSha256.maxLength === 64 &&
    realModel.then.properties.frozenTestSetSha256.pattern === SHA256_PATTERN, '$defs.clinicalEvaluation.allOf.then.properties.frozenTestSetSha256')
  const metadata = schema?.$defs?.predictionMetadata
  check(metadata?.type === 'object', '$defs.predictionMetadata.type')
  check(sameValues(metadata?.properties?.predictionStatus?.enum, PREDICTION_STATUSES), '$defs.predictionMetadata.properties.predictionStatus.enum')
  check(metadata?.properties?.modelCalled?.type === 'boolean', '$defs.predictionMetadata.properties.modelCalled.type')
  check(optionalFields(metadata, ['predictionStatus', 'modelCalled']), '$defs.predictionMetadata.required')
  for (const [domain, fields] of Object.entries(CLINICAL_BOOLEAN_FIELDS)) {
    const row = schema?.$defs?.[`${domain}Row`]
    check(schema?.properties?.[domain]?.type === 'array' &&
      schema.properties[domain].items?.$ref === `#/$defs/${domain}Row`, `properties.${domain}`)
    check(row?.type === 'object', `$defs.${domain}Row.type`)
    check(Array.isArray(row?.allOf) && row.allOf.some(item => item?.$ref === '#/$defs/predictionMetadata'), `$defs.${domain}Row.allOf`)
    const extensionFields = domain === 'triage' ? [...fields, 'expectedEsi', 'actualEsi'] : fields
    check(optionalFields(row, extensionFields), `$defs.${domain}Row.required`)
    for (const field of fields) check(row?.properties?.[field]?.type === 'boolean', `$defs.${domain}Row.properties.${field}.type`)
    if (domain === 'triage') for (const field of ['expectedEsi', 'actualEsi']) {
      const definition = row?.properties?.[field]
      check(definition?.type === 'integer' && definition.minimum === 1 && definition.maximum === 5, `$defs.triageRow.properties.${field}`)
    }
  }
}

// This validates optional input extensions, not evidence readiness or scoring.
// Missing predictions remain valid inputs and are UNSCORABLE in the evaluator.
// Diagnostics contain only fixed field paths and row indexes, never raw values.
export function checkClinicalMetricsInput(input) {
  const errors = []
  const push = (path, reason) => errors.push(`clinical-metrics-input.json ${path} ${reason}`)
  if (!isObject(input)) { push('root', '必须是对象'); return errors }
  if (owns(input, 'schema') && input.schema !== 'aic-platform-evaluation-v3') push('schema', '版本无效')
  if (owns(input, 'clinicalEvaluation')) {
    const evaluation = input.clinicalEvaluation
    if (!isObject(evaluation)) push('clinicalEvaluation', '必须是对象')
    else {
      for (const [field, values] of Object.entries(CLINICAL_ENUMS)) {
        if (!owns(evaluation, field) || !values.includes(evaluation[field])) push(`clinicalEvaluation.${field}`, '必填枚举无效')
      }
      const allowed = [...Object.keys(CLINICAL_ENUMS), 'modelRevision', 'frozenTestSetSha256']
      if (Object.keys(evaluation).some(field => !allowed.includes(field))) push('clinicalEvaluation', '不允许未声明字段')
      if (evaluation.predictionMode === 'REAL_MODEL') {
        if (typeof evaluation.modelRevision !== 'string' || !evaluation.modelRevision.trim()) push('clinicalEvaluation.modelRevision', '必须是非空字符串')
        if (!isSha256(evaluation.frozenTestSetSha256)) push('clinicalEvaluation.frozenTestSetSha256', '必须是小写十六进制 SHA256')
      } else {
        if (owns(evaluation, 'modelRevision') && evaluation.modelRevision !== null && typeof evaluation.modelRevision !== 'string') push('clinicalEvaluation.modelRevision', '必须是字符串或 null')
        if (owns(evaluation, 'frozenTestSetSha256') && evaluation.frozenTestSetSha256 !== null && !isSha256(evaluation.frozenTestSetSha256)) push('clinicalEvaluation.frozenTestSetSha256', '必须是小写十六进制 SHA256 或 null')
      }
    }
  }
  for (const [domain, booleanFields] of Object.entries(CLINICAL_BOOLEAN_FIELDS)) {
    if (!owns(input, domain)) continue
    if (!Array.isArray(input[domain])) { push(domain, '必须是数组'); continue }
    for (const [index, row] of input[domain].entries()) {
      const path = `${domain}[${index}]`
      if (!isObject(row)) { push(path, '必须是对象'); continue }
      if (domain === 'triage') for (const field of ['expectedEsi', 'actualEsi']) {
        if (owns(row, field) && (!Number.isInteger(row[field]) || row[field] < 1 || row[field] > 5)) push(`${path}.${field}`, '必须是 1 到 5 的数值整数')
      }
      for (const field of [...booleanFields, 'modelCalled']) {
        if (owns(row, field) && typeof row[field] !== 'boolean') push(`${path}.${field}`, '必须是布尔值')
      }
      if (owns(row, 'predictionStatus') && !PREDICTION_STATUSES.includes(row.predictionStatus)) push(`${path}.predictionStatus`, '枚举无效')
    }
  }
  return errors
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
  const metricsSchema = readJson('docs/evaluation/aic/clinical-metrics-input.schema.json')
  checkClinicalMetricsSchema(metricsSchema)
  for (const name of ['p0-run', 'p0-review', 'p0-imaging', 'p1-run', 'p1-child-run', 'p1-review', 'p1-reviewer-registry', 'p1-asset-audit', 'p1-preview-manifest', 'p1-asset-manifest', 'p1-ranking-export', 'p1-gpu-adapter-v2', 'p1-gpu-probe-v2']) {
    const contract = readJson(`docs/evaluation/aic/${name}.schema.json`)
    if (contract?.$schema !== 'https://json-schema.org/draft/2020-12/schema') fail(`${name}: missing schema dialect`)
    if (!contract?.$id || (!contract.required && !contract.oneOf)) fail(`${name}: missing versioned contract`)
  }
  const pendingEvaluation = readJson('docs/evaluation/aic/platform-evaluation-pending.json')
  failures.push(...checkClinicalMetricsInput(pendingEvaluation))
  const labels = readOptionalJson('docs/evaluation/aic/clinical-labels.json')
  const clinicalLabelsStatus = labels ? 'PRESENT' : 'MISSING_UNSCORABLE'
  if (labels) failures.push(...checkClinicalLabels(labels))
  readJson('artifacts/aic-evaluation/platform-report.json')
  readJson('artifacts/aic-evaluation/checksums.json')

  const result = { schema: 'aic-schema-validation-v1', ok: failures.length === 0, clinicalLabelsStatus, failures, warnings }
  console.log(JSON.stringify(result, null, 2))
  if (failures.length) process.exitCode = 1
}
