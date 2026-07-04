import { describe, it, expect } from 'vitest'
import { shallowMount } from '@vue/test-utils'
import TheNav from '@/components/TheNav.vue'

describe('TheNav.vue', () => {
  it('renders', () => {
    const wrapper = shallowMount(TheNav)
    expect(wrapper.exists()).toBe(true)
  })

  it('renders text content', () => {
    const wrapper = shallowMount(TheNav)
    expect(wrapper.text().length).toBeGreaterThan(0)
  })
})
