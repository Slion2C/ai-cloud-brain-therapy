<template>
  <section id="journey" ref="sectionRef" class="journey" aria-labelledby="journey-title">
    <div class="journey-head">
      <div class="wrap">
        <h2 id="journey-title" class="section-title">
          一次完整的就诊,由 AI 贯穿始终
        </h2>
        <p class="section-sub">
          从分诊到复诊,每一步都有 AI 陪伴。
        </p>
      </div>
    </div>

    <div class="journey-sticky">
      <div class="journey-stage-wrapper">
        <div class="journey-slider" :class="{ snapping: isSnapping }" :style="sliderStyle">

          <!-- ═══ 01 智能问诊 ═══ -->
          <div class="stage" :class="{ active: currentIndex === 0, prev: currentIndex - 1 === 0, next: currentIndex + 1 === 0 }">
            <div class="scene s-triage wrap">
              <span class="scene-badge">01 · AI 智能问诊</span>
              <h3 class="scene-title">说不清挂什么科?<br>AI 对话 1 分钟给你答案</h3>
              <div class="scene-visual">
                <div class="sv-card">
                  <div class="sv-msg ai">
                    <span class="sv-av">AI</span>
                    <div>您好,请描述您的主要症状。</div>
                  </div>
                  <div class="sv-msg usr">
                    <div>头痛发热 3 天了,嗓子疼</div>
                  </div>
                  <div class="sv-msg ai">
                    <span class="sv-av">AI</span>
                    <div>已为您分析,建议就诊科室:</div>
                  </div>
                  <div class="sv-reco">
                    <div class="sv-reco-body">
                      <span class="sv-reco-lbl">推荐科室</span>
                      <span class="sv-reco-dept">呼吸内科</span>
                      <span class="sv-reco-doc">李敏 副主任医师 · 今日有号</span>
                    </div>
                  </div>
                </div>
              </div>
            </div>
          </div>

          <!-- ═══ 02 预约挂号 ═══ -->
          <div class="stage" :class="{ active: currentIndex === 1, prev: currentIndex - 1 === 1, next: currentIndex + 1 === 1 }">
            <div class="scene s-reg wrap">
              <span class="scene-badge">02 · 一键预约挂号</span>
              <h3 class="scene-title">查排班 · 看医生 · 选时段<br>3 步完成,全程不排队</h3>
              <div class="scene-visual">
                <div class="sv-card">
                  <div class="sv-reg-dr">
                    <div class="sv-reg-av">李</div>
                    <div class="sv-reg-info">
                      <span class="sv-reg-name">李敏</span>
                      <span class="sv-reg-title">副主任医师 · 呼吸内科</span>
                    </div>
                  </div>
                  <span class="sv-reg-date">6 月 19 日 · 周五 · 余号充足</span>
                  <div class="sv-reg-grid">
                    <span>09:00</span><span>09:30</span><span>10:00</span>
                    <span class="sel">10:30</span><span>11:00</span><span>14:00</span>
                  </div>
                  <div class="sv-reg-act">
                    <span>确认预约</span>
                    <span>到号前 30 分钟提醒</span>
                  </div>
                </div>
              </div>
            </div>
          </div>

          <!-- ═══ 03 AI 辅助诊疗 ═══ -->
          <div class="stage" :class="{ active: currentIndex === 2, prev: currentIndex - 1 === 2, next: currentIndex + 1 === 2 }">
            <div class="scene s-cons wrap">
              <span class="scene-badge">03 · AI 辅助诊疗</span>
              <h3 class="scene-title">医生 + AI 双重确认<br>让每一次诊断都更可靠</h3>
              <div class="scene-visual">
                <div class="sv-card">
                  <div class="sv-dx">
                    <div class="sv-dx-h">AI 辅助诊断</div>
                    <p class="sv-dx-p">急性上呼吸道感染可能性 87%,建议血常规检查排除细菌感染。</p>
                    <div class="sv-dx-tags">
                      <span class="sv-tag" style="background:#f3f5f0;color:var(--ink)">已分析</span>
                      <span class="sv-tag" style="background:#f3f5f0;color:var(--ink)">推荐检查</span>
                    </div>
                  </div>
                  <div class="sv-divider"></div>
                  <div class="sv-dx">
                    <div class="sv-dx-h">AI 处方审核</div>
                    <p class="sv-dx-p">配伍检测通过,无相互作用风险,用药方案合理。</p>
                    <div class="sv-dx-tags">
                      <span class="sv-tag" style="background:var(--smart-teal-tint);color:var(--smart-teal)">已通过</span>
                      <span class="sv-tag" style="background:#f3f5f0;color:var(--ink)">无风险</span>
                    </div>
                  </div>
                </div>
              </div>
            </div>
          </div>

          <!-- ═══ 04 复诊陪伴 ═══ -->
          <div class="stage" :class="{ active: currentIndex === 3, prev: currentIndex - 1 === 3, next: currentIndex + 1 === 3 }">
            <div class="scene s-rev wrap">
              <span class="scene-badge">04 · 复诊全程陪伴</span>
              <h3 class="scene-title">诊疗结束,关怀才刚刚开始</h3>
              <div class="scene-visual">
                <div class="sv-card">
                  <div class="sv-tsk">
                    <div class="sv-tsk-body">
                      <span class="sv-tsk-lbl">服用阿莫西林胶囊</span>
                      <span class="sv-tsk-meta">0.5g · 每日三次 · 饭后</span>
                    </div>
                    <span class="sv-badge done">已服</span>
                  </div>
                  <div class="sv-tsk">
                    <div class="sv-tsk-body">
                      <span class="sv-tsk-lbl">饮水 2000ml</span>
                      <span class="sv-tsk-meta">已完成 1200ml</span>
                    </div>
                    <span class="sv-badge prog">进行中</span>
                  </div>
                  <div class="sv-tsk">
                    <div class="sv-tsk-body">
                      <span class="sv-tsk-lbl">午间散步 20 分钟</span>
                      <span class="sv-tsk-meta">轻度活动有助恢复</span>
                    </div>
                    <span class="sv-badge">待完成</span>
                  </div>
                  <div class="sv-divider"></div>
                  <div class="sv-tsk cal">
                    <div class="sv-tsk-body">
                      <span class="sv-tsk-lbl">复诊提醒</span>
                      <span class="sv-tsk-meta" style="color:var(--smart-teal)">呼吸内科 · 李敏医生 · 6 月 24 日</span>
                    </div>
                    <span class="sv-arr">→</span>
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
      scrollTimer = setTimeout(() => { isSnapping.value = false }, 250)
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
@media (max-width: 820px) { .journey { height: auto; } }

