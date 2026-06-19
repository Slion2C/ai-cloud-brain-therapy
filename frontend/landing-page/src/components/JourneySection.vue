<template>
  <section id="journey" ref="sectionRef" class="journey" aria-labelledby="journey-title">
    <div class="journey-head">
      <div class="wrap">
        <h2 id="journey-title" class="section-title">
          一次完整的就诊 · 由 AI 贯穿始终
        </h2>
      </div>
    </div>

    <div class="journey-sticky">
      <div class="journey-stage-wrapper">
        <div class="journey-slider" :class="{ snapping }" :style="sliderStyle">

          <!-- ═══ 01 智能问诊 ═══ -->
          <div class="stage" :class="s(0)">
            <div class="scene wrap">
              <p class="scene-eyebrow" style="color:var(--smart-teal)">AI 智能问诊</p>
              <h3 class="scene-h">1 分钟对话,AI 精确定位</h3>
              <div class="sc sc-triage">
                <span class="sc-big">神经内科</span>
                <span class="sc-sub">症状匹配 · 患者头痛发热 3 天</span>
                <span class="sc-meta">李敏 副主任医师 · 今日有号</span>
                <div class="sc-line"></div>
              </div>
            </div>
          </div>

          <!-- ═══ 02 一键预约 ═══ -->
          <div class="stage" :class="s(1)">
            <div class="scene wrap">
              <p class="scene-eyebrow" style="color:var(--smart-teal)">一键预约挂号</p>
              <h3 class="scene-h">查医生 · 选时段 · 3 步预约</h3>
              <div class="sc sc-register">
                <span class="sc-name">李敏</span>
                <span class="sc-sub">副主任医师 · 呼吸内科</span>
                <div class="sc-slot-group">
                  <span class="sc-slot">09:00</span>
                  <span class="sc-slot">09:30</span>
                  <span class="sc-slot">10:00</span>
                  <span class="sc-slot sc-slot--sel">10:30</span>
                  <span class="sc-slot">11:00</span>
                  <span class="sc-slot">14:00</span>
                </div>
              </div>
            </div>
          </div>

          <!-- ═══ 03 AI 辅助诊疗 ═══ -->
          <div class="stage" :class="s(2)">
            <div class="scene wrap">
              <p class="scene-eyebrow" style="color:var(--smart-teal)">AI 辅助诊疗</p>
              <h3 class="scene-h">医生 + AI 共同决策</h3>
              <div class="sc sc-consult">
                <div class="sc-insight">
                  <span class="sc-insight-label">AI 辅助诊断</span>
                  <p class="sc-insight-p">急性上呼吸道感染,建议血常规检查,排除细菌感染可能。</p>
                </div>
                <div class="sc-insight">
                  <span class="sc-insight-label sage">AI 处方审核</span>
                  <p class="sc-insight-p">硝苯地平缓释片 30mg · 每日一次。已通过配伍检测。</p>
                </div>
              </div>
            </div>
          </div>

          <!-- ═══ 04 复诊陪伴 ═══ -->
          <div class="stage" :class="s(3)">
            <div class="scene wrap">
              <p class="scene-eyebrow" style="color:var(--smart-teal)">复诊全程陪伴</p>
              <h3 class="scene-h">诊疗结束,关怀不结束</h3>
              <div class="sc sc-review">
                <div class="sc-reminder">
                  <span class="sc-rv-icon sc-rv-drug"></span>
                  <span class="sc-rv-label">服用阿莫西林</span>
                  <span class="sc-rv-meta">0.5g · 每日三次</span>
                  <span class="sc-rv-status done">已服</span>
                </div>
                <div class="sc-reminder">
                  <span class="sc-rv-icon sc-rv-water"></span>
                  <span class="sc-rv-label">饮水 2000ml</span>
                  <span class="sc-rv-meta">1200ml 已完成</span>
                  <span class="sc-rv-status prog">进行中</span>
                </div>
                <div class="sc-reminder cal">
                  <span class="sc-rv-icon sc-rv-cal"></span>
                  <span class="sc-rv-label">复诊</span>
                  <span class="sc-rv-meta">6 月 24 日 · 呼吸内科</span>
                  <span class="sc-rv-arrow">→</span>
                </div>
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

const sectionRef = ref(null)
const currentIndex = ref(0)
const isSnapping = ref(false)
let ticking = false
let scrollTimer = null

const s = (i) => ({
  active: currentIndex.value === i,
  prev: currentIndex.value - 1 === i,
  next: currentIndex.value + 1 === i
})

const sliderStyle = computed(() => ({
  transform: `translateY(-${currentIndex.value * 100}vh)`
}))

