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

          <!-- ═══ 01 智能问诊 ═══ -->
          <div class="stage" :class="{ active: currentIndex === 0, prev: currentIndex - 1 === 0, next: currentIndex + 1 === 0 }">
            <div class="scene scene-triage wrap">
              <div class="scene-label">AI 智能问诊</div>
              <h3 class="scene-title">1 分钟对话,<br>AI 精准匹配科室</h3>
              <div class="scene-triage-chat">
                <div class="triage-msg ai">
                  <span class="triage-avatar">AI</span>
                  <p>您好,请描述您的主要症状。</p>
                </div>
                <div class="triage-msg user">
                  <p>头痛发热 3 天,嗓子不舒服</p>
                </div>
                <div class="triage-msg ai">
                  <span class="triage-avatar">AI</span>
                  <p>已为您分析,建议就诊科室:</p>
                </div>
                <div class="triage-card">
                  <span class="triage-card-dept">神经内科</span>
                  <span class="triage-card-doc">李敏 副主任医师</span>
                  <span class="triage-card-badge">今日有号</span>
                </div>
              </div>
            </div>
          </div>

          <!-- ═══ 02 一键预约 ═══ -->
          <div class="stage" :class="{ active: currentIndex === 1, prev: currentIndex - 1 === 1, next: currentIndex + 1 === 1 }">
            <div class="scene scene-register wrap">
              <div class="scene-label">一键预约挂号</div>
              <h3 class="scene-title">查医生 · 选时段 ·<br>3 步完成预约</h3>
              <div class="scene-reg-body">
                <div class="reg-doc-card">
                  <div class="reg-doc-avatar">李</div>
                  <div>
                    <div class="reg-doc-name">李敏</div>
                    <div class="reg-doc-title">副主任医师 · 呼吸内科</div>
                  </div>
                </div>
                <div class="reg-date-label">6 月 19 日 · 周五 · 6 个时段可选</div>
                <div class="reg-grid">
                  <span class="reg-slot">09:00</span>
                  <span class="reg-slot">09:30</span>
                  <span class="reg-slot">10:00</span>
                  <span class="reg-slot sel">10:30</span>
                  <span class="reg-slot">11:00</span>
                  <span class="reg-slot">14:00</span>
                </div>
                <div class="reg-btn">确认预约</div>
              </div>
            </div>
          </div>

          <!-- ═══ 03 AI 辅助诊疗 ═══ -->
          <div class="stage" :class="{ active: currentIndex === 2, prev: currentIndex - 1 === 2, next: currentIndex + 1 === 2 }">
            <div class="scene scene-consult wrap">
              <div class="scene-label">AI 辅助诊疗</div>
              <h3 class="scene-title">医生 + AI<br>双重保障更安心</h3>
              <div class="scene-consult-cards">
                <div class="consult-card dx">
                  <div class="consult-card-h">
                    <span class="consult-icon"></span>
                    <span>AI 辅助诊断</span>
                  </div>
                  <p class="consult-card-p">急性上呼吸道感染,建议血常规检查<br>排除细菌感染可能。</p>
                </div>
                <div class="consult-card rx">
                  <div class="consult-card-h">
                    <span class="consult-icon sage"></span>
                    <span>AI 处方审核</span>
                  </div>
                  <p class="consult-card-p">硝苯地平缓释片 30mg · 每日一次<br>已通过配伍检测,无相互作用风险。</p>
                </div>
              </div>
            </div>
          </div>

          <!-- ═══ 04 复诊陪伴 ═══ -->
          <div class="stage" :class="{ active: currentIndex === 3, prev: currentIndex - 1 === 3, next: currentIndex + 1 === 3 }">
            <div class="scene scene-review wrap">
              <div class="scene-label">复诊全程陪伴</div>
              <h3 class="scene-title">诊疗结束 · 关怀<br>才刚刚开始</h3>
              <div class="scene-review-cards">
                <div class="rev-card">
                  <span class="rev-dot drug"></span>
                  <div class="rev-body">
                    <span class="rev-label">服用阿莫西林</span>
                    <span class="rev-meta">0.5g · 每日三次 · 饭后</span>
                  </div>
                  <span class="rev-badge done">已服</span>
                </div>
                <div class="rev-card">
                  <span class="rev-dot water"></span>
                  <div class="rev-body">
                    <span class="rev-label">饮水 2000ml</span>
                    <span class="rev-meta">已完成 1200ml</span>
                  </div>
                  <span class="rev-badge prog">进行中</span>
                </div>
                <div class="rev-card">
                  <span class="rev-dot walk"></span>
                  <div class="rev-body">
                    <span class="rev-label">午间散步 20 分钟</span>
                    <span class="rev-meta">建议 12:00-13:00</span>
                  </div>
                  <span class="rev-badge">待完成</span>
                </div>
                <div class="rev-card cal">
                  <span class="rev-dot cal"></span>
                  <div class="rev-body">
                    <span class="rev-label">复诊提醒</span>
                    <span class="rev-meta">呼吸内科 · 李敏医生 · 6/24</span>
                  </div>
                  <span class="rev-arrow">→</span>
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