.journey-head { text-align: center; padding: 100px 0 60px; }
@media (max-width: 620px) {
  .journey-head { padding: 80px 0 44px; }
}
.section-title {
  font-size: clamp(1.8rem, 3.5vw, 2.8rem);
  font-weight: 700; line-height: 1.2; color: var(--ink); margin-bottom: 14px;
}
.section-sub {
  font-size: 1.05rem; color: var(--ink-soft); line-height: 1.65; max-width: 640px; margin: 0 auto;
}
@media (max-width: 620px) {
  .section-title { font-size: clamp(1.5rem, 6vw, 2rem); }
  .section-sub { font-size: 0.92rem; }
}

.journey-sticky { position: sticky; top: 0; height: 100vh; overflow: hidden; }
.journey-stage-wrapper { height: 100vh; }
.journey-slider { display: flex; flex-direction: column; will-change: transform; }
.journey-slider.snapping { transition: transform 0.7s cubic-bezier(0.22, 1, 0.36, 1); }

.stage {
  height: 100vh; display: flex; align-items: center; justify-content: center;
  transition: opacity 0.5s ease-out, transform 0.6s ease-out;
}
.stage.active { opacity: 1; transform: scale(1); }
.stage.prev { opacity: 0; transform: scale(0.92); }
.stage.next { opacity: 0; transform: scale(0.92); }

