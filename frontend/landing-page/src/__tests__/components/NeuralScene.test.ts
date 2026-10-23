import { afterEach, describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import NeuralScene from '@/components/NeuralScene.vue'

describe('NeuralScene.vue', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('uses the lightweight static fallback on small screens', () => {
    vi.stubGlobal('matchMedia', (query: string) => ({
      matches: query.includes('max-width'),
      media: query,
      onchange: null,
      addListener: () => {},
      removeListener: () => {},
      addEventListener: () => {},
      removeEventListener: () => {},
      dispatchEvent: () => false,
    }))

    const wrapper = mount(NeuralScene)
    expect(wrapper.find('.neural-scene').classes()).toContain('static')
    expect(wrapper.find('.neural-scene').attributes('aria-hidden')).toBe('true')
  })

  it('labels the medical evidence inputs, AI gate, and safe outputs', () => {
    const wrapper = mount(NeuralScene)
    const text = wrapper.text()

    expect(text).toContain('症状')
    expect(text).toContain('医学影像')
    expect(text).toContain('检验结果')
    expect(text).toContain('医生确认')
    expect(text).toContain('AI + EVIDENCE')
    expect(text).toContain('分诊建议')
    expect(text).toContain('处方审核')
    expect(text).toContain('教学实训')
  })
})
