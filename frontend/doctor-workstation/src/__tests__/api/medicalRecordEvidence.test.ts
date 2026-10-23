import { describe, expect, it } from 'vitest'
import { getMockHandler } from '@/api/mockHandlers'

describe('medical record AI mock evidence contract', () => {
  it('returns a review-required evidence summary instead of an unsupported green state', async () => {
    const handler = getMockHandler('POST', '/api/medical-record/generate')
    expect(handler).toBeDefined()
    const result = await handler!({ consultationId: 42 })
    expect(result.data.evidenceSummary).toMatchObject({
      gate: 'REVIEW_REQUIRED',
      evidenceMode: 'MIXED',
      validSourceCount: 0,
      reasonCodes: ['SOURCE_TRACE_UNAVAILABLE'],
      traceId: 'medical-record-42',
    })
  })
})
