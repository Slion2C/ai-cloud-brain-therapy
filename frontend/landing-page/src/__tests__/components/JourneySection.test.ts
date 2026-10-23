import { describe, it, expect } from 'vitest'
import { shallowMount } from '@vue/test-utils'
import { nextTick } from 'vue'
import JourneySection from '@/components/JourneySection.vue'

describe('JourneySection.vue', () => {
  it('renders', () => {
    const wrapper = shallowMount(JourneySection)
    expect(wrapper.exists()).toBe(true)
  })

  it('renders text content', () => {
    const wrapper = shallowMount(JourneySection)
    expect(wrapper.text().length).toBeGreaterThan(0)
  })

  it('shows the real care phases and product routes', () => {
    const wrapper = shallowMount(JourneySection)
    const text = wrapper.text()
    expect(text).toContain('患者问诊')
    expect(text).toContain('AI 分诊')
    expect(text).toContain('/triage')
    expect(text).toContain('/registration')
    expect(text).toContain('/workbench')
    expect(text).toContain('/prescription-review')
    expect(wrapper.findAll('article.stage')).toHaveLength(4)
  })

  it('lets keyboard users move the active phase with the visible controls', async () => {
    const wrapper = shallowMount(JourneySection)
    const jumpButtons = wrapper.findAll('button.scene-jump')
    expect(jumpButtons).toHaveLength(4)
    await jumpButtons[2].trigger('click')
    await nextTick()
    expect(wrapper.findAll('article.stage')[2].classes()).toContain('active')
  })
})
