import { describe, expect, it } from 'vitest'
import { shallowMount } from '@vue/test-utils'
import TrainingPreviewSection from '@/components/TrainingPreviewSection.vue'

describe('TrainingPreviewSection.vue', () => {
  it('keeps teaching separate from the clinical journey', () => {
    const wrapper = shallowMount(TrainingPreviewSection)
    expect(wrapper.find('#training-preview').exists()).toBe(true)
    expect(wrapper.text()).toContain('患者授权')
    expect(wrapper.text()).toContain('发布实训')
    expect(wrapper.text()).toContain('/training/staged/:id')
    expect(wrapper.text()).not.toContain('患者姓名')
  })
})
