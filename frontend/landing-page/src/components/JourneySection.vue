<template>
  <section id="journey" ref="sectionRef" class="journey" aria-labelledby="journey-title">
    <div class="journey-head">
      <div class="wrap">
        <h2 id="journey-title" class="section-title">
          一次完整的就诊 · 由 AI 贯穿始终
        </h2>
        <p class="section-sub">
          从分诊到复诊,每一步都有 AI 陪伴,而你只需安心。
        </p>
      </div>
    </div>

    <div class="journey-sticky">
      <div class="journey-stage-wrapper">
        <div class="journey-slider" :class="{ snapping }" :style="sliderStyle">
          <div
            v-for="(stage, i) in stages"
            :key="i"
            class="stage"
            :class="{
              active: currentIndex === i,
              prev: currentIndex - 1 === i,
              next: currentIndex + 1 === i,
              far: Math.abs(currentIndex - i) >= 2
            }"
            :style="{ transitionDelay: `${Math.abs(currentIndex - i) * 0.06}s` }"
          >
            <div class="stage-inner wrap">
              <div class="stage-text">
                <h3 class="stage-title">{{ stage.title }}</h3>
                <p class="stage-desc">{{ stage.desc }}</p>
                <ul class="stage-points">
                  <li v-for="(point, j) in stage.points" :key="j" :style="{ transitionDelay: `${0.3 + j * 0.1}s` }">{{ point }}</li>
                </ul>
              </div>
              <div class="stage-mockup">
                <DeviceMockup :type="stage.type" :scene="stage.scene" />
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  </section>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted } from 'vue'
import DeviceMockup from './DeviceMockup.vue'

const sectionRef = ref(null)
const currentIndex = ref(0)
const isSnapping = ref(false)
let ticking = false
let scrollTimer = null

const stages = [
  {
    title: 'AI 智能问诊',
    desc: '1 分钟对话,AI 自动识别症状,给出科室与医生推荐,告别盲目就医。',
    points: [ '智能对话 · 平均 1 分钟完成', '科室推荐 · 基于症状匹配', '挂号引导 · 一键进入下一步' ],
    type: 'phone', scene: 'triage'
  },
  {
    title: '一键预约挂号',
    desc: '医生档期、24h 自由预约、到号前 30 分钟提醒,把控就诊节奏。',
    points: [ '医生档期 · 实时查看可用时间', '到号提醒 · 提前 30 分钟通知', '改签退号 · 灵活处理突发情况' ],
    type: 'phone', scene: 'register'
  },
  {
    title: 'AI 辅助诊疗',
    desc: '医生端 AI 实时生成结构化病历、审核处方风险,让医生专注判断。',
    points: [ '语音病历 · 自动结构化整理', 'AI 处方审核 · 拦截风险用药', '知识库联动 · 临床决策参考' ],
    type: 'desktop', scene: 'consult'
  },
  {
    title: '复诊全程陪伴',
    desc: '用药提醒、复诊关怀、饮食与运动建议,24h 陪你走过每一次康复。',
    points: [ '用药提醒 · 按时按量不遗漏', '复诊关怀 · 24h 主动回访', '生活建议 · 饮食运动个性化' ],
    type: 'phone', scene: 'review'
  }
]

const sliderStyle = computed(() => ({
  transform: `translateY(-${currentIndex.value * 100}vh)`
}))

function handleScroll() {
  if (!sectionRef.value) return
  if (!ticking) {
    requestAnimationFrame(() => {
      const rect = sectionRef.value.getBoundingClientRect()
      const sectionHeight = sectionRef.value.offsetHeight
      const scrollRange = sectionHeight - window.innerHeight
      if (scrollRange <= 0) { ticking = false; return }

      const rawProgress = -rect.top / scrollRange
      const progress = Math.max(0, Math.min(1, rawProgress))
      const idx = Math.round(progress * (stages.length - 1))
      currentIndex.value = idx

      isSnapping.value = true
      clearTimeout(scrollTimer)
      scrollTimer = setTimeout(() => { isSnapping.value = false }, 100)
      ticking = false
    })
    ticking = true
  }
}

onMounted(() => {
  window.addEventListener('scroll', handleScroll, { passive: true })
  handleScroll()
})

onUnmounted(() => {
  window.removeEventListener('scroll', handleScroll)
  clearTimeout(scrollTimer)
})
</script>

<style scoped>
/* ══════════════════════════════════════════════════
   旅程沉浸式滚动
   动画层次: slider 滑动 → 舞台缩放 → 文字样机分层
   ══════════════════════════════════════════════════ */

/* ── 容器：撑开足够的滚动空间 ── */
.journey {
  position: relative;
  height: calc(160px + 250vh);
  max-height: none;
  background: var(--bg-cream);
}

@media (max-width: 640px) {
  .journey { height: auto; }
}

