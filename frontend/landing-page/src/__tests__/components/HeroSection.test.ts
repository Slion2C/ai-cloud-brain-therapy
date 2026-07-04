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
})
