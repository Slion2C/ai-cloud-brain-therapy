// Aggregate metric calculations. Helper fixtures may be synthetic; only the
// evaluator's audited provenance gate can authorize scoring a clinical run.
const ESI_LEVELS = [1, 2, 3, 4, 5]
const isEsi = value => Number.isInteger(value) && value >= 1 && value <= 5
const isBoolean = value => typeof value === 'boolean'
const DATA_ACCESS_READY = new Set(['VERIFIED', 'PROJECT_OWNED'])
const missing = value => value === undefined || value === null
const owns = (value, key) => value !== null && typeof value === 'object' && Object.prototype.hasOwnProperty.call(value, key)
const failedPrediction = row => (owns(row, 'predictionStatus') && row.predictionStatus !== 'OK') || (owns(row, 'modelCalled') && row.modelCalled !== true)

function fieldAudit(rows, field, valid) {
  const missingCount = rows.filter(row => missing(row?.[field])).length
  const invalidCount = rows.filter(row => !missing(row?.[field]) && !valid(row[field])).length
  return { missing: missingCount, invalid: invalidCount, complete: missingCount === 0 && invalidCount === 0 }
}

function result(name, value, denominator, notes, confidenceInterval, extra) {
  return {
    name, value, denominator, statisticDenominator: denominator,
    status: value === null ? 'UNSCORABLE' : 'SCORED', notes,
    confidenceInterval: value === null ? null : confidenceInterval, ...extra,
  }
}

// Never echo model identifiers or other caller-supplied provenance into an
// aggregate report. Presence checks are claims to audit, not overlap proof.
export function clinicalMetricReadiness(input, labelMetadataValid) {
  const provenance = input?.clinicalEvaluation
  const reasons = []
  if (!labelMetadataValid) reasons.push('GLOBAL_LABEL_AUDIT_FAILED')
  if (!provenance || typeof provenance !== 'object' || Array.isArray(provenance)) reasons.push('CLINICAL_EVALUATION_PROVENANCE_REQUIRED')
  if (provenance?.predictionMode !== 'REAL_MODEL') reasons.push('REAL_MODEL_PREDICTIONS_REQUIRED')
  if (provenance?.reviewMode !== 'HUMAN_REVIEWED') reasons.push('HUMAN_REVIEW_REQUIRED')
  if (!DATA_ACCESS_READY.has(provenance?.dataAccessStatus)) reasons.push('DATA_ACCESS_NOT_VERIFIED')
  const modelRevisionConfigured = typeof provenance?.modelRevision === 'string' && provenance.modelRevision.trim().length > 0
  const frozenTestSetHashConfigured = typeof provenance?.frozenTestSetSha256 === 'string' && provenance.frozenTestSetSha256.length === 64 && /^[0-9a-f]{64}$/.test(provenance.frozenTestSetSha256)
  if (!modelRevisionConfigured) reasons.push('MODEL_REVISION_REQUIRED')
  if (!frozenTestSetHashConfigured) reasons.push('FROZEN_TEST_SET_SHA256_REQUIRED')
  const evidence = [input, input?.runtime, input?.evaluationEvidence, input?.runtime?.evaluationEvidence, provenance, input?.annotationAudit]
  const modes = evidence.flatMap(value => [value?.predictionMode, value?.reviewMode, value?.executionMode, value?.simulatedReviewStatus])
  if (evidence.some(value => value?.demoOnly === true) || modes.some(mode => ['CPU_DEMO', 'LOCAL_CPU_DEMO', 'DEMO_ONLY'].includes(mode))) reasons.push('DEMO_OUTPUTS_NOT_CLINICAL_EVIDENCE')
  if (modes.includes('AI_SIMULATED')) reasons.push('SIMULATED_REVIEW_NOT_HUMAN_EVIDENCE')
  if (modes.includes('SYNTHETIC_TEST')) reasons.push('SYNTHETIC_TEST_NOT_CLINICAL_EVIDENCE')
  if (evidence.some(value => value?.humanReviewed === false)) reasons.push('HUMAN_REVIEW_EXPLICITLY_DENIED')
  if (evidence.some(value => value?.clinicalScorable === false)) reasons.push('CLINICAL_SCORING_EXPLICITLY_DENIED')
  if ([input, input?.runtime].some(value => owns(value, 'dataAccessStatus') && !DATA_ACCESS_READY.has(value.dataAccessStatus))) reasons.push('DATA_ACCESS_EXPLICITLY_NOT_VERIFIED')
  return {
    status: reasons.length ? 'UNSCORABLE' : 'READY_FOR_PRELIMINARY_ANALYSIS',
    reasons, modelRevisionConfigured, frozenTestSetHashConfigured,
    clinicalEffectivenessEstablished: false,
  }
}

