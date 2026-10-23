import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'

// The directive uses IntersectionObserver via `new`. We save the callbacks
// so tests can manually trigger them.
let intersectionCallback: Function
let observeFn: ReturnType<typeof vi.fn>
let unobserveFn: ReturnType<typeof vi.fn>

beforeEach(() => {
  observeFn = vi.fn()
  unobserveFn = vi.fn()
  intersectionCallback = () => {}

  vi.stubGlobal('IntersectionObserver', function(cb: Function) {
    intersectionCallback = cb
    return { observe: observeFn, unobserve: unobserveFn }
  } as any)
})

afterEach(() => {
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

describe('animate directive', () => {
  it('exports default with mounted and unmounted', async () => {
    const mod = await import('@/directives/animate')
    expect(mod.default).toBeDefined()
    expect(typeof mod.default.mounted).toBe('function')
    expect(typeof mod.default.unmounted).toBe('function')
  })

  it('mounted with no modifiers sets up animation', async () => {
    const mod = await import('@/directives/animate')
    const el = document.createElement('div')
    mod.default.mounted(el, { modifiers: {} })
    expect(el.style.opacity).toBe('0')
    expect(el.style.transform).toContain('translateY')
    expect(el.style.transition).toContain('opacity')
    expect(observeFn).toHaveBeenCalledWith(el)
  })

  it('mounted with left modifier', async () => {
    const mod = await import('@/directives/animate')
    const el = document.createElement('div')
    mod.default.mounted(el, { modifiers: { left: true } })
    expect(el.style.transform).toContain('translateX(-28px)')
  })

  it('mounted with right modifier', async () => {
    const mod = await import('@/directives/animate')
    const el = document.createElement('div')
    mod.default.mounted(el, { modifiers: { right: true } })
    expect(el.style.transform).toContain('translateX(28px)')
  })

  it('mounted with scale modifier', async () => {
    const mod = await import('@/directives/animate')
    const el = document.createElement('div')
    mod.default.mounted(el, { modifiers: { scale: true } })
    expect(el.style.transform).toContain('scale(0.96)')
  })

  it('mounted stores observer on element', async () => {
    const mod = await import('@/directives/animate')
    const el = document.createElement('div')
    mod.default.mounted(el, { modifiers: {} })
    expect((el as any).__animateObserver).toBeDefined()
  })

  it('observer callback sets styles when intersecting', async () => {
    const mod = await import('@/directives/animate')
    const el = document.createElement('div')
    el.style.opacity = '0'
    el.style.transform = 'translateY(28px)'
    mod.default.mounted(el, { modifiers: {} })

    intersectionCallback([{ isIntersecting: true, target: el }])

    expect(el.style.opacity).toBe('1')
    expect(el.style.transform).toContain('translateY(0)')
    expect(unobserveFn).toHaveBeenCalledWith(el)
  })

  it('observer callback does nothing when not intersecting', async () => {
    const mod = await import('@/directives/animate')
    const el = document.createElement('div')
    el.style.opacity = '0'
    mod.default.mounted(el, { modifiers: {} })

    intersectionCallback([{ isIntersecting: false, target: el }])

    // Styles should NOT change
    expect(el.style.opacity).toBe('0')
  })

  it('unmounted cleans up observer', async () => {
    const mod = await import('@/directives/animate')
    const el = document.createElement('div')
    ;(el as any).__animateObserver = { unobserve: unobserveFn }
    mod.default.unmounted(el)
    expect(unobserveFn).toHaveBeenCalledWith(el)
  })

  it('unmounted without observer does not throw', async () => {
    const mod = await import('@/directives/animate')
    expect(() => mod.default.unmounted(document.createElement('div'))).not.toThrow()
  })
})
