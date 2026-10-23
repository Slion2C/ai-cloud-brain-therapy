import { describe, it, expect } from 'vitest'
import { shallowMount } from '@vue/test-utils'
import CtaSection from '@/components/CtaSection.vue'

describe('CtaSection.vue', () => {
  it('renders', () => {
    const wrapper = shallowMount(CtaSection)
    expect(wrapper.exists()).toBe(true)
  })

  it('renders text content', () => {
    const wrapper = shallowMount(CtaSection)
    expect(wrapper.text().length).toBeGreaterThan(0)
  })
})
