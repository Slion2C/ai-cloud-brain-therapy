import { describe, it, expect } from 'vitest'
import { shallowMount } from '@vue/test-utils'
import TheFooter from '@/components/TheFooter.vue'

describe('TheFooter.vue', () => {
  it('renders', () => {
    const wrapper = shallowMount(TheFooter)
    expect(wrapper.exists()).toBe(true)
  })

  it('renders text content', () => {
    const wrapper = shallowMount(TheFooter)
    expect(wrapper.text().length).toBeGreaterThan(0)
  })
})