/* ── 章节头部 ── */
.journey-head {
  text-align: center;
  padding: 100px 0 60px;
}
.section-title {
  font-size: clamp(1.8rem, 3.5vw, 2.8rem);
  font-weight: 700;
  line-height: 1.2;
  letter-spacing: -0.02em;
  color: var(--ink);
  margin-bottom: 14px;
}
.section-sub {
  font-size: 1.05rem;
  color: var(--ink-soft);
  line-height: 1.65;
  max-width: 640px;
  margin: 0 auto;
}

/* ═══ sticky 容器 ═══ */
.journey-sticky {
  position: sticky;
  top: 0;
  height: 100vh;
  overflow: hidden;
}
.journey-stage-wrapper {
  height: 100vh;
  position: relative;
}

.journey-slider {
  display: flex;
  flex-direction: column;
  will-change: transform;
}
.journey-slider.snapping {
  transition: transform 0.7s cubic-bezier(0.22, 1, 0.36, 1);
}

/* ═══ 每个 stage 占满视口 ═══ */
.stage {
  height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: opacity 0.5s ease-out, transform 0.6s ease-out;
}

/* ── 场景过渡动画 ── */
/* 当前场景：全可见 */
.stage.active {
  opacity: 1;
  transform: scale(1);
}
.stage.active .stage-inner {
  opacity: 1;
  transform: translateY(0);
}

/* 上一场景：向左淡出缩小 */
.stage.prev {
  opacity: 0;
  transform: scale(0.92);
}
.stage.prev .stage-inner {
  opacity: 0;
  transform: translateY(-20px);
}

/* 下一场景：向右淡入升起 */
.stage.next,
.stage.far {
  opacity: 0;
  transform: scale(0.92);
}
.stage.next .stage-inner,
.stage.far .stage-inner {
  opacity: 0;
  transform: translateY(30px);
}

/* ═══ stage 内部：两层分区动画 ═══ */
.stage-inner {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 80px;
  align-items: center;
  width: 100%;
  transition: opacity 0.7s ease-out, transform 0.8s ease-out;
}

/* ── 文字 ── */
.stage-title {
  font-size: clamp(1.6rem, 3vw, 2.2rem);
  font-weight: 700;
  color: var(--ink);
  margin-bottom: 16px;
  letter-spacing: -0.02em;
  transition: transform 0.8s ease-out, opacity 0.7s ease-out;
}
.stage-desc {
  font-size: 1.1rem;
  color: var(--ink-soft);
  line-height: 1.7;
  margin-bottom: 28px;
  max-width: 42ch;
  transition: transform 0.9s ease-out 0.05s, opacity 0.7s ease-out 0.05s;
}

/* ── 卖点标签：交错入场 ── */
.stage-points {
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.stage-points li {
  position: relative;
  padding-left: 20px;
  font-size: 0.95rem;
  color: var(--ink);
  line-height: 1.5;
  transition: transform 0.6s ease-out, opacity 0.5s ease-out;
}
.stage-points li::before {
  content: '';
  position: absolute;
  left: 0;
  top: 9px;
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--smart-teal);
}
/* 非活跃场景：选项下移半隐 */
.stage:not(.active) .stage-title {
  transform: translateY(-12px);
  opacity: 0.5;
}
.stage:not(.active) .stage-desc {
  transform: translateY(-8px);
  opacity: 0.4;
}
.stage:not(.active) .stage-points li {
  transform: translateY(-6px);
  opacity: 0;
}

/* ── 样机：带有微延迟的视差(比文字移动慢) ── */
.stage-mockup {
  display: flex;
  justify-content: center;
  transition: transform 0.9s ease-out 0.1s, opacity 0.7s ease-out 0.1s;
}
.stage:not(.active) .stage-mockup {
  transform: translateY(20px);
  opacity: 0;
}

/* ═══ 响应式 ═══ */
@media (max-width: 960px) {
  .stage-inner {
    grid-template-columns: 1fr;
    gap: 40px;
  }
  .stage-mockup { order: -1; }
}

@media (max-width: 640px) {
  .journey-sticky {
    height: auto;
    position: relative;
    overflow: visible;
  }
  .journey-slider {
    flex-direction: column;
    transform: none !important;
    transition: none !important;
  }
  .stage {
    height: auto;
    min-height: 90vh;
    padding: 60px 0;
    opacity: 1 !important;
    transform: none !important;
  }
  .stage-inner { opacity: 1 !important; transform: none !important; }
  .stage-mockup { transform: none !important; opacity: 1 !important; }
  .stage-title { transform: none !important; opacity: 1 !important; }
  .stage-desc { transform: none !important; opacity: 1 !important; }
  .stage-points li { transform: none !important; opacity: 1 !important; }
  .stage-title { font-size: 1.5rem; }
}
</style>
