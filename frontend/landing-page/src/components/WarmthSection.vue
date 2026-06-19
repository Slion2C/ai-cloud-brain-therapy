<template>
  <section id="warmth" class="warmth" aria-labelledby="warmth-title">
    <div class="wrap">
      <div class="head reveal">
        <span class="eyebrow">
          <span class="eyebrow-dot"></span>
          不止是工具 · 是 24h 的陪伴
        </span>
        <h2 id="warmth-title" class="section-title">
          三件让我们<br />能说"温暖"的事
        </h2>
      </div>

      <div class="cards">
        <article v-for="(w, i) in warmths" :key="i" class="card reveal">
          <div class="card-icon" aria-hidden="true">
            <component :is="w.icon" />
          </div>
          <h3 class="card-title">{{ w.title }}</h3>
          <p class="card-desc">{{ w.desc }}</p>
          <ul class="card-list">
            <li v-for="(p, j) in w.points" :key="j">
              <span class="list-dot"></span>
              {{ p }}
            </li>
          </ul>
        </article>
      </div>
    </div>
  </section>
</template>

<script setup>
import { h } from 'vue'

const ClockIcon = () => h('svg', { width: 22, height: 22, viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor', 'stroke-width': 1.8, 'stroke-linecap': 'round', 'stroke-linejoin': 'round' }, [
  h('circle', { cx: 12, cy: 12, r: 9 }),
  h('path', { d: 'M12 7v5l3 2' })
])
const PillIcon = () => h('svg', { width: 22, height: 22, viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor', 'stroke-width': 1.8, 'stroke-linecap': 'round', 'stroke-linejoin': 'round' }, [
  h('path', { d: 'M10.5 20.5a7 7 0 0 1-7-7L10.5 6.5a7 7 0 0 1 7 7z' }),
  h('path', { d: 'M8.5 8.5l7 7' })
])
const LockIcon = () => h('svg', { width: 22, height: 22, viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor', 'stroke-width': 1.8, 'stroke-linecap': 'round', 'stroke-linejoin': 'round' }, [
  h('rect', { x: 3, y: 11, width: 18, height: 11, rx: 2 }),
  h('path', { d: 'M7 11V7a5 5 0 0 1 10 0v4' })
])

const warmths = [
  {
    icon: ClockIcon,
    title: '24h 复诊提醒',
    desc: '从到号到复诊,主动通知陪伴你走完每一步。',
    points: ['到号前 30 分钟提醒', '用药定时推送', '复诊主动回访', '饮食运动建议']
  },
  {
    icon: PillIcon,
    title: '用药风险拦截',
    desc: 'AI 实时审核处方,把风险用药挡在医生决策之前。',
    points: ['配伍禁忌检测', '剂量安全校验', '过敏史联动', '风险实时弹窗']
  },
  {
    icon: LockIcon,
    title: '隐私本地计算',
    desc: '数据不上传云端,模型本地推理,让诊疗回到患者手中。',
    points: ['数据不出本地', '模型本地推理', '端到端加密', '匿名化处理']
  }
]
</script>

<style scoped>
.warmth {
  padding: 120px 0;
  background: var(--bg-cream);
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
  background: var(--bg-cream-deep);
  border: 1px solid var(--ink-line);
  border-radius: var(--radius-md);
  padding: 36px 28px 30px;
  transition: all 0.4s var(--ease);
}
.card:hover {
  transform: translateY(-4px);
  box-shadow: var(--shadow-md);
  background: var(--bg-white);
}

.card-icon {
  width: 48px;
  height: 48px;
  border-radius: 12px;
  background: var(--coral-tint);
  color: var(--coral);
  display: grid;
  place-items: center;
  margin-bottom: 20px;
}

.card-title {
  font-size: 1.3rem;
  font-weight: 700;
  color: var(--ink);
  margin-bottom: 10px;
}

.card-desc {
  font-size: 0.95rem;
  color: var(--ink-soft);
  line-height: 1.6;
  margin-bottom: 18px;
}

.card-list {
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.card-list li {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 0.88rem;
  color: var(--ink);
}
.list-dot {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: var(--coral);
  flex-shrink: 0;
}

@media (max-width: 980px) {
  .cards { grid-template-columns: 1fr; }
}
</style>