function handleScroll() {
  if (!sectionRef.value) return
  if (!ticking) {
    requestAnimationFrame(() => {
      const rect = sectionRef.value.getBoundingClientRect()
      const sectionHeight = sectionRef.value.offsetHeight
      const headHeight = 160
      const adjustedRange = sectionHeight - window.innerHeight - headHeight
      if (adjustedRange <= 0) { ticking = false; return }
      const rawProgress = (-rect.top - headHeight) / adjustedRange
      const progress = Math.max(0, Math.min(1, rawProgress))
      currentIndex.value = Math.round(progress * 3)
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
.journey {
  position: relative;
  height: calc(160px + 200vh);
  max-height: none;
  background: var(--bg-cream);
}
@media (max-width: 640px) { .journey { height: auto; } }

.journey-head {
  text-align: center;
  padding: 100px 0 60px;
}
.section-title {
  font-size: clamp(1.8rem, 3.5vw, 2.8rem);
  font-weight: 700;
  line-height: 1.2;
  color: var(--ink);
}

.journey-sticky {
  position: sticky; top: 0;
  height: 100vh; overflow: hidden;
}
.journey-stage-wrapper { height: 100vh; }
.journey-slider {
  display: flex; flex-direction: column;
  will-change: transform;
}
.journey-slider.snapping {
  transition: transform 0.7s cubic-bezier(0.22, 1, 0.36, 1);
}

/* ═══ 场景容器 ═══ */
.stage {
  height: 100vh;
  display: flex; align-items: flex-start;
  justify-content: center;
  padding-top: 12vh;
  transition: opacity 0.5s ease-out, transform 0.6s ease-out;
}
.stage.active { opacity: 1; transform: scale(1); }
.stage.prev { opacity: 0; transform: scale(0.93); }
.stage:not(.active) { opacity: 0; transform: scale(0.93); }

.scene {
  width: 100%;
  display: flex; flex-direction: column;
  align-items: center;
  text-align: center;
  transition: opacity 0.7s ease-out, transform 0.8s ease-out;
}
.stage.active .scene { opacity: 1; transform: translateY(0); }
.stage:not(.active) .scene { opacity: 0; transform: translateY(20px); }

.scene-eyebrow {
  font-size: 0.82rem;
  font-weight: 600;
  letter-spacing: 0.14em;
  margin-bottom: 14px;
}

.scene-h {
  font-size: clamp(2rem, 4vw, 3.2rem);
  font-weight: 700;
  line-height: 1.15;
  color: var(--ink);
  margin-bottom: 56px;
  letter-spacing: -0.02em;
  max-width: 14ch;
}

/* ═══ 共享场景内容(去卡片化) ═══ */
.sc { display: flex; flex-direction: column; align-items: center; }

.sc-big {
  font-size: clamp(3.5rem, 8vw, 6rem);
  font-weight: 800;
  color: var(--smart-teal);
  line-height: 1;
  letter-spacing: -0.03em;
  margin-bottom: 10px;
}
.sc-sub {
  font-size: 1.05rem;
  color: var(--neutral-muted);
  margin-bottom: 6px;
}
.sc-meta {
  font-size: 0.92rem;
  color: var(--neutral-muted);
  opacity: 0.7;
}
.sc-line {
  width: 40px; height: 3px;
  background: var(--smart-teal);
  border-radius: 2px;
  margin-top: 24px;
}

/* ═══ 02 预约场景 ═══ */
.sc-name {
  font-size: clamp(2.2rem, 5vw, 3.5rem);
  font-weight: 800;
  color: var(--ink);
  line-height: 1.1;
  letter-spacing: -0.02em;
  margin-bottom: 4px;
}
.sc-slot-group {
  display: flex; gap: 12px;
  margin-top: 28px; flex-wrap: wrap;
  justify-content: center;
}
.sc-slot {
  padding: 10px 18px;
  font-size: 15px; font-weight: 500;
  color: var(--ink);
  background: var(--neutral-soft);
  border-radius: 999px;
  transition: all 0.2s;
}
.sc-slot--sel {
  background: var(--smart-teal);
  color: white;
  font-weight: 700;
}

/* ═══ 03 诊疗场景 ═══ */
.sc-consult {
  max-width: 560px;
  gap: 24px;
}
.sc-insight {
  width: 100%;
  text-align: left;
  padding: 18px 24px;
  background: var(--neutral-soft);
  border-radius: 16px;
}
.sc-insight-label {
  display: inline-block;
  font-size: 12px; font-weight: 700;
  color: var(--smart-teal);
  margin-bottom: 8px;
  padding: 3px 10px;
  border-radius: 999px;
  background: var(--smart-teal-tint);
}
.sc-insight-label.sage {
  color: var(--sage);
  background: oklch(70% 0.08 145 / 0.15);
}
.sc-insight-p {
  margin: 0;
  font-size: 14px; line-height: 1.6;
  color: var(--neutral-muted);
}

/* ═══ 04 复诊场景 ═══ */
.sc-review { gap: 10px; width: 100%; max-width: 440px; }
.sc-reminder {
  display: flex; align-items: center; gap: 14px;
  width: 100%;
  padding: 12px 16px;
  background: var(--neutral-soft);
  border-radius: 14px;
}
.sc-reminder.cal {
  background: var(--smart-teal-tint-soft);
}
.sc-rv-icon {
  width: 36px; height: 36px;
  border-radius: 10px; flex-shrink: 0;
}
.sc-rv-drug { background: linear-gradient(135deg, var(--smart-teal), #6db8a0); }
.sc-rv-water { background: linear-gradient(135deg, #6bb8e8, #8ac9f0); }
.sc-rv-cal { background: linear-gradient(135deg, #e8b86b, #f0d48a); }
.sc-rv-label {
  flex: 1; font-size: 14px; font-weight: 600; color: var(--ink);
}
.sc-rv-meta {
  font-size: 12px; color: var(--neutral-muted);
  margin-right: 8px;
}
.sc-rv-status {
  font-size: 11px; font-weight: 600; padding: 3px 10px;
  border-radius: 999px; color: var(--neutral-muted);
}
.sc-rv-status.done { color: white; background: var(--smart-teal); }
.sc-rv-status.prog { color: #e88b3a; background: #f5e0c8; }
.sc-rv-arrow { font-size: 20px; color: var(--smart-teal); }

/* ═══ 移动端 ═══ */
@media (max-width: 640px) {
  .journey-sticky { height: auto; position: relative; overflow: visible; }
  .journey-slider { flex-direction: column; transform: none !important; transition: none !important; }
  .stage {
    height: auto; min-height: 90vh; padding: 60px 20px;
    opacity: 1 !important; transform: none !important;
  }
  .scene { opacity: 1 !important; transform: none !important; }
  .scene-h { font-size: 1.6rem; margin-bottom: 36px; }
  .sc-big { font-size: 3rem; }
}
</style>
