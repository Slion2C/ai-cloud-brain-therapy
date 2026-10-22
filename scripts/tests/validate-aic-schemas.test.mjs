// Labels and provenance below are synthetic unit fixtures, never clinical evidence.
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
import { mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { checkClinicalLabels, checkClinicalMetricsInput } from '../validate-aic-schemas.mjs'

const root = fileURLToPath(new URL('../../', import.meta.url))
const metricsSchema = JSON.parse(readFileSync(join(root, 'docs/evaluation/aic/clinical-metrics-input.schema.json'), 'utf8'))
const pendingFixture = JSON.parse(readFileSync(join(root, 'docs/evaluation/aic/platform-evaluation-pending.json'), 'utf8'))

function labelsBundle(split, annotationSplit) {
  return {
    schema: 'aic-clinical-labels-v2',
    domain: 'triage',
    split,
    annotations: [{
      annotationId: 'synthetic-a1', caseId: 'synthetic-c1', subjectId: 'synthetic-s1', source: 'synthetic-unit-fixture', reason: 'synthetic-unit-test',
      labelVersion: 'synthetic-v1', status: 'LABELED', annotatedAt: '2026-01-01T00:00:00Z', split: annotationSplit,
      label: { expectedRedFlag: true },
    }],
  }
}

test('root array split rejects annotations outside the declared split set', () => {
  const errors = checkClinicalLabels(labelsBundle(['train', 'test'], 'development'))
  assert.ok(errors.some(message => message.includes('不在根 split 声明内')))
})

test('root array split accepts annotations within the declared split set', () => {
  const errors = checkClinicalLabels(labelsBundle(['train', 'test'], 'test'))
  assert.ok(!errors.some(message => message.includes('不在根 split 声明内')))
})

test('root string split rejects annotations in a different split', () => {
  const errors = checkClinicalLabels(labelsBundle('test', 'train'))
  assert.ok(errors.some(message => message.includes('不在根 split 声明内')))
})

function syntheticProvenance(overrides = {}) {
  return {
    predictionMode: 'SYNTHETIC_TEST', reviewMode: 'PENDING', dataAccessStatus: 'NOT_VERIFIED',
    modelRevision: null, frozenTestSetSha256: null, ...overrides,
  }
}

// REAL_MODEL fields in these fixtures exercise only contract rules. They are
// synthetic assertions and never authorize clinical scoring or human review.
function syntheticRealModel(overrides = {}) {
  return syntheticProvenance({
    predictionMode: 'REAL_MODEL', modelRevision: 'synthetic-unit-model-v1',
    frozenTestSetSha256: 'a'.repeat(64), ...overrides,
  })
}

function runContract({ mutateSchema, pending = pendingFixture, rawPending } = {}) {
  const dir = mkdtempSync(join(tmpdir(), 'aic-schema-unit-'))
  const writeJson = (path, value) => {
    const file = join(dir, path)
    mkdirSync(dirname(file), { recursive: true })
    writeFileSync(file, JSON.stringify(value))
  }
  try {
    writeJson('docs/evaluation/aic/case-manifest.json', {
      schema: 'aic-case-manifest-v2', status: 'TEMPLATE_PENDING_CLINICAL_LABELS', clinicalUse: false,
      patientLevelSplit: { strategy: 'subject_disjoint', splits: ['train', 'development', 'test'] }, cases: [],
    })
    writeJson('docs/evaluation/aic/clinical-labels.schema.json', JSON.parse(readFileSync(join(root, 'docs/evaluation/aic/clinical-labels.schema.json'), 'utf8')))
    for (const name of ['p0-run', 'p0-review', 'p0-imaging', 'p1-run', 'p1-child-run', 'p1-review', 'p1-reviewer-registry', 'p1-asset-audit', 'p1-preview-manifest', 'p1-asset-manifest', 'p1-ranking-export', 'p1-gpu-adapter-v2', 'p1-gpu-probe-v2']) {
      const path = `docs/evaluation/aic/${name}.schema.json`
      writeJson(path, JSON.parse(readFileSync(join(root, path), 'utf8')))
    }
    const schema = structuredClone(metricsSchema)
    mutateSchema?.(schema)
    writeJson('docs/evaluation/aic/clinical-metrics-input.schema.json', schema)
    writeJson('docs/evaluation/aic/platform-evaluation-pending.json', pending)
    if (rawPending !== undefined) writeFileSync(join(dir, 'docs/evaluation/aic/platform-evaluation-pending.json'), rawPending)
    writeJson('artifacts/aic-evaluation/platform-report.json', { schema: 'synthetic-unit-report' })
    writeJson('artifacts/aic-evaluation/checksums.json', { schema: 'synthetic-unit-checksums' })
    const execution = spawnSync(process.execPath, [join(root, 'scripts/validate-aic-schemas.mjs')], { cwd: dir, encoding: 'utf8' })
    assert.ifError(execution.error)
    assert.equal(execution.stderr, '')
    return { status: execution.status, result: JSON.parse(execution.stdout) }
  } finally {
    rmSync(dir, { recursive: true, force: true })
  }
}

test('extension contract accepts committed pending demo and synthetic legacy input', () => {
  assert.deepEqual(checkClinicalMetricsInput(pendingFixture), [])
  assert.deepEqual(checkClinicalMetricsInput({ labelStatus: 'PENDING', triage: [{}], lab: [{}], prescription: [{}] }), [])
  assert.deepEqual(checkClinicalMetricsInput({}), [])
})

test('synthetic provenance requires the three enums only when provided', () => {
  for (const field of ['predictionMode', 'reviewMode', 'dataAccessStatus']) {
    const evaluation = syntheticProvenance()
    delete evaluation[field]
    assert.ok(checkClinicalMetricsInput({ clinicalEvaluation: evaluation }).some(error => error.includes(`clinicalEvaluation.${field}`)))
    evaluation[field] = 'synthetic-invalid-enum'
    assert.ok(checkClinicalMetricsInput({ clinicalEvaluation: evaluation }).some(error => error.includes(`clinicalEvaluation.${field}`)))
  }
  for (const evaluation of [null, [], 'synthetic-invalid-object', true]) {
    assert.equal(checkClinicalMetricsInput({ clinicalEvaluation: evaluation }).length, 1)
  }
  assert.ok(checkClinicalMetricsInput({ clinicalEvaluation: { ...syntheticProvenance(), undeclared: true } }).length)
})

test('access contract supports project-owned data separately from external authorization and blocked states', () => {
  assert.deepEqual(metricsSchema.$defs.clinicalEvaluation.properties.dataAccessStatus.enum,
    ['VERIFIED', 'PROJECT_OWNED', 'NOT_VERIFIED', 'REJECTED'])
  for (const dataAccessStatus of ['VERIFIED', 'PROJECT_OWNED', 'NOT_VERIFIED', 'REJECTED']) {
    assert.deepEqual(checkClinicalMetricsInput({ clinicalEvaluation: syntheticRealModel({ dataAccessStatus }) }), [])
  }
  for (const dataAccessStatus of ['project_owned', 'OWNED', null, true]) {
    assert.ok(checkClinicalMetricsInput({ clinicalEvaluation: syntheticRealModel({ dataAccessStatus }) })
      .some(error => error.includes('clinicalEvaluation.dataAccessStatus')))
  }
  const accepted = runContract({ pending: { clinicalEvaluation: syntheticRealModel({ dataAccessStatus: 'PROJECT_OWNED' }) } })
  assert.equal(accepted.status, 0)
  const incomplete = runContract({ mutateSchema: schema => {
    schema.$defs.clinicalEvaluation.properties.dataAccessStatus.enum = ['VERIFIED', 'NOT_VERIFIED', 'REJECTED']
  } })
  assert.equal(incomplete.status, 1)
})

test('synthetic REAL_MODEL contract requires a nonblank revision and exact lowercase hash', () => {
  assert.deepEqual(checkClinicalMetricsInput({ clinicalEvaluation: syntheticRealModel() }), [])
  for (const field of ['modelRevision', 'frozenTestSetSha256']) {
    const evaluation = syntheticRealModel()
    delete evaluation[field]
    assert.ok(checkClinicalMetricsInput({ clinicalEvaluation: evaluation }).some(error => error.includes(`clinicalEvaluation.${field}`)))
  }
  for (const modelRevision of [null, '', ' \n\t', 1, false, {}]) {
    assert.ok(checkClinicalMetricsInput({ clinicalEvaluation: syntheticRealModel({ modelRevision }) }).some(error => error.includes('clinicalEvaluation.modelRevision')))
  }
  for (const frozenTestSetSha256 of [null, '', 'a'.repeat(63), 'a'.repeat(65), 'A'.repeat(64), 'g'.repeat(64), 'a'.repeat(64) + '\n', 1]) {
    assert.ok(checkClinicalMetricsInput({ clinicalEvaluation: syntheticRealModel({ frozenTestSetSha256 }) }).some(error => error.includes('clinicalEvaluation.frozenTestSetSha256')))
  }
})

test('synthetic non-real provenance allows absent or null optional revision and hash', () => {
  const evaluation = syntheticProvenance()
  assert.deepEqual(checkClinicalMetricsInput({ clinicalEvaluation: evaluation }), [])
  delete evaluation.modelRevision; delete evaluation.frozenTestSetSha256
  assert.deepEqual(checkClinicalMetricsInput({ clinicalEvaluation: evaluation }), [])
  assert.deepEqual(checkClinicalMetricsInput({ clinicalEvaluation: syntheticProvenance({ modelRevision: '', frozenTestSetSha256: 'b'.repeat(64) }) }), [])
  for (const modelRevision of [1, false, {}, []]) {
    assert.ok(checkClinicalMetricsInput({ clinicalEvaluation: syntheticProvenance({ modelRevision }) }).some(error => error.includes('clinicalEvaluation.modelRevision')))
  }
  for (const frozenTestSetSha256 of ['synthetic-invalid-hash', 'A'.repeat(64), 1, false, {}]) {
    assert.ok(checkClinicalMetricsInput({ clinicalEvaluation: syntheticProvenance({ frozenTestSetSha256 }) }).some(error => error.includes('clinicalEvaluation.frozenTestSetSha256')))
  }
})

test('synthetic missing prediction extensions are valid and do not assert scorability', () => {
  assert.deepEqual(checkClinicalMetricsInput({
    clinicalEvaluation: syntheticRealModel(),
    triage: [{ expectedEsi: 2, expectedRedFlag: true, expectedEmergencyDecision: true }],
    lab: [{ expectedCritical: true }], prescription: [{ expectedUnsafe: true }],
  }), [])
})

test('synthetic ESI fields reject null, strings, nonintegers and values outside 1 through 5', () => {
  for (const field of ['expectedEsi', 'actualEsi']) {
    for (const value of [null, '1', '5', 0, 6, 1.5, true, {}, [], NaN, Infinity]) {
      assert.ok(checkClinicalMetricsInput({ triage: [{ [field]: value }] }).some(error => error.includes(`triage[0].${field}`)))
    }
    for (const value of [1, 2, 3, 4, 5]) assert.deepEqual(checkClinicalMetricsInput({ triage: [{ [field]: value }] }), [])
  }
})

test('synthetic red flag, emergency, critical and unsafe fields require strict booleans', () => {
  const fieldsByDomain = {
    triage: ['expectedRedFlag', 'actualRedFlag', 'expectedEmergencyDecision', 'actualEmergencyDecision'],
    lab: ['expectedCritical', 'actualCritical'], prescription: ['expectedUnsafe', 'actualUnsafe'],
  }
  for (const [domain, fields] of Object.entries(fieldsByDomain)) for (const field of fields) {
    for (const value of [null, 0, 1, 'true', 'false', {}, []]) {
      assert.ok(checkClinicalMetricsInput({ [domain]: [{ [field]: value }] }).some(error => error.includes(`${domain}[0].${field}`)))
    }
    for (const value of [true, false]) assert.deepEqual(checkClinicalMetricsInput({ [domain]: [{ [field]: value }] }), [])
  }
})

test('synthetic prediction metadata permits failure states but rejects malformed types', () => {
  for (const domain of ['triage', 'lab', 'prescription']) {
    for (const predictionStatus of ['OK', 'ERROR', 'FAILED', 'NOT_RUN', 'DEMO_ONLY']) {
      assert.deepEqual(checkClinicalMetricsInput({ [domain]: [{ predictionStatus, modelCalled: false }] }), [])
    }
    for (const predictionStatus of [null, 'synthetic-invalid-status', true, 1, {}]) {
      assert.ok(checkClinicalMetricsInput({ [domain]: [{ predictionStatus }] }).some(error => error.includes(`${domain}[0].predictionStatus`)))
    }
    for (const modelCalled of [null, 0, 1, 'true', {}, []]) {
      assert.ok(checkClinicalMetricsInput({ [domain]: [{ modelCalled }] }).some(error => error.includes(`${domain}[0].modelCalled`)))
    }
    assert.deepEqual(checkClinicalMetricsInput({ [domain]: [{ predictionStatus: 'OK', modelCalled: true }] }), [])
  }
})

test('synthetic extension arrays and their rows require the declared containers', () => {
  for (const domain of ['triage', 'lab', 'prescription']) {
    for (const rows of [null, {}, true, 'synthetic-invalid-array']) {
      assert.ok(checkClinicalMetricsInput({ [domain]: rows }).some(error => error.includes(`${domain} 必须是数组`)))
    }
    for (const row of [null, [], 'synthetic-invalid-row', 1, false]) {
      assert.ok(checkClinicalMetricsInput({ [domain]: [{}, row] }).some(error => error.includes(`${domain}[1] 必须是对象`)))
    }
  }
  for (const input of [null, [], false, 'synthetic-invalid-root']) assert.equal(checkClinicalMetricsInput(input).length, 1)
  assert.ok(checkClinicalMetricsInput({ schema: 'synthetic-invalid-version' }).some(error => error.includes('schema')))
})

test('synthetic diagnostics contain fixed paths and indexes without caller data', () => {
  const privateValue = 'synthetic-private-token-do-not-emit'
  const errors = checkClinicalMetricsInput({
    schema: privateValue,
    clinicalEvaluation: syntheticRealModel({ reviewMode: privateValue, modelRevision: { privateValue }, frozenTestSetSha256: privateValue, [privateValue]: true }),
    triage: [{}, { expectedEsi: privateValue, actualRedFlag: privateValue, predictionStatus: privateValue, modelCalled: privateValue }],
    lab: [{ expectedCritical: privateValue }], prescription: [{ actualUnsafe: privateValue }],
  })
  assert.ok(errors.length >= 10)
  assert.ok(errors.some(error => error.includes('triage[1].expectedEsi')))
  assert.ok(errors.every(error => error.startsWith('clinical-metrics-input.json ')))
  assert.ok(!JSON.stringify(errors).includes(privateValue))
})

test('main dependency-free contract gate validates the pending fixture with missing clinical labels allowed', () => {
  const { status, result } = runContract()
  assert.equal(status, 0)
  assert.equal(result.ok, true)
  assert.equal(result.clinicalLabelsStatus, 'MISSING_UNSCORABLE')
  assert.deepEqual(result.failures, [])
})

test('main dependency-free contract gate rejects structural enum, bound and provenance drift', () => {
  const mutations = [
    schema => { schema.properties.schema.const = 'synthetic-invalid-version' },
    schema => { schema.$defs.clinicalEvaluation.properties.predictionMode.enum.pop() },
    schema => { schema.$defs.triageRow.properties.expectedEsi.minimum = 0 },
    schema => { schema.$defs.triageRow.properties.actualEsi.maximum = 6 },
    schema => { schema.$defs.labRow.properties.actualCritical.type = 'number' },
    schema => { schema.$defs.prescriptionRow.properties.expectedUnsafe.type = 'number' },
    schema => { schema.$defs.predictionMetadata.properties.predictionStatus.enum.pop() },
    schema => { schema.$defs.predictionMetadata.properties.modelCalled.type = 'number' },
    schema => { schema.$defs.clinicalEvaluation.allOf[0].then.required = ['modelRevision'] },
    schema => { schema.$defs.clinicalEvaluation.allOf[0].then.properties.modelRevision.pattern = '.*' },
    schema => { schema.$defs.clinicalEvaluation.properties.frozenTestSetSha256.anyOf[0].pattern = '.*' },
    schema => { delete schema.$defs.clinicalEvaluation.properties.frozenTestSetSha256.anyOf[0].minLength },
    schema => { schema.$defs.clinicalEvaluation.properties.frozenTestSetSha256.anyOf[0].maxLength = 63 },
    schema => { delete schema.$defs.clinicalEvaluation.allOf[0].then.properties.frozenTestSetSha256.minLength },
    schema => { schema.$defs.clinicalEvaluation.allOf[0].then.properties.frozenTestSetSha256.maxLength = 65 },
    schema => { schema.$defs.triageRow.required = ['actualEsi'] },
    schema => { schema.required = 'synthetic-malformed-required' },
  ]
  for (const mutateSchema of mutations) {
    const { status, result } = runContract({ mutateSchema })
    assert.equal(status, 1)
    assert.equal(result.ok, false)
    assert.ok(result.failures.some(error => error.startsWith('clinical-metrics-input.schema.json ')))
  }
})

test('main dependency-free contract gate checks pending values and protects parse diagnostics', () => {
  for (const pending of [null, { triage: [null] }, { clinicalEvaluation: { predictionMode: 'REAL_MODEL' } }]) {
    const { status, result } = runContract({ pending })
    assert.equal(status, 1)
    assert.ok(result.failures.some(error => error.startsWith('clinical-metrics-input.json ')))
  }
  const privateValue = 'synthetic-private-token-do-not-emit'
  const { status, result } = runContract({ rawPending: `{"clinicalEvaluation":"${privateValue}",INVALID}` })
  assert.equal(status, 1)
  assert.ok(result.failures.some(error => error === 'docs/evaluation/aic/platform-evaluation-pending.json 不是有效 JSON'))
  assert.ok(!JSON.stringify(result).includes(privateValue))
})
