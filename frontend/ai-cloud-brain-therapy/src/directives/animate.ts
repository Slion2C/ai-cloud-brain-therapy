import type { Directive } from 'vue'

/* ═══════════════════════════════════════════════════════════════
   v-animate — 滚动进入视口时触发入场动画
   用法: <div v-animate>...</div>
   可选修饰符: v-animate:left, v-animate:right, v-animate:scale
   ═══════════════════════════════════════════════════════════════ */
type AnimateBinding = { modifiers?: Record<string, boolean> }

const animate = {
  mounted(el: HTMLElement, binding: AnimateBinding) {
    const dir = binding.modifiers?.left ? 'left'
              : binding.modifiers?.right ? 'right'
              : binding.modifiers?.scale ? 'scale'
              : 'up'

    el.style.opacity = '0'
    if (dir === 'up') el.style.transform = 'translateY(28px)'
    else if (dir === 'left') el.style.transform = 'translateX(-28px)'
    else if (dir === 'right') el.style.transform = 'translateX(28px)'
    else if (dir === 'scale') el.style.transform = 'scale(0.96)'

    el.style.transition =
      'opacity 0.55s cubic-bezier(0.25, 0.75, 0.5, 1), transform 0.55s cubic-bezier(0.25, 0.75, 0.5, 1)'

    const observer = new IntersectionObserver(
      ([entry]) => {
        if (entry.isIntersecting) {
          el.style.opacity = '1'
          el.style.transform = 'translateY(0) translateX(0) scale(1)'
          observer.unobserve(el)
        }
      },
      { threshold: 0.08 },
    )

    observer.observe(el)
    ;(el as any).__animateObserver = observer
  },

  unmounted(el: HTMLElement) {
    if ((el as any).__animateObserver) {
      ;(el as any).__animateObserver.unobserve(el)
    }
  },
} as unknown as Directive<HTMLElement, void> & {
  mounted: (el: HTMLElement, binding: AnimateBinding) => void
  unmounted: (el: HTMLElement) => void
}

export default animate