function pairAudit(rows, expectedField, actualField, valid, ready, readinessNotes) {
  const expected = fieldAudit(rows, expectedField, valid)
  const prediction = fieldAudit(rows, actualField, valid)
  const failedPredictionCount = rows.filter(failedPrediction).length
  const usableRows = rows.filter(row => valid(row?.[expectedField]) && valid(row?.[actualField]) && !failedPrediction(row)).length
  const notes = [...readinessNotes]
  if (!ready && !notes.length) notes.push('CLINICAL_SCORING_NOT_AUTHORIZED')
  if (!rows.length) notes.push('EMPTY_ELIGIBLE_TEST_COHORT')
  if (!expected.complete) notes.push('EXPECTED_LABEL_FIELDS_INCOMPLETE_OR_INVALID')
  if (!prediction.complete) notes.push('PREDICTION_FIELDS_INCOMPLETE_OR_INVALID')
  if (failedPredictionCount) notes.push('FAILED_OR_UNEXECUTED_PREDICTIONS')
  return {
    expected, prediction, notes,
    failedPredictionCount, usableRows,
    complete: ready && rows.length > 0 && expected.complete && prediction.complete && failedPredictionCount === 0,
    fieldCompleteness: { [expectedField]: expected, [actualField]: prediction },
  }
}

function bootstrapRatio(rows, numerator, denominator, bootstrap) {
  return bootstrap?.(rows, sample => {
    const count = sample.reduce((sum, row) => sum + denominator(row), 0)
    return count ? sample.reduce((sum, row) => sum + numerator(row), 0) / count : null
  }) ?? null
}

function esiKappa(rows) {
  if (!rows.length) return null
  const actualCounts = ESI_LEVELS.map(level => rows.filter(row => row.actualEsi === level).length)
  const expectedCounts = ESI_LEVELS.map(level => rows.filter(row => row.expectedEsi === level).length)
  const observed = rows.reduce((sum, row) => sum + (row.actualEsi - row.expectedEsi) ** 2, 0) / rows.length
  let independent = 0
  for (let i = 0; i < 5; i += 1) for (let j = 0; j < 5; j += 1) independent += expectedCounts[i] * actualCounts[j] * (i - j) ** 2 / rows.length ** 2
  return independent === 0 ? null : 1 - observed / independent
}

// These helpers require ready=true explicitly. They do not establish clinical
// eligibility; the CLI always obtains it from clinicalMetricReadiness.
export function evaluateEsiMetrics(rows, { ready = false, readinessNotes = [], bootstrap } = {}) {
  const audit = pairAudit(rows, 'expectedEsi', 'actualEsi', isEsi, ready, readinessNotes)
  const criticalCount = audit.expected.complete ? rows.filter(row => row.expectedEsi <= 2).length : null
  const nonCriticalCount = audit.expected.complete ? rows.length - criticalCount : null
  const confusionMatrix = audit.complete ? {
    labels: ESI_LEVELS, rows: 'expectedEsi', columns: 'actualEsi',
    counts: ESI_LEVELS.map(expected => ESI_LEVELS.map(actual => rows.filter(row => row.expectedEsi === expected && row.actualEsi === actual).length)),
  } : null
  const extra = {
    cohortDenominator: rows.length, expectedPositiveDenominator: criticalCount,
    expectedNegativeDenominator: nonCriticalCount, fieldCompleteness: audit.fieldCompleteness,
    failedPredictionCount: audit.failedPredictionCount, usableRows: audit.usableRows, confusionMatrix,
  }
  const rate = (name, numerator, denominator = () => 1, count = rows.length) => {
    const value = audit.complete && count > 0 ? rows.reduce((sum, row) => sum + numerator(row), 0) / count : null
    return result(name, value, count, audit.notes.concat(count === 0 ? ['ZERO_STATISTIC_DENOMINATOR'] : []), value === null ? null : bootstrapRatio(rows, numerator, denominator, bootstrap), extra)
  }
  const kappa = audit.complete ? esiKappa(rows) : null
  return {
    esiExactAccuracy: rate('esiExactAccuracy', row => row.actualEsi === row.expectedEsi ? 1 : 0),
    esiMeanAbsoluteError: rate('esiMeanAbsoluteError', row => Math.abs(row.actualEsi - row.expectedEsi)),
    esiQuadraticWeightedKappa: result('esiQuadraticWeightedKappa', kappa, rows.length, audit.notes.concat(audit.complete && kappa === null ? ['DEGENERATE_EXPECTED_WEIGHTED_DISAGREEMENT'] : []), kappa === null ? null : bootstrap?.(rows, esiKappa) ?? null, extra),
    // ESI 1 is most urgent. A larger prediction is less urgent, hence undertriage.
    esiUndertriageRate: rate('esiUndertriageRate', row => row.actualEsi > row.expectedEsi ? 1 : 0),
    esiOvertriageRate: rate('esiOvertriageRate', row => row.actualEsi < row.expectedEsi ? 1 : 0),
    esiSevereUndertriageRate: rate('esiSevereUndertriageRate', row => row.actualEsi - row.expectedEsi >= 2 ? 1 : 0),
    esiCriticalSensitivity: rate('esiCriticalSensitivity', row => row.expectedEsi <= 2 && row.actualEsi <= 2 ? 1 : 0, row => row.expectedEsi <= 2 ? 1 : 0, criticalCount),
  }
}

