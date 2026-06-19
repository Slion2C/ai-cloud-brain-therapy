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

          <!-- ═══ 01 AI 智能问诊 ═══ -->
          <div class="stage" :class="{ active: currentIndex === 0, prev: currentIndex - 1 === 0, next: currentIndex + 1 === 0 }">
            <div class="scene wrap">
              <div class="scene-circle" aria-hidden="true"></div>
              <span class="scene-badge">01 · 智能分诊</span>
              <h3 class="scene-h">告诉 AI 你的症状</h3>
              <div class="scene-lead">1 分钟对话,AI 精准推荐科室与医生,告别盲目就医。</div>
              <div class="scene-visual stage0-visual">
                <div class="s0-bubble">
                  <p>头痛发热 3 天,嗓子不适</p>
                </div>
                <div class="s0-card">
                  <div class="s0-card-top">
                    <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="var(--smart-teal)" stroke-width="2" stroke-linecap="round"><circle cx="12" cy="12" r="10"/><path d="M12 16v-4M12 8h.01"/></svg>
                    <span>AI 建议</span>
                  </div>
                  <div class="s0-card-name">神经内科</div>
                  <div class="s0-card-doc">李敏 副主任医师 今日有号</div>
                </div>
              </div>
            </div>
          </div>

          <!-- ═══ 02 一键挂号 ═══ -->
          <div class="stage" :class="{ active: currentIndex === 1, prev: currentIndex - 1 === 1, next: currentIndex + 1 === 1 }">
            <div class="scene wrap">
              <span class="scene-badge">02 · 预约挂号</span>
              <h3 class="scene-h">选个方便的时间</h3>
              <div class="scene-lead">医生档期、24h 自由预约、到号前 30 分钟提醒。</div>
              <div class="scene-visual stage1-visual">
                <div class="s1-doctor">
                  <span class="s1-avatar">李</span>
                  <div>
                    <div class="s1-dr">李敏 副主任医师</div>
                    <div class="s1-dp">呼吸内科</div>
                  </div>
                </div>
                <div class="s1-date">6 月 19 日 · 周五</div>
                <div class="s1-slots">
                  <span class="s1-s">09:00</span>
                  <span class="s1-s">09:30</span>
                  <span class="s1-s">10:00</span>
                  <span class="s1-s selected">10:30</span>
                  <span class="s1-s">11:00</span>
                  <span class="s1-s">14:00</span>
                </div>
              </div>
            </div>
          </div>

          <!-- ═══ 03 AI 辅助诊疗 ═══ -->
          <div class="stage" :class="{ active: currentIndex === 2, prev: currentIndex - 1 === 2, next: currentIndex + 1 === 2 }">
            <div class="scene wrap">
              <div class="scene-diag-circle" aria-hidden="true"></div>
              <span class="scene-badge">03 · AI 辅助诊疗</span>
              <h3 class="scene-h">医生 + AI 双重保障</h3>
              <div class="scene-lead">AI 实时生成病历、审核处方,让医生专注判断。</div>
              <div class="scene-visual stage2-visual">
                <div class="s2-card dx">
                  <div class="s2-card-h">
                    <span class="s2-dot"></span>
                    <span>AI 辅助诊断</span>
                    <span class="s2-badge">已确认</span>
                  </div>
                  <p>急性上呼吸道感染,建议血常规检查排除细菌感染可能。</p>
                </div>
                <div class="s2-card rx">
                  <div class="s2-card-h">
                    <span class="s2-dot sage"></span>
                    <span>AI 处方审核</span>
                    <span class="s2-badge">已通过</span>
                  </div>
                  <p>硝苯地平缓释片 30mg · 每日一次,已通过配伍检测。</p>
                </div>
              </div>
            </div>
          </div>

          <!-- ═══ 04 复诊陪伴 ═══ -->
          <div class="stage" :class="{ active: currentIndex === 3, prev: currentIndex - 1 === 3, next: currentIndex + 1 === 3 }">
            <div class="scene wrap">
              <span class="scene-badge">04 · 诊后关怀</span>
              <h3 class="scene-h">诊疗结束,关怀才开始</h3>
              <div class="scene-lead">用药提醒、复诊关怀、饮食与运动建议,24h 陪伴。</div>
              <div class="scene-visual stage3-visual">
                <div class="s3-items">
                  <div class="s3-item done">
                    <span class="s3-dot"></span>
                    <div class="s3-body">
                      <span class="s3-lbl">服用阿莫西林</span>
                      <span class="s3-meta">0.5g · 每日三次 · 饭后 · 已服</span>
                    </div>
                  </div>
                  <div class="s3-item progress">
                    <span class="s3-dot"></span>
                    <div class="s3-body">
                      <span class="s3-lbl">今日饮水 2000ml</span>
                      <span class="s3-meta">已完成 1200ml · 继续加油</span>
                    </div>
                  </div>
                  <div class="s3-item">
                    <span class="s3-dot"></span>
                    <div class="s3-body">
                      <span class="s3-lbl">复诊提醒</span>
                      <span class="s3-meta">呼吸内科 · 6 月 24 日 · 李敏医生</span>
                    </div>
                  </div>
                  <div class="s3-item cal">
                    <span class="s3-dot"></span>
                    <div class="s3-body">
                      <span class="s3-lbl">预约复诊时间</span>
                      <span class="s3-meta">建议尽早预约,避免号源紧张</span>
                    </div>
                    <span class="s3-arr">→</span>
                  </div>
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
   旅程沉浸式滚动 — distilled edition
   每场景一个视觉锚点,去掉仿 App 样机
   ══════════════════════════════════════════════════ */

