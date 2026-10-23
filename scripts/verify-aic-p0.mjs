// Static AIC P0 gate. It deliberately reads only tracked source and public
// evaluation metadata; patient exports, model weights and deployment .env
// files are never required in CI.
// Usage: node scripts/verify-aic-p0.mjs
import { execFileSync } from 'node:child_process'
import { existsSync, readFileSync } from 'node:fs'
import { resolve } from 'node:path'

const root = resolve(process.cwd())
const failures = []
const warnings = []
const fail = message => failures.push(message)
const warn = message => warnings.push(message)

function readJson(relativePath) {
  const file = resolve(root, relativePath)
  if (!existsSync(file)) {
    fail(`${relativePath} 不存在`)
    return null
  }
  try { return JSON.parse(readFileSync(file, 'utf8')) }
  catch (error) { fail(`${relativePath} 不是有效 JSON：${error.message}`); return null }
}

function checkClinicalSchema() {
  const schema = readJson('docs/evaluation/aic/clinical-labels.schema.json')
  if (!schema) return
  const required = new Set(schema.required || [])
  for (const field of ['schema', 'labelVersion', 'domain', 'split', 'expert', 'annotationAudit', 'annotations', 'repeatAnnotations', 'splitAudit', 'trainingOverlap']) {
    if (!required.has(field)) fail(`临床标签 schema 缺少顶层必填字段：${field}`)
  }
  const auditRequired = new Set(schema.properties?.annotationAudit?.required || [])
  for (const field of ['raterIds', 'adjudicatorRequired', 'adjudicationStatus']) {
    if (!auditRequired.has(field)) fail(`临床标签 schema 缺少双人标注审计字段：${field}`)
  }
  if (schema.properties?.annotationAudit?.properties?.raterIds?.minItems < 2) fail('annotationAudit.raterIds 至少需要两名标注者')
  const overlapRequired = new Set(schema.properties?.trainingOverlap?.required || schema.$defs?.trainingOverlap?.required || [])
  for (const field of ['status', 'overlapCount', 'checkedAt', 'method']) {
    if (!overlapRequired.has(field)) fail(`临床标签 schema 缺少训练重叠审计字段：${field}`)
  }
  const annotationRequired = new Set(schema.$defs?.annotation?.required || [])
  for (const field of ['annotationId', 'caseId', 'subjectId', 'source', 'reason', 'labelVersion', 'status', 'annotatedAt', 'split']) {
    if (!annotationRequired.has(field)) fail(`临床标签 schema 缺少标注追溯字段：${field}`)
  }
  if (schema.properties?.schema?.const !== 'aic-clinical-labels-v2') {
    fail('临床标签 schema 版本必须为 aic-clinical-labels-v2')
  }
}

function checkManifest() {
  const manifest = readJson('docs/evaluation/aic/case-manifest.json')
  if (!manifest) return
  const cases = Array.isArray(manifest.cases) ? manifest.cases : []
  const pending = String(manifest.status || '').includes('PENDING')
  if (!cases.length) {
    if (!pending || manifest.clinicalUse === true) {
      fail('评测清单为空时必须保持 PENDING 状态且 clinicalUse=false')
    }
    warn('评测清单仍为空；临床指标应保持 UNSCORABLE，不得用模板数据补齐')
    return
  }
  const subjects = new Map()
  const ids = new Set()
  for (const [index, item] of cases.entries()) {
    for (const field of ['caseId', 'subjectId', 'labelVersion', 'source', 'reason', 'annotatedAt', 'status', 'split']) {
      if (typeof item?.[field] !== 'string' || !item[field].trim()) fail(`cases[${index}] 缺少 ${field}`)
    }
    if (ids.has(item.caseId)) fail(`cases[${index}] caseId 重复：${item.caseId}`)
    ids.add(item.caseId)
    const previous = subjects.get(item.subjectId)
    if (previous && previous !== item.split) fail(`患者跨 split：${item.subjectId}`)
    subjects.set(item.subjectId, item.split)
    if (!['train', 'development', 'test'].includes(item.split)) fail(`cases[${index}] split 无效`)
    if (!['PENDING', 'LABELED', 'DISPUTED'].includes(item.status)) fail(`cases[${index}] status 无效`)
  }
  if (pending) warn('评测清单有条目但仍标记 PENDING；临床指标继续保持 UNSCORABLE')
}

function checkInternalAuthSample() {
  const file = resolve(root, 'deploy/.env.aic-evaluation.example')
  if (!existsSync(file)) {
    fail('缺少 deploy/.env.aic-evaluation.example，评测环境无法明确开启内部鉴权')
    return
  }
  const text = readFileSync(file, 'utf8')
  for (const name of ['INTERNAL_AUTH_ENABLED', 'INTERNAL_SERVICE_AUTH_ENABLED']) {
    if (!new RegExp(`^${name}=true$`, 'mi').test(text)) fail(`${name} 必须在 AIC 评测环境示例中为 true`)
  }
  if (/\b(?:sk-|AKIA|LTAI)[A-Za-z0-9_-]{12,}/.test(text)) fail('评测环境示例包含疑似密钥')
}

function trackedFiles() {
  try {
    return execFileSync('git', ['ls-files', '-z'], { cwd: root, encoding: 'utf8' })
      .split('\0').filter(Boolean)
  } catch (error) {
    warn(`无法读取 git 索引，跳过密钥扫描：${error.message}`)
    return []
  }
}

function checkSecrets() {
  // The scan is intentionally conservative and only matches provider key
  // prefixes or non-placeholder values assigned to secret-looking variables.
  const keyPattern = /\b(?:sk-[A-Za-z0-9_-]{20,}|AKIA[0-9A-Z]{16}|LTAI[A-Za-z0-9]{16,})\b/
  const assignment = /(?:API_KEY|ACCESS_KEY_SECRET|SECRET_KEY|JWT_SECRET|INTERNAL_SERVICE_SECRET|INTERNAL_AUTH_SECRET)\s*[:=]\s*([^\s#'"`]+)/gi
  for (const relativePath of trackedFiles()) {
    if (/\.env(?:\.[^/]*)?\.example$|\.lock$|(^|\/)(target|node_modules|dist)(\/|$)/i.test(relativePath)) continue
    const file = resolve(root, relativePath)
    let text
    try { text = readFileSync(file, 'utf8') } catch { continue }
    // Unit tests intentionally use values such as sk-test-*; those are not
    // provider credentials and should remain testable without weakening the
    // scan for real-looking keys.
    const keyHit = text.match(keyPattern)?.[0]
    if (keyHit && !/^sk-(?:test|embed|demo|example)-/i.test(keyHit)) fail(`疑似真实密钥出现在 ${relativePath}`)
    for (const match of text.matchAll(assignment)) {
      const value = match[1]
      if (!value || /^(?:$|your[-_]|replace[-_]|change[-_]|placeholder|<|\$\{|none$)/i.test(value)
          || /(?:cloudbrain-demo|please-change|test|sample|example|default)/i.test(value)) continue
      if (value.length >= 16) fail(`疑似未脱敏密钥配置出现在 ${relativePath}`)
    }
  }
}

checkClinicalSchema()
checkManifest()
checkInternalAuthSample()
checkSecrets()

const result = { schema: 'aic-p0-static-gate-v1', ok: failures.length === 0, failures, warnings }
console.log(JSON.stringify(result, null, 2))
if (failures.length) process.exitCode = 1
