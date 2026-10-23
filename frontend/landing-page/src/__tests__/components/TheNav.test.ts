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

  it('uses in-page role entry actions instead of hard-coded app links', () => {
    const wrapper = shallowMount(TheNav)
    expect(wrapper.find('a[data-role="patient"]').attributes('href')).toBe('#access')
    expect(wrapper.find('a[data-role="doctor"]').attributes('href')).toBe('#access')
    expect(wrapper.findAll('a[target="_blank"]').length).toBe(0)
    expect(wrapper.html()).not.toContain('localhost')
  })
})
