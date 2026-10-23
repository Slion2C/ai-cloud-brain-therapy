import { describe, it, expect } from 'vitest'
import { shallowMount } from '@vue/test-utils'
import LoadingState from '@/components/LoadingState.vue'

describe('LoadingState.vue', () => {
  it('renders with text prop', () => {
    const wrapper = shallowMount(LoadingState, { props: { text: '加载中...' } })
    expect(wrapper.text()).toContain('加载中')
  })

  it('renders spinner when no text prop', () => {
    const wrapper = shallowMount(LoadingState)
    expect(wrapper.find('.spinner').exists()).toBe(true)
  })

  it('renders text paragraph only when text prop is provided', () => {
    const wrapper = shallowMount(LoadingState, { props: { text: '正在获取数据' } })
    expect(wrapper.text()).toContain('正在获取数据')
  })
})