.scene {
  width: 100%;
  display: flex; flex-direction: column;
  transition: opacity 0.7s ease-out, transform 0.8s ease-out;
}
.stage.active .scene { opacity: 1; transform: translateY(0); }
.stage:not(.active) .scene { opacity: 0; transform: translateY(24px); }

.scene-badge {
  font-size: 0.78rem; font-weight: 600; letter-spacing: 0.14em;
  color: var(--smart-teal); margin-bottom: 14px;
}
.scene-title {
  font-size: clamp(2rem, 4vw, 3rem); font-weight: 700; line-height: 1.15;
  color: var(--ink); margin-bottom: 36px; letter-spacing: -0.02em; max-width: 16ch;
}

/* ── 场景示意容器 ── */
.scene-visual { max-width: 460px; }
.sv-card {
  background: var(--neutral-surface);
  border: 1px solid var(--neutral-border);
  border-radius: 14px;
  padding: 20px;
}

/* ═══ 01 问诊 ═══ */
.sv-msg { display: flex; gap: 10px; margin-bottom: 14px; align-items: flex-start; }
.sv-msg.usr { justify-content: flex-end; }
.sv-av {
  width: 26px; height: 26px; border-radius: 6px; flex-shrink: 0;
  display: grid; place-items: center;
  font-size: 10px; font-weight: 700;
  background: var(--smart-teal); color: white;
}
.sv-msg > div {
  max-width: 72%; padding: 9px 14px; border-radius: 12px;
  font-size: 13px; line-height: 1.5;
}
.sv-msg.ai > div { background: #f3f5f0; color: var(--ink); border-bottom-left-radius: 4px; }
.sv-msg.usr > div { background: var(--smart-teal); color: white; border-bottom-right-radius: 4px; }

.sv-reco {
  margin-top: 4px; padding: 14px 16px;
  background: var(--smart-teal-tint-soft);
  border: 1px solid var(--smart-teal-tint);
  border-radius: 12px;
}
.sv-reco-body { display: flex; flex-direction: column; gap: 2px; }
.sv-reco-lbl { font-size: 11px; color: var(--neutral-muted); }
.sv-reco-dept { font-size: 17px; font-weight: 700; color: var(--smart-teal); }
.sv-reco-doc { font-size: 12px; color: var(--neutral-muted); margin-top: 2px; }

/* ═══ 02 挂号 ═══ */
.sv-reg-dr { display: flex; align-items: center; gap: 12px; margin-bottom: 18px; }
.sv-reg-av {
  width: 44px; height: 44px; border-radius: 50%; flex-shrink: 0;
  background: var(--smart-teal); color: white;
  display: grid; place-items: center;
  font-size: 16px; font-weight: 700;
}
.sv-reg-info { display: flex; flex-direction: column; gap: 2px; }
.sv-reg-name { font-size: 15px; font-weight: 700; color: var(--ink); }
.sv-reg-title { font-size: 12px; color: var(--neutral-muted); }

.sv-reg-date { display: block; font-size: 12px; font-weight: 600; color: var(--neutral-muted); margin-bottom: 12px; }
.sv-reg-grid {
  display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; margin-bottom: 18px;
}
.sv-reg-grid span {
  padding: 8px; text-align: center; font-size: 13px; font-weight: 500;
  color: var(--ink); background: #f3f5f0; border-radius: 8px;
}
.sv-reg-grid .sel { background: var(--smart-teal); color: white; font-weight: 700; }

.sv-reg-act { display: flex; justify-content: space-between; align-items: center; }
.sv-reg-act span:first-child { font-size: 14px; font-weight: 700; color: var(--smart-teal); }
.sv-reg-act span:last-child { font-size: 11px; color: var(--neutral-muted); }

/* ═══ 03 诊疗(去卡片化/去色块/内联排版) ═══ */
.sv-dx { padding: 16px 0; }
.sv-dx:first-child { padding-top: 0; }
.sv-dx-h {
  font-size: 13px; font-weight: 700; color: var(--ink);
  margin-bottom: 6px;
}
.sv-dx-p {
  margin: 0 0 10px 0; font-size: 13px; line-height: 1.6; color: var(--neutral-muted);
}
.sv-dx-tags { display: flex; gap: 6px; }
.sv-tag {
  font-size: 11px; font-weight: 600; padding: 3px 10px; border-radius: 999px;
}
.sv-divider {
  height: 1px; background: var(--neutral-border); margin: 4px 0;
}

/* ═══ 04 复诊(去渐变 dot/去多色/纯文字) ═══ */
.sv-tsk {
  display: flex; align-items: center;
  padding: 12px 0; border-bottom: 1px solid var(--neutral-border);
}
.sv-tsk:last-of-type { border-bottom: none; padding-bottom: 0; }
.sv-tsk:first-of-type { padding-top: 0; }

.sv-tsk-body { flex: 1; display: flex; flex-direction: column; gap: 2px; }
.sv-tsk-lbl { font-size: 14px; font-weight: 600; color: var(--ink); }
.sv-tsk-meta { font-size: 12px; color: var(--neutral-muted); }

.sv-badge {
  font-size: 11px; font-weight: 600; padding: 3px 10px; border-radius: 999px;
  flex-shrink: 0;
  color: var(--neutral-muted);
}
.sv-badge.done { background: var(--smart-teal-tint); color: var(--smart-teal); }
.sv-badge.prog { background: #f3f5f0; color: #b8863a; }
.sv-arr { font-size: 18px; color: var(--smart-teal); flex-shrink: 0; }

@media (max-width: 900px) {
  .scene-title { font-size: 1.6rem; margin-bottom: 28px; }
}
@media (max-width: 820px) {
  .journey-sticky { height: auto; position: relative; overflow: visible; }
  .journey-stage-wrapper { height: auto; }
  .journey-slider { flex-direction: column; transform: none !important; transition: none !important; }
  .stage {
    height: auto; min-height: auto;
    padding: 48px var(--wrap-pad);
    opacity: 1 !important; transform: none !important;
  }
  .stage.prev, .stage.next { opacity: 1 !important; transform: none !important; }
  .scene { opacity: 1 !important; transform: none !important; }
  .scene-title { font-size: 1.5rem; margin-bottom: 24px; }
  .scene-visual { max-width: 100%; }
}
@media (max-width: 620px) {
  .stage { padding: 36px var(--wrap-pad, 18px); }
  .scene-title { font-size: 1.35rem; }
  .sv-card { padding: 16px; }
  .sv-msg > div { max-width: 85%; font-size: 12px; }
  .sv-reco { padding: 12px 14px; }
  .sv-reco-dept { font-size: 15px; }
  .sv-reg-av { width: 36px; height: 36px; font-size: 14px; }
  .sv-reg-grid { gap: 6px; margin-bottom: 14px; }
  .sv-reg-grid span { padding: 6px; font-size: 12px; }
  .sv-dx { padding: 12px 0; }
  .sv-dx-h { font-size: 12px; }
  .sv-dx-p { font-size: 12px; }
  .sv-tsk { padding: 10px 0; }
  .sv-tsk-lbl { font-size: 13px; }
  .sv-tsk-meta { font-size: 11px; }
}
@media (max-width: 400px) {
  .stage { padding: 28px var(--wrap-pad, 14px); }
  .scene-title { font-size: 1.2rem; }
  .sv-card { padding: 12px; border-radius: 12px; }
  .sv-reg-grid { grid-template-columns: repeat(3, 1fr); gap: 4px; }
  .sv-reg-grid span { padding: 5px; font-size: 11px; }
}
</style>
