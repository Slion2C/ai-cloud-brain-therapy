<template>
  <section id="journey" class="journey" aria-labelledby="journey-title">
    <div class="wrap">
      <div class="journey-head reveal">
        <h2 id="journey-title" class="section-title">
          一次完整的就诊 · 由 AI 贯穿始终
        </h2>
        <p class="section-sub">
          从分诊到复诊,每一步都有 AI 陪伴,而你只需安心。
        </p>
      </div>

      <div class="stages">
        <article
          v-for="(stage, i) in stages"
          :key="i"
          class="stage"
          :class="{ 'stage-visible': visibleStage >= i }"
        >
          <div class="stage-inner">
            <div class="stage-text">
              <h3 class="stage-title">{{ stage.title }}</h3>
              <p class="stage-desc">{{ stage.desc }}</p>
              <ul class="stage-points">
                <li v-for="(point, j) in stage.points" :key="j">{{ point }}</li>
              </ul>
            </div>
            <div class="stage-mockup">
              <DeviceMockup :type="stage.type" :scene="stage.scene" />
            </div>
          </div>
        </article>
      </div>
    </div>
  </section>
</template>

<script setup>
import { ref, onMounted, onUnmounted } from 'vue'
import DeviceMockup from './DeviceMockup.vue'

const visibleStage = ref(0)
let observer = null

const stages = [
  {
    title: 'AI 智能问诊',
    desc: '1 分钟对话,AI 自动识别症状,给出科室与医生推荐,告别盲目就医。',
    points: [
      '智能对话 · 平均 1 分钟完成',
      '科室推荐 · 基于症状匹配',
      '挂号引导 · 一键进入下一步'
    ],
    type: 'phone',
    scene: 'triage'
  },
  {
    title: '一键预约挂号',
    desc: '医生档期、24h 自由预约、到号前 30 分钟提醒,把控就诊节奏。',
    points: [
      '医生档期 · 实时查看可用时间',
      '到号提醒 · 提前 30 分钟通知',
      '改签退号 · 灵活处理突发情况'
    ],
    type: 'phone',
    scene: 'register'
  },
  {
    title: 'AI 辅助诊疗',
    desc: '医生端 AI 实时生成结构化病历、审核处方风险,让医生专注判断。',
    points: [
      '语音病历 · 自动结构化整理',
      'AI 处方审核 · 拦截风险用药',
      '知识库联动 · 临床决策参考'
    ],
    type: 'desktop',
    scene: 'consult'
  },
  {
    title: '复诊全程陪伴',
    desc: '用药提醒、复诊关怀、饮食与运动建议,24h 陪你走过每一次康复。',
    points: [
      '用药提醒 · 按时按量不遗漏',
      '复诊关怀 · 24h 主动回访',
      '生活建议 · 饮食运动个性化'
    ],
    type: 'phone',
    scene: 'review'
  }
]

onMounted(() => {
  const targets = document.querySelectorAll('.stage')
  observer = new IntersectionObserver(
    (entries) => {
      entries.forEach((entry) => {
        if (entry.isIntersecting) {
          const idx = parseInt(entry.target.dataset.index)
          if (!isNaN(idx) && idx > visibleStage.value) {
            visibleStage.value = idx
          }
        }
      })
    },
    { threshold: 0.4 }
  )
  targets.forEach((el, i) => {
    el.dataset.index = i
    observer.observe(el)
  })
})

onUnmounted(() => {
  observer?.disconnect()
})
</script>

<style scoped>
.journey {
  padding: 100px 0 140px;
  background: var(--bg-cream);
}

/* ── 章节头部 ── */
.journey-head {
  text-align: center;
  max-width: 640px;
  margin: 0 auto 80px;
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
}

/* ── 阶段容器 ── */
.stages {
  display: flex;
  flex-direction: column;
  gap: 0;
}

.stage {
  min-height: 90vh;
  display: flex;
  align-items: center;
  padding: 60px 0;
  perspective: 1200px;
}
.stage:last-child {
  min-height: auto;
}

.stage-inner {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 80px;
  align-items: center;
  width: 100%;
  opacity: 0;
  transform: translateY(60px) scale(0.96);
  transition: opacity 0.9s cubic-bezier(0.22, 1, 0.36, 1),
              transform 0.9s cubic-bezier(0.22, 1, 0.36, 1);
}

.stage-visible .stage-inner {
  opacity: 1;
  transform: none;
}

/* ── 文字区 ── */
.stage-title {
  font-size: clamp(1.6rem, 3vw, 2.2rem);
  font-weight: 700;
  color: var(--ink);
  margin-bottom: 16px;
  letter-spacing: -0.02em;
}

.stage-desc {
  font-size: 1.1rem;
  color: var(--ink-soft);
  line-height: 1.7;
  margin-bottom: 28px;
  max-width: 42ch;
}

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

/* ── 样机区 ── */
.stage-mockup {
  display: flex;
  justify-content: center;
}

/* ── 响应式 ── */
@media (max-width: 960px) {
  .stage {
    min-height: auto;
    padding: 80px 0;
  }
  .stage-inner {
    grid-template-columns: 1fr;
    gap: 40px;
  }
  .stage-mockup {
    order: -1;
  }
}
</style>
