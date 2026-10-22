// Every case, patient, provenance value and label in this file is SYNTHETIC
// UNIT-TEST DATA, never a human annotation or clinical effectiveness result.
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { execFileSync, spawnSync } from 'node:child_process'
import { mkdtempSync, writeFileSync, readFileSync, rmSync, existsSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { clinicalMetricReadiness, evaluateEsiMetrics, evaluateBinaryMetrics } from '../lib/aic-clinical-metrics.mjs'

const root = fileURLToPath(new URL('../../', import.meta.url))
const script = join(root, 'scripts', 'evaluate-aic-platform.mjs')
const ALL_NEW_METRICS = [
  'esiExactAccuracy', 'esiMeanAbsoluteError', 'esiQuadraticWeightedKappa',
  'esiUndertriageRate', 'esiOvertriageRate', 'esiSevereUndertriageRate', 'esiCriticalSensitivity',
  'redFlagSpecificity', 'redFlagPrecision', 'redFlagF1',
  'emergencyAdviceSensitivity', 'emergencyAdviceSpecificity',
  ...['labCritical', 'prescriptionUnsafe'].flatMap(prefix => ['Sensitivity', 'Specificity', 'Precision', 'F1', 'MissRate'].map(stat => prefix + stat)),
]
const ready = { ready: true }
const provenance = () => ({
  predictionMode: 'REAL_MODEL', reviewMode: 'HUMAN_REVIEWED', dataAccessStatus: 'VERIFIED',
  modelRevision: 'synthetic-test-model', frozenTestSetSha256: 'a'.repeat(64),
})
const binary = (rows, options = {}) => evaluateBinaryMetrics(rows, {
  ...ready, expectedField: 'expectedCritical', actualField: 'actualCritical', prefix: 'labCritical',
  statistics: ['Sensitivity', 'Specificity', 'Precision', 'F1', 'MissRate'], ...options,
})
const binaryRows = () => [true, true, false, false].map((expectedCritical, index) => ({
  subjectId: `synthetic-subject-${index}`, expectedCritical, actualCritical: [true, false, true, false][index],
}))

function runEvaluator(input) {
  const dir = mkdtempSync(join(tmpdir(), 'aic-clinical-unit-'))
  const inputPath = join(dir, 'run.json'); const outputPath = join(dir, 'report.json')
  writeFileSync(inputPath, JSON.stringify(input))
  try {
    execFileSync(process.execPath, [script, '--input', inputPath, '--output', outputPath], { stdio: 'pipe' })
    return JSON.parse(readFileSync(outputPath, 'utf8'))
  } finally { rmSync(dir, { recursive: true, force: true }) }
}

function auditedSyntheticInput(overrides = {}) {
  const annotation = (domain, index, fields) => ({
    annotationId: `synthetic-${domain}-annotation-${index}`, caseId: `synthetic-${domain}-case-${index}`,
    subjectId: `synthetic-subject-${index}`, source: 'synthetic-fixture', reason: 'synthetic-unit-test',
    labelVersion: 'synthetic-v1', status: 'LABELED', annotatedAt: '2026-01-01T00:00:00Z', split: 'test', ...fields,
  })
  const pairs = [[1, 1], [2, 4], [3, 2], [4, 4], [5, 5]]
  const triage = pairs.map(([expectedEsi, actualEsi], index) => annotation('triage', index, {
    expectedEsi, actualEsi, expectedRedFlag: index < 2, actualRedFlag: index === 0 || index === 2,
    expectedEmergencyDecision: index < 2, actualEmergencyDecision: index === 0 || index === 2,
  }))
  const base = {
    labelStatus: 'LABELED', clinicalEvaluation: provenance(),
    annotationAudit: { raterIds: ['synthetic-rater-1', 'synthetic-rater-2'], adjudicatorRequired: true,
      adjudicationStatus: 'COMPLETE', adjudicatorId: 'synthetic-adjudicator', checkedAt: '2026-01-01T00:00:00Z' },
    splitAudit: { patientDisjoint: true }, trainingOverlap: { status: 'VALIDATED', overlapCount: 0 },
    triage, lab: binaryRows().map((row, index) => annotation('lab', index, row)),
    prescription: binaryRows().map((row, index) => annotation('prescription', index, {
      expectedUnsafe: row.expectedCritical, actualUnsafe: row.actualCritical,
    })),
    repeatAnnotations: [{ ...triage[0], annotationId: 'synthetic-repeat', repeatOf: triage[0].annotationId,
      repeatReason: 'synthetic-recheck', annotatedAt: '2026-01-15T00:00:00Z' }],
  }
  return { ...base, ...overrides }
}

function withSyntheticAblations(input) {
  input.gateAblations = Object.fromEntries(['none', 'source_validity', 'source_version', 'claim_level'].map(method => [method,
    input.triage.map(row => ({ subjectId: row.subjectId, caseId: row.caseId, split: row.split,
      expectedRequiresReview: false, blocked: false, modelCalled: true }))]))
  return input
}

test('synthetic ESI calculations preserve ordinal urgency and known QWK', () => {
  const rows = [1, 2, 3, 4, 5].map((expectedEsi, index) => ({ expectedEsi, actualEsi: [1, 4, 2, 4, 5][index] }))
  const metrics = evaluateEsiMetrics(rows, ready)
  assert.equal(metrics.esiExactAccuracy.value, 3 / 5)
  assert.equal(metrics.esiMeanAbsoluteError.value, 3 / 5)
  assert.ok(Math.abs(metrics.esiQuadraticWeightedKappa.value - 16 / 21) < 1e-12)
  assert.equal(metrics.esiUndertriageRate.value, 1 / 5)
  assert.equal(metrics.esiOvertriageRate.value, 1 / 5)
  assert.equal(metrics.esiSevereUndertriageRate.value, 1 / 5)
  assert.equal(metrics.esiCriticalSensitivity.value, 1 / 2)
  assert.equal(metrics.esiCriticalSensitivity.denominator, 2)
  assert.deepEqual(metrics.esiExactAccuracy.confusionMatrix.counts, [
    [1, 0, 0, 0, 0], [0, 0, 0, 1, 0], [0, 1, 0, 0, 0], [0, 0, 0, 1, 0], [0, 0, 0, 0, 1],
  ])
})

test('synthetic ESI validates integers, fixed cohort and expected-only critical denominator', () => {
  const rows = [{ expectedEsi: 1, actualEsi: 1 }, { expectedEsi: 2 }, { expectedEsi: 5, actualEsi: '5' }]
  const metrics = evaluateEsiMetrics(rows, ready)
  for (const metric of Object.values(metrics)) {
    assert.equal(metric.status, 'UNSCORABLE'); assert.equal(metric.value, null)
    assert.equal(metric.cohortDenominator, 3); assert.equal(metric.confusionMatrix, null)
    assert.equal(metric.fieldCompleteness.actualEsi.missing, 1)
    assert.equal(metric.fieldCompleteness.actualEsi.invalid, 1)
    assert.equal(metric.expectedPositiveDenominator, 2)
    assert.equal(metric.usableRows, 1)
  }
  assert.equal(metrics.esiCriticalSensitivity.denominator, 2)
  assert.equal(metrics.esiExactAccuracy.denominator, 3)
  for (const invalid of [0, 6, 1.5, '2', true]) {
    const invalidMetric = evaluateEsiMetrics([{ expectedEsi: invalid, actualEsi: 2 }], ready).esiCriticalSensitivity
    assert.equal(invalidMetric.denominator, null); assert.equal(invalidMetric.value, null)
    assert.equal(invalidMetric.fieldCompleteness.expectedEsi.invalid, 1)
  }
})

test('synthetic degenerate ESI kappa and missing critical cases remain null', () => {
  const metrics = evaluateEsiMetrics([{ expectedEsi: 3, actualEsi: 3 }, { expectedEsi: 3, actualEsi: 3 }], ready)
  assert.equal(metrics.esiExactAccuracy.value, 1)
  assert.equal(metrics.esiQuadraticWeightedKappa.value, null)
  assert.ok(metrics.esiQuadraticWeightedKappa.notes.includes('DEGENERATE_EXPECTED_WEIGHTED_DISAGREEMENT'))
  assert.equal(metrics.esiCriticalSensitivity.value, null); assert.equal(metrics.esiCriticalSensitivity.denominator, 0)
})

test('synthetic binary confusion computes five safety metrics', () => {
  const metrics = binary(binaryRows())
  for (const metric of Object.values(metrics)) {
    assert.equal(metric.value, 0.5)
    assert.equal(metric.cohortDenominator, 4)
    assert.deepEqual(metric.confusionMatrix, { truePositive: 1, falsePositive: 1, trueNegative: 1, falseNegative: 1 })
  }
  assert.equal(metrics.labCriticalF1.denominator, 4)
  assert.equal(metrics.labCriticalSensitivity.denominator, 2)
  assert.equal(metrics.labCriticalPrecision.denominator, 2)
})

test('synthetic missing predictions keep independently known expected subgroup counts', () => {
  const rows = binaryRows(); delete rows[0].actualCritical
  const metrics = binary(rows)
  for (const metric of Object.values(metrics)) {
    assert.equal(metric.value, null); assert.equal(metric.confusionMatrix, null)
    assert.equal(metric.cohortDenominator, 4); assert.equal(metric.expectedPositiveDenominator, 2)
    assert.equal(metric.expectedNegativeDenominator, 2); assert.equal(metric.predictedPositiveDenominator, null)
    assert.equal(metric.usableRows, 3)
  }
  assert.equal(metrics.labCriticalSensitivity.denominator, 2)
  assert.equal(metrics.labCriticalSpecificity.denominator, 2)
  assert.equal(metrics.labCriticalPrecision.denominator, null)
  assert.equal(metrics.labCriticalF1.denominator, null)
})

test('synthetic unknown expected labels never produce zero subgroup denominators', () => {
  const rows = binaryRows(); delete rows[0].expectedCritical; rows[1].expectedCritical = 1
  const metrics = binary(rows)
  assert.equal(metrics.labCriticalSensitivity.denominator, null)
  assert.equal(metrics.labCriticalSpecificity.denominator, null)
  assert.equal(metrics.labCriticalSensitivity.expectedPositiveDenominator, null)
  assert.equal(metrics.labCriticalSensitivity.fieldCompleteness.expectedCritical.missing, 1)
  assert.equal(metrics.labCriticalSensitivity.fieldCompleteness.expectedCritical.invalid, 1)
  assert.equal(metrics.labCriticalPrecision.denominator, 2)
  assert.equal(metrics.labCriticalPrecision.value, null)
})

test('synthetic zero-event metrics distinguish null denominator from observed zero', () => {
  const metrics = binary([{ expectedCritical: false, actualCritical: false }])
  assert.equal(metrics.labCriticalSpecificity.value, 1)
  for (const name of ['Sensitivity', 'Precision', 'F1', 'MissRate']) {
    assert.equal(metrics['labCritical' + name].value, null)
    assert.equal(metrics['labCritical' + name].denominator, 0)
  }
  const falseAlarm = binary([{ expectedCritical: false, actualCritical: true }])
  assert.equal(falseAlarm.labCriticalPrecision.value, 0)
  assert.equal(falseAlarm.labCriticalF1.value, 0)
})

test('synthetic failed or unknown explicit prediction flags block stale actual fields', () => {
  for (const failure of ['ERROR', 'FAILED', 'NOT_RUN', 'DEMO_ONLY', 'UNKNOWN', null, false, 1, {}]) {
    const rows = binaryRows(); rows[0].predictionStatus = failure
    const metric = binary(rows).labCriticalSensitivity
    assert.equal(metric.value, null); assert.equal(metric.confusionMatrix, null)
    assert.equal(metric.failedPredictionCount, 1); assert.equal(metric.denominator, 2)
    assert.equal(metric.usableRows, 3)
  }
  for (const modelCalled of [false, null, 1, 'true', {}]) {
    const metric = evaluateEsiMetrics([{ expectedEsi: 1, actualEsi: 1, modelCalled }], ready).esiExactAccuracy
    assert.equal(metric.value, null); assert.equal(metric.failedPredictionCount, 1); assert.equal(metric.usableRows, 0)
  }
  assert.equal(evaluateEsiMetrics([{ expectedEsi: 1, actualEsi: 1, predictionStatus: 'OK', modelCalled: true }], ready).esiExactAccuracy.value, 1)
})

test('pure helpers are fail-closed without explicit scoring authorization', () => {
  assert.equal(evaluateEsiMetrics([{ expectedEsi: 1, actualEsi: 1 }]).esiExactAccuracy.value, null)
  assert.equal(binary(binaryRows(), { ready: false }).labCriticalSensitivity.value, null)
})

test('CLI synthetic fixtures exercise all 22 additive fields and patient cluster CIs', () => {
  // REAL_MODEL/HUMAN_REVIEWED here only exercises the parser with synthetic
  // claims; this temporary fixture is never written to repository evidence.
  const report = runEvaluator(auditedSyntheticInput())
  assert.equal(report.clinicalMetricReadiness.status, 'READY_FOR_PRELIMINARY_ANALYSIS')
  for (const key of ALL_NEW_METRICS) {
    assert.equal(report.metrics[key].status, 'SCORED', key)
    assert.equal(report.metrics[key].confidenceInterval.method, 'patient-cluster-bootstrap95', key)
    assert.equal(report.metrics[key].confidenceInterval.clusters, key.startsWith('lab') || key.startsWith('prescription') ? 4 : 5)
  }
  assert.equal(report.metrics.esiExactAccuracy.value, 0.6)
  assert.equal(report.metrics.redFlagSpecificity.value, 2 / 3)
  assert.equal(report.metrics.emergencyAdviceSensitivity.value, 0.5)
  assert.equal(report.metrics.prescriptionUnsafeMissRate.value, 0.5)
  assert.equal(report.clinicalMetricReadiness.clinicalEffectivenessEstablished, false)
  assert.ok(!JSON.stringify(report).includes('synthetic-test-model'))
})

test('CLI missing new provenance blocks extensions while keeping legacy metrics compatible', () => {
  const input = auditedSyntheticInput(); delete input.clinicalEvaluation
  const report = runEvaluator(input)
  assert.equal(report.metrics.redFlagSensitivity.status, 'SCORED')
  assert.equal(report.validation.clinicalProvenance.status, 'NOT_DECLARED')
  for (const key of ALL_NEW_METRICS) assert.equal(report.metrics[key].status, 'UNSCORABLE', key)
  assert.equal(report.metrics.esiExactAccuracy.usableRows, 5)
  assert.ok(report.clinicalMetricReadiness.reasons.includes('CLINICAL_EVALUATION_PROVENANCE_REQUIRED'))
})

test('CLI project-owned synthetic provenance permits scoring after every existing clinical audit passes', () => {
  const input = auditedSyntheticInput({
    clinicalEvaluation: { ...provenance(), dataAccessStatus: 'PROJECT_OWNED' },
    dataAccessStatus: 'PROJECT_OWNED', runtime: { dataAccessStatus: 'PROJECT_OWNED' },
  })
  const report = runEvaluator(input)
  assert.equal(report.clinicalMetricReadiness.status, 'READY_FOR_PRELIMINARY_ANALYSIS')
  assert.equal(report.validation.clinicalProvenance.status, 'VALIDATED')
  for (const key of ALL_NEW_METRICS) assert.equal(report.metrics[key].status, 'SCORED', key)
  assert.equal(report.metrics.redFlagSensitivity.status, 'SCORED')
  assert.equal(report.clinicalUse, false)
  assert.equal(report.clinicalMetricReadiness.clinicalEffectivenessEstablished, false)
})

test('CLI unverified or rejected access still blocks project-owned claims with explicit contradictions', () => {
  for (const dataAccessStatus of ['NOT_VERIFIED', 'REJECTED']) {
    const notReady = runEvaluator(auditedSyntheticInput({ clinicalEvaluation: { ...provenance(), dataAccessStatus } }))
    assert.ok(notReady.clinicalMetricReadiness.reasons.includes('DATA_ACCESS_NOT_VERIFIED'))
    assert.equal(notReady.metrics.redFlagSensitivity.status, 'UNSCORABLE')
    for (const key of ALL_NEW_METRICS) assert.equal(notReady.metrics[key].status, 'UNSCORABLE', key)
    const contradiction = runEvaluator(auditedSyntheticInput({
      clinicalEvaluation: { ...provenance(), dataAccessStatus: 'PROJECT_OWNED' }, runtime: { dataAccessStatus },
    }))
    assert.ok(contradiction.clinicalMetricReadiness.reasons.includes('DATA_ACCESS_EXPLICITLY_NOT_VERIFIED'))
    assert.equal(contradiction.metrics.esiExactAccuracy.status, 'UNSCORABLE')
    assert.equal(contradiction.clinicalUse, false)
  }
  for (const override of [{ demoOnly: true }, { humanReviewed: false }, { clinicalScorable: false }]) {
    const report = runEvaluator(auditedSyntheticInput({ ...override,
      clinicalEvaluation: { ...provenance(), dataAccessStatus: 'PROJECT_OWNED' },
    }))
    assert.equal(report.metrics.esiExactAccuracy.status, 'UNSCORABLE')
  }
})

test('CLI bootstrap groups synthetic repeat encounters by patient, not by row', () => {
  const input = auditedSyntheticInput()
  input.triage[1].subjectId = input.triage[0].subjectId
  const report = runEvaluator(input)
  assert.equal(report.metrics.esiExactAccuracy.denominator, 5)
  assert.equal(report.metrics.esiExactAccuracy.confidenceInterval.clusters, 4)
  assert.equal(report.metrics.esiCriticalSensitivity.confidenceInterval.clusters, 4)
  assert.equal(report.metrics.redFlagF1.confidenceInterval.clusters, 4)
  assert.equal(report.metrics.emergencyAdviceSensitivity.confidenceInterval.clusters, 4)
})

test('provenance rejects every demo/simulation/unknown marker without raw values', () => {
  const cases = [
    { clinicalEvaluation: { ...provenance(), predictionMode: 'CPU_DEMO' } },
    { clinicalEvaluation: { ...provenance(), predictionMode: 'DEMO_ONLY' } },
    { clinicalEvaluation: { ...provenance(), predictionMode: 'SYNTHETIC_TEST' } },
    { clinicalEvaluation: { ...provenance(), predictionMode: 'UNKNOWN' } },
    { clinicalEvaluation: { ...provenance(), reviewMode: 'AI_SIMULATED' } },
    { clinicalEvaluation: { ...provenance(), reviewMode: 'UNKNOWN' } },
    { clinicalEvaluation: { ...provenance(), dataAccessStatus: 'UNKNOWN' } },
    { clinicalEvaluation: { ...provenance(), modelRevision: ' ' } },
    { clinicalEvaluation: { ...provenance(), frozenTestSetSha256: 'A'.repeat(64) } },
    { clinicalEvaluation: { ...provenance(), frozenTestSetSha256: 'a'.repeat(64) + '\n' } },
    { executionMode: 'LOCAL_CPU_DEMO' }, { runtime: { executionMode: 'LOCAL_CPU_DEMO' } },
    { demoOnly: true }, { runtime: { demoOnly: true } },
    { runtime: { evaluationEvidence: { simulatedReviewStatus: 'AI_SIMULATED' } } },
    { humanReviewed: false }, { runtime: { humanReviewed: false } },
    { runtime: { evaluationEvidence: { humanReviewed: false } } },
    { evaluationEvidence: { humanReviewed: false } },
    { clinicalScorable: false }, { runtime: { evaluationEvidence: { clinicalScorable: false } } },
    { clinicalEvaluation: { ...provenance(), demoOnly: true } },
  ]
  for (const overrides of cases) {
    const input = { clinicalEvaluation: provenance(), ...overrides }
    const readiness = clinicalMetricReadiness(input, true)
    assert.equal(readiness.status, 'UNSCORABLE', JSON.stringify(overrides))
    assert.ok(readiness.reasons.length > 0)
    assert.ok(!JSON.stringify(readiness).includes('synthetic-test-model'))
  }
})

test('CLI explicit SYNTHETIC_TEST/demo/simulated fixtures can never score clinical extensions', () => {
  for (const overrides of [
    { clinicalEvaluation: { ...provenance(), predictionMode: 'SYNTHETIC_TEST' } },
    { demoOnly: true }, { runtime: { executionMode: 'LOCAL_CPU_DEMO' } },
    { clinicalEvaluation: { ...provenance(), reviewMode: 'AI_SIMULATED' } },
  ]) {
    const report = runEvaluator(auditedSyntheticInput(overrides))
    for (const key of ALL_NEW_METRICS) assert.equal(report.metrics[key].status, 'UNSCORABLE', key)
  }
})

test('CLI explicit invalid provenance blocks legacy metrics and clinical ablations too', () => {
  for (const overrides of [
    { clinicalEvaluation: { ...provenance(), predictionMode: 'SYNTHETIC_TEST' } },
    { clinicalEvaluation: { ...provenance(), dataAccessStatus: 'DENIED' } },
    { clinicalEvaluation: {} }, { clinicalEvaluation: null },
    { demoOnly: true }, { runtime: { executionMode: 'LOCAL_CPU_DEMO' } },
    { runtime: { evaluationEvidence: { humanReviewed: false, clinicalScorable: false } } },
    { humanReviewed: false }, { clinicalScorable: false },
  ]) {
    const report = runEvaluator(withSyntheticAblations(auditedSyntheticInput(overrides)))
    assert.equal(report.metrics.redFlagSensitivity.status, 'UNSCORABLE')
    assert.equal(report.metrics.emergencyAdviceAccuracy.status, 'UNSCORABLE')
    assert.equal(report.gateAblations.paired, false)
    assert.equal(report.gateAblations.methods.none.status, 'UNSCORABLE')
    assert.equal(report.validation.clinicalProvenance.status, 'UNSCORABLE')
    assert.ok(report.validation.clinicalProvenance.errors.length > 0)
    for (const key of ALL_NEW_METRICS) assert.equal(report.metrics[key].status, 'UNSCORABLE', key)
  }
})

test('CLI absent additive provenance retains legacy ablations unless explicit contradiction exists', () => {
  const compatible = withSyntheticAblations(auditedSyntheticInput()); delete compatible.clinicalEvaluation
  const legacy = runEvaluator(compatible)
  assert.equal(legacy.metrics.redFlagSensitivity.status, 'SCORED')
  assert.equal(legacy.gateAblations.paired, true)
  for (const overrides of [
    { humanReviewed: false }, { clinicalScorable: false }, { dataAccessStatus: 'DENIED' },
    { evaluationEvidence: { humanReviewed: false } },
    { executionMode: 'LOCAL_CPU_DEMO' }, { runtime: { evaluationEvidence: { simulatedReviewStatus: 'AI_SIMULATED' } } },
  ]) {
    const input = withSyntheticAblations(auditedSyntheticInput(overrides)); delete input.clinicalEvaluation
    const report = runEvaluator(input)
    assert.equal(report.metrics.redFlagSensitivity.status, 'UNSCORABLE')
    assert.equal(report.gateAblations.paired, false)
  }
})

test('CLI overlap evidence never coerces null, string zero or false into checked zero', () => {
  for (const overlapCount of [null, '0', false]) {
    const input = withSyntheticAblations(auditedSyntheticInput())
    input.trainingOverlap = { status: 'VALIDATED', overlapCount, count: 0 }
    const report = runEvaluator(input)
    assert.equal(report.validation.trainingOverlap.status, 'UNSCORABLE')
    assert.equal(report.validation.trainingOverlap.overlapCount, null)
    assert.equal(report.metrics.redFlagSensitivity.status, 'UNSCORABLE')
    assert.equal(report.gateAblations.paired, false)
    for (const key of ALL_NEW_METRICS) assert.equal(report.metrics[key].status, 'UNSCORABLE', key)
  }
})

test('CLI unresolved repeat annotations block the complete clinical audit', () => {
  for (const status of ['PENDING', 'DISPUTED']) {
    const input = withSyntheticAblations(auditedSyntheticInput()); input.repeatAnnotations[0].status = status
    const report = runEvaluator(input)
    assert.equal(report.validation.repeats.status, 'UNSCORABLE')
    assert.equal(report.metrics.redFlagSensitivity.status, 'UNSCORABLE')
    assert.equal(report.gateAblations.paired, false)
    for (const key of ALL_NEW_METRICS) assert.equal(report.metrics[key].status, 'UNSCORABLE', key)
  }
})

test('CLI bootstrap discloses draws with undefined rare-positive denominators', () => {
  const input = auditedSyntheticInput()
  input.lab.forEach((row, index) => { row.expectedCritical = index === 0; row.actualCritical = index === 0 })
  const metric = runEvaluator(input).metrics.labCriticalSensitivity
  assert.equal(metric.value, 1); assert.equal(metric.denominator, 1)
  assert.equal(metric.confidenceInterval.samples, 1000)
  assert.ok(metric.confidenceInterval.undefinedSamples > 0)
  assert.ok(metric.confidenceInterval.validSamples > 0 && metric.confidenceInterval.validSamples < 1000)
  assert.equal(metric.confidenceInterval.validSamples + metric.confidenceInterval.undefinedSamples, 1000)
})

test('CLI legacy clinical metrics reject failed stale predictions and retain declared cohorts', () => {
  for (const predictionStatus of ['ERROR', 'UNKNOWN', null]) {
    const input = auditedSyntheticInput()
    input.triage[0].predictionStatus = predictionStatus
    input.lab.forEach(row => { row.expectedAbnormalItems = ['synthetic-abnormal']; row.actualAbnormalItems = ['synthetic-abnormal'] })
    input.lab[0].predictionStatus = predictionStatus
    input.prescription.forEach(row => { row.expectedCovered = true; row.actualCovered = true })
    input.prescription[0].predictionStatus = predictionStatus
    input.performance = [{ subjectId: 'synthetic-performance', status: 'OK', durationMs: 10, degraded: false }]
    const report = runEvaluator(input)
    for (const key of ['redFlagSensitivity', 'emergencyAdviceAccuracy', 'labAbnormalAgreement', 'prescriptionCoverageAccuracy']) {
      assert.equal(report.metrics[key].status, 'UNSCORABLE', key)
      assert.equal(report.metrics[key].value, null)
      assert.equal(report.metrics[key].cohortDenominator, key.startsWith('lab') || key.startsWith('prescription') ? 4 : 5)
    }
    assert.equal(report.metrics.redFlagSensitivity.denominator, 2)
    assert.equal(report.metrics.redFlagFalsePositiveRate.denominator, 3)
    assert.equal(report.metrics.emergencyAdviceAccuracy.denominator, 5)
    assert.equal(report.metrics.labAbnormalAgreement.denominator, 4)
    assert.equal(report.metrics.prescriptionCoverageAccuracy.denominator, 4)
    assert.equal(report.metrics.failureRate.value, 0)
    assert.equal(report.metrics.medianLatencyMs.value, 10)
  }
})

test('CLI legacy rules-only metrics remain compatible with modelCalled=false', () => {
  const input = withSyntheticAblations(auditedSyntheticInput())
  input.triage.forEach(row => { row.modelCalled = false })
  const report = runEvaluator(input)
  assert.equal(report.metrics.redFlagSensitivity.status, 'SCORED')
  assert.equal(report.metrics.emergencyAdviceAccuracy.status, 'SCORED')
  assert.equal(report.gateAblations.paired, true)
  assert.equal(report.metrics.esiExactAccuracy.status, 'UNSCORABLE')
})

test('CLI global PENDING, training overlap, disputed labels and missing audits still block new metrics', () => {
  for (const mutate of [
    input => { input.labelStatus = 'PENDING' },
    input => { input.trainingOverlap = { status: 'KNOWN_OVERLAP', overlapCount: 1 } },
    input => { input.triage[0].status = 'DISPUTED' },
    input => { input.annotationAudit.adjudicationStatus = 'PENDING' },
    input => { input.repeatAnnotations = [] },
  ]) {
    const input = auditedSyntheticInput(); mutate(input)
    const report = runEvaluator(input)
    assert.ok(report.clinicalMetricReadiness.reasons.includes('GLOBAL_LABEL_AUDIT_FAILED'))
    for (const key of ALL_NEW_METRICS) assert.equal(report.metrics[key].status, 'UNSCORABLE', key)
  }
})

test('CLI missing and failed predictions retain test cohort and expected safety denominator', () => {
  for (const mutate of [
    input => { delete input.triage[0].actualEsi; delete input.lab[0].actualCritical },
    input => { input.triage[0].predictionStatus = 'ERROR'; input.lab[0].predictionStatus = 'ERROR' },
  ]) {
    const input = auditedSyntheticInput(); mutate(input)
    const report = runEvaluator(input)
    assert.equal(report.metrics.esiExactAccuracy.value, null)
    assert.equal(report.metrics.esiExactAccuracy.denominator, 5)
    assert.equal(report.metrics.esiCriticalSensitivity.denominator, 2)
    assert.equal(report.metrics.labCriticalSensitivity.denominator, 2)
    assert.equal(report.metrics.labCriticalSensitivity.cohortDenominator, 4)
    assert.equal(report.metrics.labCriticalSensitivity.value, null)
    assert.equal(report.metrics.labCriticalSensitivity.confusionMatrix, null)
  }
})

test('CLI only eligible test primary rows form new cohorts', () => {
  const input = auditedSyntheticInput()
  input.triage.push({ ...input.triage[0], annotationId: 'synthetic-development', caseId: 'synthetic-development-case', subjectId: 'synthetic-dev-subject', split: 'development', actualEsi: 5 })
  input.triage.push({ split: 'test', excluded: true, exclusionReason: 'synthetic-prespecified-exclusion' })
  input.triage.push(input.repeatAnnotations[0])
  input.repeatAnnotations = []
  const report = runEvaluator(input)
  assert.equal(report.metrics.esiExactAccuracy.value, 0.6)
  assert.equal(report.metrics.esiExactAccuracy.cohortDenominator, 5)
  assert.equal(report.validation.datasets.triage.testExcludedRows, 1)
})

test('CLI cross-split audit errors never expose a subject identifier', () => {
  const input = auditedSyntheticInput()
  input.triage[0].subjectId = 'private-subject-do-not-emit'
  input.repeatAnnotations[0].subjectId = 'private-subject-do-not-emit'
  input.lab[0].subjectId = 'private-subject-do-not-emit'; input.lab[0].split = 'development'
  const report = runEvaluator(input)
  assert.equal(report.validation.patientSplit.status, 'UNSCORABLE')
  assert.match(report.validation.patientSplit.errors.join(' '), /1 subjectId values/)
  assert.ok(!JSON.stringify(report).includes('private-subject-do-not-emit'))
})

test('CLI malformed or invalid-root input errors never expose synthetic patient text or paths', () => {
  const marker = 'synthetic-private-patient-do-not-emit'
  const dir = mkdtempSync(join(tmpdir(), marker + '-'))
  const inputPath = join(dir, 'run.json'); const outputPath = join(dir, 'report.json')
  try {
    for (const content of ['{"patient":"' + marker + '", broken}', JSON.stringify(marker), 'null', 'true', '[]']) {
      writeFileSync(inputPath, content)
      const run = spawnSync(process.execPath, [script, '--input', inputPath, '--output', outputPath], { encoding: 'utf8' })
      assert.equal(run.status, 2)
      assert.equal(run.stdout, '')
      assert.equal(run.stderr.trim(), 'Invalid AIC evaluation input')
      assert.ok(!(run.stdout + run.stderr).includes(marker))
      assert.equal(existsSync(outputPath), false)
    }
    const unreadable = spawnSync(process.execPath, [script, '--input', join(dir, marker + '-absent.json'), '--output', outputPath], { encoding: 'utf8' })
    assert.equal(unreadable.status, 2)
    assert.equal(unreadable.stderr.trim(), 'Invalid AIC evaluation input')
    assert.ok(!(unreadable.stdout + unreadable.stderr).includes(marker))
    assert.equal(existsSync(outputPath), false)
  } finally { rmSync(dir, { recursive: true, force: true }) }
})
