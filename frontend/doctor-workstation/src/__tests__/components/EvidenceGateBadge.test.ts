import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import EvidenceGateBadge from '@/components/EvidenceGateBadge.vue'

describe('EvidenceGateBadge claim provenance', () => {
  it('shows claim source, version and review state without exposing patient text', () => {
    const wrapper = mount(EvidenceGateBadge, {
      props: {
        summary: {
          gate: 'REVIEW_REQUIRED', evidenceMode: 'VISION', claimCount: 1,
          supportedClaimCount: 1, validSourceCount: 0, conflict: false,
          reasonCodes: ['SOURCE_NOT_MEDICALLY_REVIEWED'], traceId: 'trace-1',
        },
        claims: [{
          claimId: 'finding-1-1', claimType: 'IMAGING_FINDING', claimText: '左肺结节样密度影',
          sourceId: 'attachment-8:3', sourceVersion: 'etag-v2', reviewStatus: 'PENDING_REVIEW',
          supportStatus: 'DIRECTLY_SUPPORTED', conflictType: 'NONE',
        }],
      },
    })

    expect(wrapper.text()).toContain('展开声明级证据（1 条）')
    const details = wrapper.find('details')
    expect(details.text()).toContain('左肺结节样密度影')
    expect(details.text()).toContain('attachment-8:3')
    expect(details.text()).toContain('etag-v2')
    expect(details.text()).toContain('待审核')
    expect(details.text()).not.toContain('患者姓名')
  })

  it('keeps repeated logical claim ids as separate evidence edges', () => {
    const wrapper = mount(EvidenceGateBadge, {
      props: {
        summary: {
          gate: 'READY_FOR_REVIEW', evidenceMode: 'RAG', claimCount: 1,
          supportedClaimCount: 1, validSourceCount: 2, conflict: false,
          reasonCodes: [], traceId: 'trace-2',
        },
        claims: [
          { claimId: 'lab-interpretation', claimType: 'LAB_INTERPRETATION', claimText: '白细胞升高', sourceId: 'lab-a', sourceVersion: 'v1', reviewStatus: 'REVIEWED', supportStatus: 'DIRECTLY_SUPPORTED', conflictType: 'NONE' },
          { claimId: 'lab-interpretation', claimType: 'LAB_INTERPRETATION', claimText: '白细胞升高', sourceId: 'lab-b', sourceVersion: 'v1', reviewStatus: 'REVIEWED', supportStatus: 'DIRECTLY_SUPPORTED', conflictType: 'NONE' },
        ],
      },
    })

    expect(wrapper.findAll('.claim-item')).toHaveLength(2)
    expect(wrapper.text()).toContain('lab-a')
    expect(wrapper.text()).toContain('lab-b')
    expect(wrapper.text()).toContain('已支持')
  })
})
