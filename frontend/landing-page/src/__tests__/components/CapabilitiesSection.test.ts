import { describe, it, expect } from 'vitest'
import { shallowMount } from '@vue/test-utils'
import CapabilitiesSection from '@/components/CapabilitiesSection.vue'

describe('CapabilitiesSection.vue', () => {
  it('renders', () => {
    const wrapper = shallowMount(CapabilitiesSection)
    expect(wrapper.exists()).toBe(true)
  })

  it('renders text content', () => {
    const wrapper = shallowMount(CapabilitiesSection)
    expect(wrapper.text().length).toBeGreaterThan(0)
  })
})
