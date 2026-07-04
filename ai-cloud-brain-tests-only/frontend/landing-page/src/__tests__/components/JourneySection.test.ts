import { describe, it, expect } from 'vitest'
import { shallowMount } from '@vue/test-utils'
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
})
