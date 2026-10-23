import { describe, it, expect } from 'vitest'
import { shallowMount } from '@vue/test-utils'
import HeroSection from '@/components/HeroSection.vue'

describe('HeroSection.vue', () => {
  it('renders', () => {
    const wrapper = shallowMount(HeroSection)
    expect(wrapper.exists()).toBe(true)
  })

  it('renders text content', () => {
    const wrapper = shallowMount(HeroSection)
    expect(wrapper.text().length).toBeGreaterThan(0)
  })

  it('states the patient to doctor workflow in the first frame', () => {
    const wrapper = shallowMount(HeroSection)
    expect(wrapper.find('#hero-title').text()).toContain('患者问诊')
    expect(wrapper.find('#hero-title').text()).toContain('医生确认')
    expect(wrapper.text()).toContain('所有 AI 建议都留有依据')
    expect(wrapper.find('[data-role="patient"]').exists()).toBe(true)
    expect(wrapper.find('[data-role="doctor"]').exists()).toBe(true)
  })

  it('keeps the Three.js clinical scene out of the homepage hero', () => {
    const wrapper = shallowMount(HeroSection)
    expect(wrapper.findComponent({ name: 'NeuralScene' }).exists()).toBe(false)
  })
})
