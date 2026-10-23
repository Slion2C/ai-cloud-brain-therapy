import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import OrderItemPicker from '@/components/training/OrderItemPicker.vue'
import type { OrderOption, OrderPick } from '@/types/training'

const options: OrderOption[] = [
  { code: 'EXAM:3', kind: 'EXAM', name: '胸部CT', category: '影像' },
  { code: 'LAB:5', kind: 'LAB', name: '血常规', category: '血液' },
]

describe('OrderItemPicker', () => {
  it('groups by kind and category, filters by search, and emits picks with reasons', async () => {
    const wrapper = mount(OrderItemPicker, { props: { options, modelValue: [] as OrderPick[] } })
    expect(wrapper.findAll('h4').map(h => h.text())).toEqual(['检查 · 影像', '检验 · 血液'])

    await wrapper.find('input[type=search]').setValue('血')
    expect(wrapper.text()).not.toContain('胸部CT')
    await wrapper.find('input[type=search]').setValue('')

    await wrapper.findAll('input[type=checkbox]')[0].trigger('change')
    expect(wrapper.emitted('update:modelValue')![0][0]).toEqual([{ code: 'EXAM:3', reason: null }])

    await wrapper.setProps({ modelValue: [{ code: 'EXAM:3', reason: null }] })
    expect(wrapper.text()).toContain('已选 1 项')
    const cards = wrapper.findAll('li')
    expect(cards.map(c => c.classes('picked'))).toEqual([true, false])
    // The reason box sits inside the picked card, not somewhere else in the list.
    expect(cards[0].find('input.reason').exists()).toBe(true)
    expect(cards[1].find('input.reason').exists()).toBe(false)
    await wrapper.find('input.reason').setValue('看肺部')
    const emitted = wrapper.emitted('update:modelValue')!
    expect(emitted[emitted.length - 1][0]).toEqual([{ code: 'EXAM:3', reason: '看肺部' }])
  })
})