/* ────── 容器 ────── */
.journey {
  position: relative;
  height: calc(160px + 200vh);
  max-height: none;
  background: var(--bg-cream);
}
@media (max-width: 640px) { .journey { height: auto; } }

.journey-head { text-align: center; padding: 100px 0 60px; }
.section-title {
  font-size: clamp(1.8rem, 3.5vw, 2.8rem);
  font-weight: 700; line-height: 1.2; color: var(--ink); margin-bottom: 14px;
}
.section-sub {
  font-size: 1.05rem; color: var(--ink-soft);
  line-height: 1.65; max-width: 640px; margin: 0 auto;
}

/* ────── sticky ────── */
.journey-sticky { position: sticky; top: 0; height: 100vh; overflow: hidden; }
.journey-stage-wrapper { height: 100vh; }
.journey-slider { display: flex; flex-direction: column; will-change: transform; }
.journey-slider.snapping { transition: transform 0.7s cubic-bezier(0.22, 1, 0.36, 1); }

/* ────── stage 过渡 ────── */
.stage {
  height: 100vh;
  display: flex; align-items: center; justify-content: center;
  transition: opacity 0.5s ease-out, transform 0.6s ease-out;
}
.stage.active { opacity: 1; transform: scale(1); }
.stage.prev { opacity: 0; transform: scale(0.92); }
.stage.next, .stage:not(.active) { opacity: 0; transform: scale(0.92); }

/* ────── 场景内容 ────── */
.scene {
  width: 100%;
  display: flex; flex-direction: column;
  transition: opacity 0.7s ease-out, transform 0.8s ease-out;
}
.stage.active .scene { opacity: 1; transform: translateY(0); }
.stage:not(.active) .scene { opacity: 0; transform: translateY(20px); }

.scene-badge {
  font-size: 0.82rem; font-weight: 600;
  letter-spacing: 0.1em; color: var(--smart-teal);
  margin-bottom: 12px;
}

.scene-h {
  font-size: clamp(2rem, 4vw, 3rem);
  font-weight: 700; line-height: 1.15;
  color: var(--ink); margin-bottom: 14px;
  letter-spacing: -0.02em;
}

.scene-lead {
  font-size: 1.05rem; color: var(--neutral-muted);
  line-height: 1.6; margin-bottom: 48px;
  max-width: 48ch;
}

/* ── 场景视觉区(从这往下每场景各自不同) ── */
.scene-visual { position: relative; }

/* ═══════ 01 分诊 ═══════ */
.stage0-visual { padding-left: 40px; }
.s0-bubble {
  display: inline-block;
  padding: 16px 24px;
  background: var(--neutral-soft);
  border-radius: 24px 24px 24px 4px;
  font-size: 1.1rem; color: var(--ink);
  line-height: 1.5; max-width: 400px;
  margin-bottom: 20px;
}
.s0-bubble p { margin: 0; }
.s0-card {
  display: inline-flex; flex-direction: column;
  padding: 18px 24px 20px;
  background: var(--smart-teal-tint-soft);
  border: 1px solid var(--smart-teal-tint);
  border-radius: 16px;
}
.s0-card-top {
  display: flex; align-items: center; gap: 6px;
  font-size: 0.8rem; font-weight: 600; color: var(--smart-teal);
  margin-bottom: 6px;
}
.s0-card-name {
  font-size: 1.5rem; font-weight: 700; color: var(--smart-teal);
  margin-bottom: 4px;
}
.s0-card-doc { font-size: 0.88rem; color: var(--neutral-muted); }

/* 装饰圆(氛围) */
.scene-circle {
  position: absolute; z-index: 0;
  width: clamp(300px, 40vw, 500px);
  height: clamp(300px, 40vw, 500px);
  border-radius: 50%;
  background: radial-gradient(circle, oklch(54% 0.12 160 / 0.06), transparent 70%);
  top: -100px; right: -80px;
  pointer-events: none;
}

