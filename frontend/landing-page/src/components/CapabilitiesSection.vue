<template>
  <section id="capabilities" class="capabilities" aria-labelledby="capabilities-title">
    <div class="wrap">
      <div class="head reveal">
        <span class="eyebrow">
          <span class="eyebrow-dot"></span>
          三大 AI 能力支柱
        </span>
        <h2 id="capabilities-title" class="section-title">
          支撑旅程的 · 是这些能力
        </h2>
      </div>

      <div class="cards">
        <article v-for="(cap, i) in capabilities" :key="i" class="card reveal">
          <div class="card-icon" :style="{ background: cap.bg, color: cap.fg }" aria-hidden="true">
            <component :is="cap.icon" />
          </div>
          <div class="card-num">{{ cap.num }}</div>
          <h3 class="card-title">{{ cap.title }}</h3>
          <p class="card-desc">{{ cap.desc }}</p>
        </article>
      </div>
    </div>
  </section>
</template>

<script setup>
import { h } from 'vue'

// 用 h() 函数生成内联 SVG icon(无外部依赖)
const ChatIcon = () => h('svg', { width: 24, height: 24, viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor', 'stroke-width': 1.8, 'stroke-linecap': 'round', 'stroke-linejoin': 'round' }, [
  h('path', { d: 'M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z' })
])
const DocIcon = () => h('svg', { width: 24, height: 24, viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor', 'stroke-width': 1.8, 'stroke-linecap': 'round', 'stroke-linejoin': 'round' }, [
  h('path', { d: 'M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z' }),
  h('path', { d: 'M14 2v6h6' }),
  h('path', { d: 'M9 13h6M9 17h4' })
])
const ShieldIcon = () => h('svg', { width: 24, height: 24, viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor', 'stroke-width': 1.8, 'stroke-linecap': 'round', 'stroke-linejoin': 'round' }, [
  h('path', { d: 'M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z' }),
  h('path', { d: 'm9 12 2 2 4-4' })
])

const capabilities = [
  {
    icon: ChatIcon,
    num: '1 分钟',
    title: '智能分诊',
    desc: '平均 1 分钟完成 AI 问诊,精准推荐科室与医生。',
    bg: 'var(--coral-tint)',
    fg: 'var(--coral)'
  },
  {
    icon: DocIcon,
    num: '100%',
    title: 'AI 病历',
    desc: '1 次就诊自动生成结构化病历,患者与医生双端可查。',
    bg: 'var(--coral-tint)',
    fg: 'var(--coral)'
  },
  {
    icon: ShieldIcon,
    num: '24/7',
    title: 'AI 处方',
    desc: '用药风险实时拦截,守护每一次处方安全。',
    bg: 'var(--coral-tint)',
    fg: 'var(--coral)'
  }
]
</script>

<style scoped>
.capabilities {
  padding: 120px 0;
  background: var(--bg-cream-deep);
}

.head {
  text-align: center;
  margin-bottom: 60px;
}
.eyebrow {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 0.78rem;
  font-weight: 600;
  letter-spacing: 0.14em;
  text-transform: uppercase;
  color: var(--coral);
  margin-bottom: 18px;
}
.eyebrow-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--coral);
}
.section-title {
  font-size: clamp(2.2rem, 4.5vw, 3.6rem);
  font-weight: 700;
  line-height: 1.1;
  letter-spacing: -0.03em;
  color: var(--ink);
}

.cards {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 24px;
}

.card {
  background: var(--bg-white);
  border: 1px solid var(--ink-line);
  border-radius: var(--radius-md);
  padding: 36px 28px 30px;
  transition: all 0.4s var(--ease);
  min-height: 280px;
  display: flex;
  flex-direction: column;
}
.card:hover {
  transform: translateY(-4px);
  box-shadow: var(--shadow-md);
}

.card-icon {
  width: 52px;
  height: 52px;
  border-radius: 14px;
  display: grid;
  place-items: center;
  margin-bottom: 24px;
}

.card-num {
  font-size: 2.4rem;
  font-weight: 800;
  color: var(--coral);
  letter-spacing: -0.02em;
  line-height: 1;
  margin-bottom: 12px;
}

.card-title {
  font-size: 1.25rem;
  font-weight: 700;
  color: var(--ink);
  margin-bottom: 10px;
}

.card-desc {
  font-size: 0.95rem;
  color: var(--ink-soft);
  line-height: 1.6;
  margin-top: auto;
}

@media (max-width: 980px) {
  .cards { grid-template-columns: 1fr; }
}
</style>