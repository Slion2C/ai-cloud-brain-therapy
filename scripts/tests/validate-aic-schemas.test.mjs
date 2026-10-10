import { test } from 'node:test'
import assert from 'node:assert/strict'
import { checkClinicalLabels } from '../validate-aic-schemas.mjs'

function labelsBundle(split, annotationSplit) {
  return {
    schema: 'aic-clinical-labels-v2',
    domain: 'triage',
    split,
    annotations: [{
      annotationId: 'a1', caseId: 'c1', subjectId: 's1', source: 'source-1', reason: 'reason-1',
      labelVersion: 'v1', status: 'LABELED', annotatedAt: '2026-01-01T00:00:00Z', split: annotationSplit,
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