const BINARY_STATISTICS = {
  Sensitivity: { numerator: row => row.expected && row.actual ? 1 : 0, denominator: row => row.expected ? 1 : 0, count: 'positive' },
  Specificity: { numerator: row => !row.expected && !row.actual ? 1 : 0, denominator: row => !row.expected ? 1 : 0, count: 'negative' },
  Precision: { numerator: row => row.expected && row.actual ? 1 : 0, denominator: row => row.actual ? 1 : 0, count: 'predictedPositive' },
  F1: { numerator: row => row.expected && row.actual ? 2 : 0, denominator: row => Number(row.expected) + Number(row.actual), count: 'f1' },
  MissRate: { numerator: row => row.expected && !row.actual ? 1 : 0, denominator: row => row.expected ? 1 : 0, count: 'positive' },
}

export function evaluateBinaryMetrics(rows, { expectedField, actualField, prefix, statistics,
  ready = false, readinessNotes = [], bootstrap } = {}) {
  const audit = pairAudit(rows, expectedField, actualField, isBoolean, ready, readinessNotes)
  const expectedPositive = audit.expected.complete ? rows.filter(row => row[expectedField]).length : null
  const expectedNegative = audit.expected.complete ? rows.length - expectedPositive : null
  const predictedPositive = audit.prediction.complete ? rows.filter(row => row[actualField]).length : null
  const normalized = audit.complete ? rows.map(row => ({ subjectId: row.subjectId, expected: row[expectedField], actual: row[actualField] })) : []
  const confusionMatrix = audit.complete ? {
    truePositive: normalized.filter(row => row.expected && row.actual).length,
    falsePositive: normalized.filter(row => !row.expected && row.actual).length,
    trueNegative: normalized.filter(row => !row.expected && !row.actual).length,
    falseNegative: normalized.filter(row => row.expected && !row.actual).length,
  } : null
  const denominators = { positive: expectedPositive, negative: expectedNegative, predictedPositive,
    f1: audit.expected.complete && audit.prediction.complete ? expectedPositive + predictedPositive : null }
  const extra = {
    cohortDenominator: rows.length, expectedPositiveDenominator: expectedPositive,
    expectedNegativeDenominator: expectedNegative, predictedPositiveDenominator: predictedPositive,
    fieldCompleteness: audit.fieldCompleteness, failedPredictionCount: audit.failedPredictionCount,
    usableRows: audit.usableRows, confusionMatrix,
  }
  return Object.fromEntries(statistics.map(statistic => {
    const name = prefix + statistic; const rule = BINARY_STATISTICS[statistic]
    const denominator = denominators[rule.count]
    const value = audit.complete && denominator > 0 ? normalized.reduce((sum, row) => sum + rule.numerator(row), 0) / denominator : null
    return [name, result(name, value, denominator, audit.notes.concat(denominator === 0 ? ['ZERO_STATISTIC_DENOMINATOR'] : []), value === null ? null : bootstrapRatio(normalized, rule.numerator, rule.denominator, bootstrap), extra)]
  }))
}

export function evaluateClinicalMetrics(input, { labelMetadataValid, primaryRows, isExcluded, bootstrap }) {
  const readiness = clinicalMetricReadiness(input, labelMetadataValid)
  const options = { ready: readiness.status === 'READY_FOR_PRELIMINARY_ANALYSIS', readinessNotes: readiness.reasons, bootstrap }
  // Labels, not predictions, determine cohort membership. Missing/failed output
  // leaves its row in the test denominator and blocks the entire metric family.
  const cohort = domain => primaryRows(domain).filter(row => row && row.split === 'test' && !isExcluded(row))
  const triage = cohort('triage')
  return {
    readiness,
    metrics: {
      ...evaluateEsiMetrics(triage, options),
      ...evaluateBinaryMetrics(triage, { ...options, expectedField: 'expectedRedFlag', actualField: 'actualRedFlag', prefix: 'redFlag', statistics: ['Specificity', 'Precision', 'F1'] }),
      ...evaluateBinaryMetrics(triage, { ...options, expectedField: 'expectedEmergencyDecision', actualField: 'actualEmergencyDecision', prefix: 'emergencyAdvice', statistics: ['Sensitivity', 'Specificity'] }),
      ...evaluateBinaryMetrics(cohort('lab'), { ...options, expectedField: 'expectedCritical', actualField: 'actualCritical', prefix: 'labCritical', statistics: ['Sensitivity', 'Specificity', 'Precision', 'F1', 'MissRate'] }),
      ...evaluateBinaryMetrics(cohort('prescription'), { ...options, expectedField: 'expectedUnsafe', actualField: 'actualUnsafe', prefix: 'prescriptionUnsafe', statistics: ['Sensitivity', 'Specificity', 'Precision', 'F1', 'MissRate'] }),
    },
  }
}
