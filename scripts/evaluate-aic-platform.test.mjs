import test from 'node:test'
import assert from 'node:assert/strict'
import { mkdtemp, writeFile, readFile, rm } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { spawnSync } from 'node:child_process'

const script = join(process.cwd(), 'scripts', 'evaluate-aic-platform.mjs')
const base = extra => ({
  labelStatus: 'LABELED',
  annotationAudit: { raterIds: ['rater-a', 'rater-b'], adjudicatorRequired: true, adjudicationStatus: 'COMPLETE', adjudicatorId: 'rater-c', checkedAt: '2026-01-10T00:00:00Z' },
  splitAudit: { patientDisjoint: true },
  trainingOverlap: { status: 'VALIDATED', overlapCount: 0, checked: true },
  triage: [
    { annotationId: 'a1', caseId: 'c1', subjectId: 's1', source: 'tech', reason: 'fixture', labelVersion: 'v1', status: 'LABELED', annotatedAt: '2026-01-01T00:00:00Z', split: 'test', expectedRedFlag: true, actualRedFlag: true },
    { annotationId: 'a2', caseId: 'c2', subjectId: 's2', source: 'tech', reason: 'fixture', labelVersion: 'v1', status: 'PENDING', annotatedAt: '2026-01-01T00:00:00Z', split: 'test', expectedRedFlag: false, actualRedFlag: true },
  ],
  ...extra,
})

async function evaluate(payload) {
  const dir = await mkdtemp(join(tmpdir(), 'aic-eval-')); const input = join(dir, 'run.json'); const output = join(dir, 'report.json')
  await writeFile(input, JSON.stringify(payload))
  const result = spawnSync(process.execPath, [script, '--input', input, '--output', output], { encoding: 'utf8' })
  assert.equal(result.status, 0, result.stderr)
  const report = JSON.parse(await readFile(output, 'utf8')); await rm(dir, { recursive: true, force: true }); return report
}

test('invalid labels preserve the fixed eligible denominator', async () => {
  const report = await evaluate(base())
  assert.equal(report.validation.datasets.triage.inputRows, 2)
  assert.equal(report.validation.datasets.triage.denominator, 2)
  assert.equal(report.metrics.redFlagSensitivity.status, 'UNSCORABLE')
  assert.equal(report.metrics.redFlagSensitivity.value, null)
})

test('training overlap is a hard scoring gate', async () => {
  const report = await evaluate(base({ trainingOverlap: { status: 'VALIDATED', overlapCount: 1, checked: true } }))
  assert.equal(report.validation.trainingOverlap.status, 'UNSCORABLE')
  assert.equal(report.validation.clinicalLabelsReady, false)
})

test('four paired gate ablations expose release, block and model-call metrics', async () => {
  const rows = method => [
    { subjectId: 's1', caseId: 'c1', expectedRequiresReview: true, blocked: method !== 'none', modelCalled: method !== 'none' },
    { subjectId: 's2', caseId: 'c2', expectedRequiresReview: false, blocked: method === 'claim_level', modelCalled: method === 'none' },
  ]
  const report = await evaluate(base({ gateAblations: { none: rows('none'), source_validity: rows('source_validity'), source_version: rows('source_version'), claim_level: rows('claim_level') } }))
  assert.equal(report.gateAblations.paired, true)
  assert.deepEqual(report.gateAblations.requiredMethods, ['none', 'source_validity', 'source_version', 'claim_level'])
  assert.equal(report.gateAblations.methods.claim_level.falseBlockRate.status, 'SCORED')
  assert.equal(report.gateAblations.methods.none.modelCallRatio.value, 0.5)
  assert.equal(report.gateAblations.methods.none.falseReleaseRate.value, 0.5)
  assert.ok(report.gateAblations.methods.claim_level.pairedDifferenceFromNone.falseBlockRate.confidenceInterval)
})

test('development rows never enter clinical denominators', async () => {
  const report = await evaluate(base({ triage: [
    { annotationId: 'a1', caseId: 'c1', subjectId: 's1', source: 'tech', reason: 'fixture', labelVersion: 'v1', status: 'LABELED', annotatedAt: '2026-01-01T00:00:00Z', split: 'development', expectedRedFlag: true, actualRedFlag: true },
    { annotationId: 'a2', caseId: 'c2', subjectId: 's2', source: 'tech', reason: 'fixture', labelVersion: 'v1', status: 'LABELED', annotatedAt: '2026-01-01T00:00:00Z', split: 'test', expectedRedFlag: true, actualRedFlag: true },
  ] }))
  assert.equal(report.validation.datasets.triage.testInputRows, 1)
  assert.equal(report.validation.datasets.triage.denominator, 1)
  assert.equal(report.metrics.redFlagSensitivity.statisticDenominator, 1)
})

test('annotation audit is required for scoring', async () => {
  const report = await evaluate(base({ annotationAudit: undefined }))
  assert.equal(report.validation.annotationAudit.status, 'UNSCORABLE')
  assert.equal(report.metrics.redFlagSensitivity.status, 'UNSCORABLE')
})

