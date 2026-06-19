import { onMounted, onUnmounted } from 'vue'

/**
 * 滚动揭示 composable
 * 给所有 .reveal 元素加上 IntersectionObserver,进入视口时加 .in class
 */
export function useReveal(rootRef) {
  let observer = null

  onMounted(() => {
    const root = rootRef?.value ?? document
    const targets = root.querySelectorAll('.reveal')
    if (!targets.length) return

    observer = new IntersectionObserver(
      (entries) => {
        entries.forEach((entry) => {
          if (entry.isIntersecting) {
            entry.target.classList.add('in')
            observer.unobserve(entry.target)
          }
        })
      },
      { threshold: 0.15, rootMargin: '0px 0px -8% 0px' }
    )

    targets.forEach((el, i) => {
      // 同一章节内交错延迟,跨章节不累加
      const delay = (i % 4) * 0.08
      el.style.transitionDelay = `${delay}s`
      observer.observe(el)
    })
  })

  onUnmounted(() => {
    observer?.disconnect()
  })
}
