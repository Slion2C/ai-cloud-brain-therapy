<template>
  <section id="journey" class="journey" aria-labelledby="journey-title">
    <div class="wrap">
      <div class="journey-head reveal">
        <span class="eyebrow">
          <span class="eyebrow-dot"></span>
          一次完整的就诊 · 由 AI 贯穿始终
        </span>
        <h2 id="journey-title" class="section-title">
          从分诊到复诊,<br />每一步都有人陪伴
        </h2>
        <p class="section-sub">
          不是冰冷的功能堆叠,而是一段有温度的诊疗旅程。
          AI 在每一个节点出现,只为让你更安心。
        </p>
      </div>

      <div class="stages">
        <article
          v-for="(stage, i) in stages"
          :key="i"
          class="stage reveal"
          :class="`layout-${i % 2 === 0 ? 'left' : 'right'}`"
        >
          <div class="stage-text">
            <div class="stage-num">{{ String(i + 1).padStart(2, '0') }}</div>
            <h3 class="stage-title">{{ stage.title }}</h3>
            <p class="stage-desc">{{ stage.desc }}</p>
            <ul class="stage-points">
              <li v-for="(point, j) in stage.points" :key="j">
                <span class="point-dot" aria-hidden="true"></span>
                {{ point }}
              </li>
            </ul>
          </div>
          <div class="stage-mockup">
            <DeviceMockup :type="stage.type" :scene="stage.scene" />
          </div>
        </article>
      </div>
    </div>
  </section>
</template>

<script setup>
import DeviceMockup from './DeviceMockup.vue'
import { useReveal } from '../composables/useReveal.js'
import { ref } from 'vue'

const root = ref(null)
useReveal(root)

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
</script>

<style scoped>
.journey {
  padding: 120px 0;
  background: var(--bg-cream);
}

.journey-head {
  text-align: center;
  max-width: 700px;
  margin: 0 auto 80px;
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
  margin-bottom: 18px;
}
.section-sub {
  font-size: 1.1rem;
  color: var(--ink-soft);
  line-height: 1.6;
  max-width: 56ch;
  margin: 0 auto;
}

.stages {
  display: flex;
  flex-direction: column;
  gap: 100px;
}

.stage {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 80px;
  align-items: center;
}

.stage-num {
  font-size: 3.5rem;
  font-weight: 800;
  line-height: 1;
  color: var(--coral-soft);
  margin-bottom: 16px;
  letter-spacing: -0.04em;
}

.stage-title {
  font-size: clamp(1.6rem, 3vw, 2.2rem);
  font-weight: 700;
  color: var(--ink);
  margin-bottom: 14px;
  letter-spacing: -0.02em;
}

.stage-desc {
  font-size: 1.05rem;
  color: var(--ink-soft);
  line-height: 1.65;
  margin-bottom: 22px;
}

.stage-points {
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.stage-points li {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 0.95rem;
  color: var(--ink);
}
.point-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--coral);
  flex-shrink: 0;
}

/* Zigzag: 奇数阶段(0,2) 文左样机右 */
.layout-left .stage-mockup {
  grid-column: 2;
}
.layout-left .stage-text {
  grid-column: 1;
}
/* 偶数阶段(1,3) 样机左文右 */
.layout-right .stage-mockup {
  grid-column: 1;
  grid-row: 1;
}
.layout-right .stage-text {
  grid-column: 2;
  grid-row: 1;
}

@media (max-width: 980px) {
  .stage {
    grid-template-columns: 1fr;
    gap: 40px;
  }
  .layout-left .stage-mockup,
  .layout-right .stage-mockup {
    grid-column: 1;
    grid-row: 2;
  }
  .layout-left .stage-text,
  .layout-right .stage-text {
    grid-column: 1;
    grid-row: 1;
  }
  .stages {
    gap: 80px;
  }
}
</style>
