import { test } from 'node:test'
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { mkdtempSync, writeFileSync, readFileSync, rmSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = fileURLToPath(new URL('../../', import.meta.url))
const script = join(root, 'scripts', 'evaluate-aic-platform.mjs')

function runEvaluator(input) {
  const dir = mkdtempSync(join(tmpdir(), 'aic-eval-'))
  const inputPath = join(dir, 'run.json')
  const outputPath = join(dir, 'report.json')
  writeFileSync(inputPath, JSON.stringify(input))
  try {
    execFileSync(process.execPath, [script, '--input', inputPath, '--output', outputPath], { stdio: 'pipe' })
    return JSON.parse(readFileSync(outputPath, 'utf8'))
  } finally {
    rmSync(dir, { recursive: true, force: true })
  }
}

function pendingInput(overrides = {}) {
  return {
    schema: 'aic-platform-evaluation-v3',
    labelStatus: 'PENDING',
    gateAblations: { none: [], source_validity: [], source_version: [], claim_level: [] },
    ...overrides,
  }
}

function gateRow(subjectId, caseId, extra = {}) {
  return { subjectId, caseId, split: 'test', expectedRequiresReview: false, blocked: false, modelCalled: false, ...extra }
}

test('empty patient and repeat audits are UNSCORABLE, never VALIDATED', () => {
  const report = runEvaluator(pendingInput())
  assert.equal(report.validation.patientSplit.status, 'UNSCORABLE')
  assert.equal(report.validation.repeats.status, 'UNSCORABLE')
  assert.equal(report.validation.trainingOverlap.status, 'UNSCORABLE')
  assert.equal(report.validation.annotationAudit.status, 'UNSCORABLE')
})

test('gate ablations stay UNSCORABLE without global label/split/overlap audit', () => {
  const report = runEvaluator(pendingInput({
    gateAblations: {
      none: [gateRow('s1', 'c1')],
      source_validity: [gateRow('s1', 'c1')],
      source_version: [gateRow('s1', 'c1')],
      claim_level: [gateRow('s1', 'c1')],
    },
  }))
  assert.equal(report.gateAblations.paired, false)
  for (const method of ['none', 'source_validity', 'source_version', 'claim_level']) {
    assert.equal(report.gateAblations.methods[method].status, 'UNSCORABLE')
  }
})

test('duplicate subjectId/caseId pairs in a gate method are rejected', () => {
  const report = runEvaluator(pendingInput({
    gateAblations: {
      none: [gateRow('s1', 'c1'), gateRow('s1', 'c1')],
      source_validity: [], source_version: [], claim_level: [],
    },
  }))
  const notes = report.gateAblations.methods.none.notes.join('\n')
  assert.match(notes, /重复的 subjectId\/caseId/)
  assert.equal(report.gateAblations.methods.none.status, 'UNSCORABLE')
})

test('non-test gate ablation rows are rejected', () => {
  const report = runEvaluator(pendingInput({
    gateAblations: {
      none: [gateRow('s1', 'c1', { split: 'train' })],
      source_validity: [], source_version: [], claim_level: [],
    },
  }))
  const notes = report.gateAblations.methods.none.notes.join('\n')
  assert.match(notes, /不在 test split/)
  assert.equal(report.gateAblations.methods.none.status, 'UNSCORABLE')
})

test('unpaired gate methods are never scored', () => {
  const report = runEvaluator(pendingInput({
    gateAblations: { none: [gateRow('s1', 'c1')] },
  }))
  assert.equal(report.gateAblations.paired, false)
  for (const method of ['source_validity', 'source_version', 'claim_level']) {
    assert.match(report.gateAblations.methods[method].notes.join('\n'), /未提供该冻结门控方法/)
    assert.equal(report.gateAblations.methods[method].status, 'UNSCORABLE')
  }
})

test('clinical metrics remain UNSCORABLE without LABELED labels', () => {
  const report = runEvaluator(pendingInput())
  assert.equal(report.metrics.redFlagSensitivity.status, 'UNSCORABLE')
  assert.equal(report.metrics.labAbnormalAgreement.status, 'UNSCORABLE')
  assert.equal(report.metrics.prescriptionCoverageAccuracy.status, 'UNSCORABLE')
  assert.equal(report.metrics.unsupportedClaimRate.status, 'UNSCORABLE')
  assert.equal(report.metrics.humanConfirmationBlockRate.status, 'UNSCORABLE')
})

function auditedInput(overrides = {}) {
  const gate = (subjectId, caseId) => ({ subjectId, caseId, split: 'test', expectedRequiresReview: false, blocked: false, modelCalled: false })
  const base = {
    schema: 'aic-platform-evaluation-v3',
    labelStatus: 'LABELED',
    annotationAudit: {
      raterIds: ['rater-1', 'rater-2'],
      adjudicatorRequired: true,
      adjudicationStatus: 'COMPLETE',
      adjudicatorId: 'adjudicator-1',
      checkedAt: '2026-01-01T00:00:00Z',
    },
    splitAudit: { patientDisjoint: true },
    trainingOverlap: { status: 'VALIDATED', overlapCount: 0, checkedAt: '2026-01-01T00:00:00Z', method: 'manual-review' },
    triage: [{
      annotationId: 'ann-1', caseId: 'case-1', subjectId: 'subj-1', source: 'source-1', reason: 'reason-1',
      labelVersion: 'v1', status: 'LABELED', annotatedAt: '2026-01-01T00:00:00Z', split: 'test',
    }],
    repeatAnnotations: [{
      annotationId: 'ann-1-r', repeatOf: 'ann-1', repeatReason: 'recheck', caseId: 'case-1', subjectId: 'subj-1',
      source: 'source-1', reason: 'reason-1', labelVersion: 'v1', status: 'LABELED', annotatedAt: '2026-01-15T00:00:00Z', split: 'test',
    }],
    gateAblations: {
      none: [gate('subj-1', 'case-1')],
      source_validity: [gate('subj-1', 'case-1')],
      source_version: [gate('subj-1', 'case-1')],
      claim_level: [gate('subj-1', 'case-1')],
    },
  }
  return { ...base, ...overrides }
}

test('complete, paired, expected-consistent gate ablations are scored', () => {
  const report = runEvaluator(auditedInput())
  assert.equal(report.gateAblations.paired, true)
  for (const method of ['none', 'source_validity', 'source_version', 'claim_level']) {
    assert.equal(report.gateAblations.methods[method].status, 'SCORED')
  }
  assert.ok(report.gateAblations.methods.source_validity.pairedDifferenceFromNone)
})

test('gate ablation with a missing blocked field is never scored', () => {
  const full = { subjectId: 'subj-1', caseId: 'case-1', split: 'test', expectedRequiresReview: false, blocked: false, modelCalled: false }
  const missingBlocked = { subjectId: 'subj-1', caseId: 'case-1', split: 'test', expectedRequiresReview: false, modelCalled: false }
  const report = runEvaluator(auditedInput({
    gateAblations: {
      none: [missingBlocked],
      source_validity: [full],
      source_version: [full],
      claim_level: [full],
    },
  }))
  assert.equal(report.gateAblations.paired, false)
  assert.equal(report.gateAblations.methods.none.status, 'UNSCORABLE')
  assert.equal(report.gateAblations.methods.none.pairedDifferenceFromNone, undefined)
})