const sliderStyle = computed(() => ({
  transform: `translateY(-${currentIndex.value * 100}vh)`
}))

function handleScroll() {
  if (!sectionRef.value) return
  if (!ticking) {
    requestAnimationFrame(() => {
      const rect = sectionRef.value.getBoundingClientRect()
      const sectionHeight = sectionRef.value.offsetHeight

      // 减去头部 160px,让 sticky 贴顶后才开始算场景切换
      const headHeight = 160
      const adjustedRange = sectionHeight - window.innerHeight - headHeight
      if (adjustedRange <= 0) { ticking = false; return }

      const rawProgress = (-rect.top - headHeight) / adjustedRange
      const progress = Math.max(0, Math.min(1, rawProgress))
      const idx = Math.round(progress * 3)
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
   旅程沉浸式滚动 — 每场景独立满屏布局
   ══════════════════════════════════════════════════ */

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

/* ═══ 每个场景占满视口 ═══ */
.stage {
  height: 100vh;
  display: flex; align-items: center; justify-content: center;
  transition: opacity 0.5s ease-out, transform 0.6s ease-out;
}

/* 场景过渡:当前全亮,其他半透明缩放 */
.stage.active { opacity: 1; transform: scale(1); }
.stage.prev { opacity: 0; transform: scale(0.92); }
.stage.next, .stage:not(.active) { opacity: 0; transform: scale(0.92); }

/* ── 共享场景容器 ── */
.scene {
  width: 100%;
  display: flex; flex-direction: column;
  transition: opacity 0.7s ease-out, transform 0.8s ease-out;
}
.stage.active .scene { opacity: 1; transform: translateY(0); }
.stage:not(.active) .scene { opacity: 0; transform: translateY(20px); }

.scene-label {
  font-size: 0.82rem;
  font-weight: 600;
  letter-spacing: 0.12em;
  color: var(--smart-teal);
  margin-bottom: 16px;
}

.scene-title {
  font-size: clamp(2rem, 4vw, 3rem);
  font-weight: 700;
  line-height: 1.15;
  color: var(--ink);
  margin-bottom: 40px;
  letter-spacing: -0.02em;
  max-width: 14ch;
}

/* ═══ 01 分诊场景 ═══ */
.scene-triage-chart {
  display: flex; flex-direction: column; gap: 12px;
  max-width: 480px;
}
.triage-msg {
  display: flex; gap: 10px; align-items: flex-start;
  max-width: 440px;
}
.triage-msg.user { justify-content: flex-end; }
.triage-avatar {
  width: 28px; height: 28px; border-radius: 6px;
  background: var(--smart-teal); color: white;
  display: grid; place-items: center;
  font-size: 10px; font-weight: 700; flex-shrink: 0;
}
.triage-msg p {
  margin: 0; padding: 10px 16px;
  border-radius: 14px;
  font-size: 14px; line-height: 1.5;
  background: var(--neutral-soft); color: var(--ink);
}
.triage-msg.user p {
  background: var(--smart-teal); color: white;
}

.triage-card {
  display: flex; align-items: center; gap: 14px;
  margin-top: 8px; padding: 14px 18px;
  background: var(--smart-teal-tint-soft);
  border: 1px solid var(--smart-teal-tint);
  border-radius: 14px;
}
.triage-card-dept { font-size: 15px; font-weight: 700; color: var(--smart-teal); }
.triage-card-doc { font-size: 13px; color: var(--neutral-muted); }
.triage-card-badge {
  margin-left: auto;
  padding: 3px 10px; border-radius: 999px;
  font-size: 11px; font-weight: 600;
  color: white; background: var(--smart-teal);
}

/* ═══ 02 挂号场景 ═══ */
.scene-reg-body { max-width: 420px; }

.reg-doc-card {
  display: flex; align-items: center; gap: 14px;
  padding: 14px 18px;
  background: var(--neutral-soft);
  border-radius: 14px; margin-bottom: 20px;
}
.reg-doc-avatar {
  width: 48px; height: 48px; border-radius: 50%;
  background: linear-gradient(135deg, var(--smart-teal), oklch(70% 0.08 160));
  color: white; display: grid; place-items: center;
  font-size: 18px; font-weight: 700; flex-shrink: 0;
}
.reg-doc-name { font-size: 16px; font-weight: 700; color: var(--ink); }
.reg-doc-title { font-size: 12px; color: var(--neutral-muted); margin-top: 2px; }

.reg-date-label {
  font-size: 13px; font-weight: 600; color: var(--neutral-muted);
  margin-bottom: 14px; display: block;
}
.reg-grid {
  display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px;
  margin-bottom: 22px;
}
.reg-slot {
  padding: 10px; text-align: center;
  font-size: 14px; font-weight: 500; color: var(--ink);
  background: var(--neutral-soft); border-radius: 10px;
  transition: all 0.3s;
}
.reg-slot.sel {
  background: var(--smart-teal); color: white; font-weight: 700;
}
.reg-btn {
  padding: 14px; text-align: center;
  background: var(--smart-teal); color: white;
  border-radius: 12px; font-size: 15px; font-weight: 700;
}

/* ═══ 03 诊疗场景 ═══ */
.scene-consult-cards {
  display: flex; flex-direction: column; gap: 14px;
  max-width: 480px;
}
.consult-card {
  padding: 18px 20px;
  background: var(--neutral-soft);
  border-radius: 14px;
}
.consult-card.dx { border-left: 3px solid var(--smart-teal); }
.consult-card.rx { border-left: 3px solid var(--sage); }
.consult-card-h {
  display: flex; align-items: center; gap: 8px;
  font-size: 14px; font-weight: 700; color: var(--ink);
  margin-bottom: 8px;
}
.consult-icon {
  width: 16px; height: 16px; border-radius: 4px;
  background: var(--smart-teal); display: inline-block;
}
.consult-icon.sage { background: var(--sage); }
.consult-card-p {
  font-size: 13px; line-height: 1.6; color: var(--neutral-muted);
  margin: 0;
}

/* ═══ 04 复诊场景 ═══ */
.scene-review-cards {
  display: flex; flex-direction: column; gap: 10px;
  max-width: 480px;
}
.rev-card {
  display: flex; align-items: center; gap: 12px;
  padding: 12px 16px;
  background: var(--neutral-soft);
  border-radius: 12px;
}
.rev-card.cal {
  background: var(--smart-teal-tint-soft);
  border: 1px solid var(--smart-teal-tint);
}
.rev-dot {
  width: 36px; height: 36px; border-radius: 10px; flex-shrink: 0;
}
.rev-dot.drug { background: linear-gradient(135deg, var(--smart-teal), #6db8a0); }
.rev-dot.water { background: linear-gradient(135deg, #6bb8e8, #8ac9f0); }
.rev-dot.walk { background: linear-gradient(135deg, var(--sage), #c8dbb5); }
.rev-dot.cal { background: linear-gradient(135deg, #e8b86b, #f0d48a); }

.rev-body { flex: 1; display: flex; flex-direction: column; gap: 2px; }
.rev-label { font-size: 14px; font-weight: 600; color: var(--ink); }
.rev-meta { font-size: 12px; color: var(--neutral-muted); }
.rev-badge {
  font-size: 11px; font-weight: 600;
  padding: 3px 10px; border-radius: 999px;
  color: var(--neutral-muted);
}
.rev-badge.done { color: white; background: var(--smart-teal); }
.rev-badge.prog { color: #e88b3a; background: #f5e0c8; }
.rev-arrow { font-size: 20px; color: var(--smart-teal); }

/* ═══ 移动端 ═══ */
@media (max-width: 640px) {
  .journey-sticky { height: auto; position: relative; overflow: visible; }
  .journey-slider { flex-direction: column; transform: none !important; transition: none !important; }
  .stage {
    height: auto; min-height: 90vh; padding: 60px 0;
    opacity: 1 !important; transform: none !important;
  }
  .scene { opacity: 1 !important; transform: none !important; }
  .scene-title { font-size: 1.6rem; }
  .reg-grid { grid-template-columns: repeat(3, 1fr); }
}
</style>