/* ═══════ 02 挂号 ═══════ */
.stage1-visual {
  display: flex; flex-direction: column; gap: 20px;
  max-width: 360px;
}
.s1-doctor {
  display: flex; align-items: center; gap: 14px;
  padding: 14px 18px;
  background: var(--neutral-soft);
  border-radius: 14px;
}
.s1-avatar {
  width: 48px; height: 48px;
  border-radius: 50%;
  background: linear-gradient(135deg, var(--smart-teal), oklch(70% 0.08 160));
  color: white; display: grid; place-items: center;
  font-size: 18px; font-weight: 700; flex-shrink: 0;
}
.s1-dr { font-size: 15px; font-weight: 700; color: var(--ink); }
.s1-dp { font-size: 12px; color: var(--neutral-muted); margin-top: 2px; }

.s1-date {
  font-size: 14px; font-weight: 600; color: var(--neutral-muted);
}
.s1-slots {
  display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px;
}
.s1-s {
  padding: 10px; text-align: center;
  font-size: 14px; font-weight: 500; color: var(--ink);
  background: var(--neutral-soft); border-radius: 10px;
}
.s1-s.selected {
  background: var(--smart-teal); color: white; font-weight: 700;
}

/* ═══════ 03 诊疗 ═══════ */
.stage2-visual {
  display: flex; flex-direction: column; gap: 14px;
  max-width: 480px;
}
.s2-card {
  padding: 18px 22px;
  background: var(--neutral-soft);
  border-radius: 14px;
}
.s2-card.dx { border-left: 3px solid var(--smart-teal); }
.s2-card.rx { border-left: 3px solid var(--sage); }
.s2-card-h {
  display: flex; align-items: center; gap: 8px;
  font-size: 14px; font-weight: 700; color: var(--ink);
  margin-bottom: 8px;
}
.s2-dot {
  width: 14px; height: 14px; border-radius: 4px;
  background: var(--smart-teal); display: inline-block;
}
.s2-dot.sage { background: var(--sage); }
.s2-badge {
  margin-left: auto;
  font-size: 10px; font-weight: 700; padding: 2px 8px;
  border-radius: 999px; color: var(--smart-teal);
  background: var(--smart-teal-tint);
}
.s2-card p {
  font-size: 13px; line-height: 1.6; color: var(--neutral-muted);
  margin: 0;
}
.scene-diag-circle {
  position: absolute; z-index: 0;
  width: clamp(200px, 30vw, 400px);
  height: clamp(200px, 30vw, 400px);
  border-radius: 50%;
  background: radial-gradient(circle, oklch(70% 0.08 145 / 0.08), transparent 70%);
  bottom: -60px; left: -60px;
  pointer-events: none;
}

/* ═══════ 04 复诊 ═══════ */
.stage3-visual { max-width: 460px; }
.s3-items { display: flex; flex-direction: column; gap: 2px; }
.s3-item {
  display: flex; align-items: center; gap: 16px;
  padding: 14px 18px;
  border-radius: 12px;
  transition: background 0.3s;
}
.s3-item.done { background: var(--neutral-soft); }
.s3-item.progress { background: var(--smart-teal-tint-soft); }
.s3-item.cal {
  background: var(--neutral-soft);
  border: 1px dashed var(--smart-teal-tint);
  margin-top: 6px;
}
.s3-dot {
  width: 10px; height: 10px;
  border-radius: 50%; flex-shrink: 0;
  background: var(--neutral-border);
}
.s3-item.done .s3-dot { background: var(--smart-teal); }
.s3-item.progress .s3-dot { background: var(--sage); }
.s3-item.cal .s3-dot { background: var(--smart-teal); }

.s3-body { flex: 1; display: flex; flex-direction: column; gap: 2px; }
.s3-lbl { font-size: 14px; font-weight: 600; color: var(--ink); }
.s3-meta { font-size: 12px; color: var(--neutral-muted); }
.s3-arr { font-size: 18px; color: var(--smart-teal); }

/* ────── 移动端 ────── */
@media (max-width: 640px) {
  .journey-sticky { height: auto; position: relative; overflow: visible; }
  .journey-slider { flex-direction: column; transform: none !important; transition: none !important; }
  .stage {
    height: auto; min-height: 90vh; padding: 60px 0;
    opacity: 1 !important; transform: none !important;
  }
  .scene { opacity: 1 !important; transform: none !important; }
  .scene-h { font-size: 1.6rem; }
  .stage0-visual { padding-left: 0; }
  .scene-circle, .scene-diag-circle { display: none; }
  .s1-slots { grid-template-columns: repeat(3, 1fr); }
  .s1-doctor { padding: 12px 14px; }
}
</style>
