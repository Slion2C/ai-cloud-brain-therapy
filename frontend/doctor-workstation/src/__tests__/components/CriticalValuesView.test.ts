import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import type { LabCriticalEvent } from '@/api/client'

const api = vi.hoisted(() => ({ fetchLabCriticalValues: vi.fn(), ackLabCriticalValue: vi.fn() }))
vi.mock('@/api/client', () => api)

import CriticalValuesView from '@/views/CriticalValuesView.vue'

const event = (id: number, extra: Partial<LabCriticalEvent> = {}): LabCriticalEvent => ({
  id, labResultId: 10 + id, labOrderId: 20 + id, patientId: 1, patientName: '患者甲', itemName: '电解质',
  indicatorName: '血钾', value: '6.8', unit: 'mmol/L', direction: 'HIGH', threshold: '≥6.5',
  status: 'OPEN', createdAt: '2026-10-01T09:00:00', ackedAt: null, ackNote: null, ...extra,
})

describe('CriticalValuesView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    api.fetchLabCriticalValues.mockResolvedValue([event(1), event(2, { status: 'ACKED', ackedAt: '2026-10-01T09:10:00', ackNote: '已通知患者返院' })])
  })

  it('lists open critical values first and shows the value against the threshold', async () => {
    const w = mount(CriticalValuesView)
    await flushPromises()
    expect(api.fetchLabCriticalValues).toHaveBeenCalledWith('ALL')
    expect(w.findAll('[role=tab]').map(t => t.text())).toEqual(['待确认1', '全部2'])
    const items = w.findAll('.item')
    expect(items).toHaveLength(1)
    expect(items[0].text()).toContain('血钾 6.8 mmol/L')
    expect(items[0].text()).toContain('高于危急值（≥6.5）')
    await w.findAll('[role=tab]')[1].trigger('click')
    expect(w.findAll('.item')).toHaveLength(2)
    expect(w.text()).toContain('处置说明：已通知患者返院')
  })

  it('needs a note to acknowledge and updates the row', async () => {
    const w = mount(CriticalValuesView)
    await flushPromises()
    const submit = w.find('.ack button')
    expect(submit.attributes('disabled')).toBeDefined()
    await w.find('#ack-1').setValue('已电话通知，安排急诊复查')
    api.ackLabCriticalValue.mockResolvedValue(event(1, { status: 'ACKED', ackedAt: '2026-10-01T09:20:00', ackNote: '已电话通知，安排急诊复查' }))
    await w.find('.ack').trigger('submit')
    await flushPromises()
    expect(api.ackLabCriticalValue).toHaveBeenCalledWith(1, '已电话通知，安排急诊复查')
    expect(w.text()).toContain('没有待确认的危急值')
    expect(w.findAll('[role=tab]')[0].text()).toBe('待确认0')
  })

  it('shows a server error', async () => {
    const w = mount(CriticalValuesView)
    await flushPromises()
    await w.find('#ack-1').setValue('x')
    api.ackLabCriticalValue.mockRejectedValue(new Error('危急值不存在、已确认或不属于您的检验申请'))
    await w.find('.ack').trigger('submit')
    await flushPromises()
    expect(w.find('[role=alert]').text()).toContain('已确认或不属于您')
  })
})
