<template>
  <section id="journey" ref="sectionRef" class="journey" aria-labelledby="journey-title">
    <div class="journey-head">
      <div class="wrap">
        <h2 id="journey-title" class="section-title">
          一次完整的就诊,由 AI 贯穿始终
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
          <div class="stage" :class="{ active: currentIndex === 0, prev: currentIndex - 1 === 0, next: currentIndex + 1 === 0, far: Math.abs(currentIndex - 0) >= 2 }">
            <div class="scene s-triage wrap">
              <!-- 装饰光晕 -->
              <div class="scene-glow g1" aria-hidden="true"></div>
              <div class="scene-glow g2" aria-hidden="true"></div>

              <span class="scene-badge">01 · AI 智能问诊</span>
              <h3 class="scene-title">说不清挂什么科?<br>AI 对话 1 分钟给你答案</h3>
              <p class="scene-desc">描述症状、回答追问、获得科室推荐。整个过程像跟一位有经验的导诊医生聊天,不需要医学知识,只需要把感受说出来。</p>

              <div class="s-triage-visual">
                <div class="s-triage-msgs">
                  <div class="s-msg ai">
                    <span class="s-msg-av ai">AI</span>
                    <div class="s-msg-b ai"><span>您好,请描述您的主要症状。头痛、发烧还是其他不适?</span></div>
                  </div>
                  <div class="s-msg usr">
                    <div class="s-msg-b usr"><span>头痛发热 3 天了,嗓子也很疼,咳嗽有痰</span></div>
                  </div>
                  <div class="s-msg ai">
                    <span class="s-msg-av ai">AI</span>
                    <div class="s-msg-b ai"><span>了解了,已根据您的症状进行分析,为您推荐以下科室:</span></div>
                  </div>
                </div>
                <div class="s-triage-card">
                  <div class="s-tc-body">
                    <span class="s-tc-label">AI 推荐就诊科室</span>
                    <span class="s-tc-dept">呼吸内科</span>
                    <div class="s-tc-row">
                      <span class="s-tc-doc">李敏 副主任医师</span>
                      <span class="s-tc-badge">今日有号</span>
                    </div>
                  </div>
                </div>
              </div>
            </div>
          </div>

          <!-- ═══ 02 预约挂号 ═══ -->
          <div class="stage" :class="{ active: currentIndex === 1, prev: currentIndex - 1 === 1, next: currentIndex + 1 === 1, far: Math.abs(currentIndex - 1) >= 2 }">
            <div class="scene s-register wrap">
              <div class="scene-glow g3" aria-hidden="true"></div>

              <span class="scene-badge">02 · 一键预约挂号</span>
              <h3 class="scene-title">查排班 · 看医生 · 选时段<br>3 步完成,全程不排队</h3>
              <p class="scene-desc">实时查看医生排班、剩余号源,预约后自动排队。到号前 30 分钟推送提醒,不再担心过号或白跑一趟。</p>

              <div class="s-reg-visual">
                <div class="s-reg-top">
                  <div class="s-reg-doctor">
                    <div class="s-reg-av">李</div>
                    <div class="s-reg-di">
                      <span class="s-reg-dn">李敏</span>
                      <span class="s-reg-dt">副主任医师 · 呼吸内科</span>
                    </div>
                    <div class="s-reg-rating">
                      <span class="s-reg-star">★</span>
                      <span class="s-reg-star">★</span>
                      <span class="s-reg-star">★</span>
                      <span class="s-reg-star">★</span>
                      <span class="s-reg-star dim">★</span>
                      <span class="s-reg-sco">4.2</span>
                    </div>
                  </div>
                </div>
                <div class="s-reg-cal">
                  <span class="s-reg-label">6 月 19 日 · 周五 · 余号充足</span>
                  <div class="s-reg-grid">
                    <span class="s-reg-slot">09:00</span>
                    <span class="s-reg-slot">09:30</span>
                    <span class="s-reg-slot">10:00</span>
                    <span class="s-reg-slot sel">10:30</span>
                    <span class="s-reg-slot">11:00</span>
                    <span class="s-reg-slot">14:00</span>
                    <span class="s-reg-slot off">15:00</span>
                    <span class="s-reg-slot off">15:30</span>
                    <span class="s-reg-slot">16:00</span>
                  </div>
                </div>
                <div class="s-reg-foot">
                  <span class="s-reg-note">到号前 30 分钟自动推送提醒 · 支持在线改签</span>
                  <span class="s-reg-cta">确认预约 →</span>
                </div>
              </div>
            </div>
          </div>

          <!-- ═══ 03 AI 辅助诊疗 ═══ -->
          <div class="stage" :class="{ active: currentIndex === 2, prev: currentIndex - 1 === 2, next: currentIndex + 1 === 2, far: Math.abs(currentIndex - 2) >= 2 }">
            <div class="scene s-consult wrap">
              <span class="scene-badge">03 · AI 辅助诊疗</span>
              <h3 class="scene-title">医生 + AI 双重确认<br>让每一次诊断都更可靠</h3>
              <p class="scene-desc">AI 实时分析病历与检查数据,提供鉴别诊断建议、处方风险拦截。医生在 AI 辅助下做判断,既保留临床经验,又获得数据支撑。</p>

              <div class="s-consult-visual">
                <div class="s-c-card teal">
                  <div class="s-c-head">
                    <span class="s-c-icn"></span>
                    <div>
                      <span class="s-c-title">AI 辅助诊断</span>
                      <span class="s-c-desc">基于病历与检查结果分析</span>
                    </div>
                    <span class="s-c-badge">已分析</span>
                  </div>
                  <div class="s-c-body">
                    <p>临床表现:发热 38.2℃,咽部充血,咳嗽有痰。<br>AI 分析:上呼吸道感染可能性较高(87%),建议血常规+C 反应蛋白检查以排除细菌感染。</p>
                  </div>
                </div>
                <div class="s-c-card sage">
                  <div class="s-c-head">
                    <span class="s-c-icn grn"></span>
                    <div>
                      <span class="s-c-title">AI 处方审核</span>
                      <span class="s-c-desc">实时药物相互作用检测</span>
                    </div>
                    <span class="s-c-badge ok">已通过</span>
                  </div>
                  <div class="s-c-body">
                    <p>硝苯地平缓释片 30mg qd · 阿莫西林 0.5g tid · 氨溴索 30mg tid<br>配伍检测通过,无相互作用风险。患者既往无相关过敏史,用药方案合理。</p>
                  </div>
                </div>
              </div>
            </div>
          </div>

          <!-- ═══ 04 复诊陪伴 ═══ -->
          <div class="stage" :class="{ active: currentIndex === 3, prev: currentIndex - 1 === 3, next: currentIndex + 1 === 3, far: Math.abs(currentIndex - 3) >= 2 }">
            <div class="scene s-review wrap">
              <div class="scene-glow g4" aria-hidden="true"></div>
              <span class="scene-badge">04 · 复诊全程陪伴</span>
              <h3 class="scene-title">诊疗结束,关怀才刚刚开始<br>每一个提醒都是为你好</h3>
              <p class="scene-desc">用药提醒、复诊预约、饮食运动建议——AI 在你离开医院后持续为你服务,直到你完全康复。</p>

              <div class="s-review-visual">
                <div class="s-rev-timeline" aria-hidden="true">
                  <span class="s-tt"></span><span class="s-tt"></span><span class="s-tt act"></span><span class="s-tt"></span>
                </div>
                <div class="s-rev-cards">
                  <div class="s-rev-card done">
                    <span class="s-rev-dot"></span>
                    <div class="s-rev-body">
                      <span class="s-rev-lbl">服用阿莫西林胶囊</span>
                      <span class="s-rev-meta">0.5g · 每日三次 · 饭后 · 剩余 5 天</span>
                    </div>
                    <span class="s-rev-badge done">已服</span>
                  </div>
                  <div class="s-rev-card">
                    <span class="s-rev-dot blu"></span>
                    <div class="s-rev-body">
                      <span class="s-rev-lbl">饮水 2000ml</span>
                      <span class="s-rev-meta">已完成 1200ml · 建议睡前再补充 800ml</span>
                    </div>
                    <span class="s-rev-badge prog">进行中</span>
                  </div>
                  <div class="s-rev-card">
                    <span class="s-rev-dot grn"></span>
                    <div class="s-rev-body">
                      <span class="s-rev-lbl">午间散步 20 分钟</span>
                      <span class="s-rev-meta">13:00 前完成 · 轻度活动有助恢复</span>
                    </div>
                    <span class="s-rev-badge">待完成</span>
                  </div>
                  <div class="s-rev-card cal">
                    <span class="s-rev-dot org"></span>
                    <div class="s-rev-body">
                      <span class="s-rev-lbl">复诊提醒</span>
                      <span class="s-rev-meta">呼吸内科 · 李敏医生 · 6 月 24 日 09:00</span>
                    </div>
                    <span class="s-rev-arrow">→</span>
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

/* sticky */
.journey-sticky { position: sticky; top: 0; height: 100vh; overflow: hidden; }
.journey-stage-wrapper { height: 100vh; }
.journey-slider { display: flex; flex-direction: column; will-change: transform; }
.journey-slider.snapping { transition: transform 0.7s cubic-bezier(0.22, 1, 0.36, 1); }

/* stage 基础 */
.stage {
  height: 100vh; display: flex; align-items: center; justify-content: center;
  transition: opacity 0.5s ease-out, transform 0.6s ease-out;
}
.stage.active { opacity: 1; transform: scale(1); }
.stage.prev { opacity: 0; transform: scale(0.92); }
.stage.next, .stage.far { opacity: 0; transform: scale(0.92); }

/* scene 入场 */
.scene {
  width: 100%; position: relative;
  display: flex; flex-direction: column;
  transition: opacity 0.7s ease-out, transform 0.8s ease-out;
}
.stage.active .scene { opacity: 1; transform: translateY(0); }
.stage:not(.active) .scene { opacity: 0; transform: translateY(30px); }

/* 装饰光晕 */
.scene-glow {
  position: absolute; border-radius: 50%; filter: blur(60px); opacity: 0.25; pointer-events: none; z-index: 0;
}
.g1 { width: 400px; height: 400px; top: -60px; right: -80px; background: radial-gradient(circle, var(--smart-teal), transparent 70%); }
.g2 { width: 300px; height: 300px; bottom: -40px; left: 20%; background: radial-gradient(circle, var(--sage), transparent 70%); opacity: 0.15; }
.g3 { width: 350px; height: 350px; top: 10%; right: 10%; background: radial-gradient(circle, var(--smart-teal), transparent 70%); opacity: 0.18; }
.g4 { width: 380px; height: 380px; bottom: -60px; right: -60px; background: radial-gradient(circle, #6bb8e8, transparent 70%); opacity: 0.15; }

/* badge / 标题 / 描述 */
.scene-badge {
  font-size: 0.78rem; font-weight: 600; letter-spacing: 0.14em;
  color: var(--smart-teal); margin-bottom: 14px; position: relative; z-index: 1;
}
.scene-title {
  font-size: clamp(2rem, 4vw, 3rem); font-weight: 700; line-height: 1.15;
  color: var(--ink); margin-bottom: 16px; letter-spacing: -0.02em;
  max-width: 16ch; position: relative; z-index: 1;
}
.scene-desc {
  font-size: 1rem; color: var(--ink-soft); line-height: 1.7;
  max-width: 48ch; margin-bottom: 36px; position: relative; z-index: 1;
}

/* ═══ 01 问诊 ═══ */
.s-triage-visual { max-width: 520px; position: relative; z-index: 1; }

.s-msg { display: flex; gap: 10px; align-items: flex-start; margin-bottom: 14px; }
.s-msg.usr { justify-content: flex-end; }
.s-msg-av {
  width: 28px; height: 28px; border-radius: 6px; flex-shrink: 0;
  display: grid; place-items: center; font-size: 10px; font-weight: 700;
}
.s-msg-av.ai { background: var(--smart-teal); color: white; }
.s-msg-b {
  max-width: 72%; padding: 10px 16px; border-radius: 14px;
  font-size: 14px; line-height: 1.55;
}
.s-msg-b.ai { background: var(--neutral-soft); color: var(--ink); border-bottom-left-radius: 4px; }
.s-msg-b.usr { background: var(--smart-teal); color: white; border-bottom-right-radius: 4px; }
.s-msg-b span { display: inline; }

.s-triage-card {
  margin-top: 6px; padding: 16px 20px;
  background: var(--smart-teal-tint-soft);
  border: 1px solid var(--smart-teal-tint);
  border-radius: 14px;
}
.s-tc-body { display: flex; flex-direction: column; gap: 4px; }
.s-tc-label { font-size: 11px; color: var(--neutral-muted); letter-spacing: 0.04em; }
.s-tc-dept { font-size: 18px; font-weight: 700; color: var(--smart-teal); margin-bottom: 4px; }
.s-tc-row { display: flex; align-items: center; gap: 12px; }
.s-tc-doc { font-size: 13px; color: var(--neutral-muted); }
.s-tc-badge {
  padding: 3px 10px; border-radius: 999px;
  font-size: 11px; font-weight: 600;
  color: white; background: var(--smart-teal);
}

/* ═══ 02 挂号 ═══ */
.s-reg-visual { max-width: 520px; position: relative; z-index: 1; }

.s-reg-doctor {
  display: flex; align-items: center; gap: 14px;
  padding: 16px 20px; background: var(--neutral-soft);
  border-radius: 14px; margin-bottom: 20px;
}
.s-reg-av {
  width: 48px; height: 48px; border-radius: 50%; flex-shrink: 0;
  background: linear-gradient(135deg, var(--smart-teal), oklch(70% 0.08 160));
  color: white; display: grid; place-items: center;
  font-size: 18px; font-weight: 700;
}
.s-reg-di { flex: 1; display: flex; flex-direction: column; gap: 2px; }
.s-reg-dn { font-size: 16px; font-weight: 700; color: var(--ink); }
.s-reg-dt { font-size: 12px; color: var(--neutral-muted); }
.s-reg-rating { display: flex; align-items: center; gap: 2px; }
.s-reg-star { font-size: 14px; color: #e8b86b; }
.s-reg-star.dim { opacity: 0.3; }
.s-reg-sco { font-size: 12px; color: var(--neutral-muted); margin-left: 4px; }

.s-reg-label { font-size: 13px; font-weight: 600; color: var(--neutral-muted); margin-bottom: 12px; display: block; }
.s-reg-grid {
  display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px;
  margin-bottom: 18px;
}
.s-reg-slot {
  padding: 10px; text-align: center; font-size: 14px; font-weight: 500;
  color: var(--ink); background: var(--neutral-soft); border-radius: 10px;
}
.s-reg-slot.sel { background: var(--smart-teal); color: white; font-weight: 700; }
.s-reg-slot.off { opacity: 0.3; text-decoration: line-through; }

.s-reg-foot { display: flex; justify-content: space-between; align-items: center; }
.s-reg-note { font-size: 12px; color: var(--neutral-muted); }
.s-reg-cta { font-size: 14px; font-weight: 700; color: var(--smart-teal); }

/* ═══ 03 诊疗 ═══ */
.s-consult-visual { max-width: 520px; display: flex; flex-direction: column; gap: 14px; position: relative; z-index: 1; }

.s-c-card {
  padding: 18px 20px; border-radius: 14px;
  background: oklch(95% 0.008 160);
}
.s-c-card.teal { background: var(--smart-teal-tint-soft); }
.s-c-card.sage { background: oklch(95% 0.01 145); }

.s-c-head {
  display: flex; align-items: center; gap: 10px; margin-bottom: 12px;
}
.s-c-icn {
  width: 36px; height: 36px; border-radius: 10px; flex-shrink: 0;
  background: var(--smart-teal);
}
.s-c-icn.grn { background: var(--sage); }
.s-c-head > div { flex: 1; }
.s-c-title { display: block; font-size: 14px; font-weight: 700; color: var(--ink); }
.s-c-desc { display: block; font-size: 11px; color: var(--neutral-muted); margin-top: 2px; }
.s-c-badge {
  font-size: 10px; font-weight: 700; padding: 3px 8px; border-radius: 999px;
  background: var(--smart-teal-tint); color: var(--smart-teal);
}
.s-c-badge.ok { background: oklch(54% 0.16 145 / 0.12); color: var(--success); }

.s-c-body p {
  margin: 0; font-size: 13px; line-height: 1.65; color: var(--neutral-muted);
}

/* ═══ 04 复诊 ═══ */
.s-review-visual { max-width: 520px; position: relative; z-index: 1; }

.s-rev-timeline {
  display: flex; gap: 12px; margin-bottom: 20px;
}
.s-tt {
  flex: 1; height: 3px; border-radius: 2px;
  background: var(--neutral-border);
  transition: background 0.5s;
}
.s-tt.act { background: var(--smart-teal); }

.s-rev-cards { display: flex; flex-direction: column; gap: 10px; }
.s-rev-card {
  display: flex; align-items: center; gap: 12px;
  padding: 14px 16px;
  background: var(--neutral-soft); border-radius: 12px;
}
.s-rev-card.done { background: var(--smart-teal-tint-soft); }
.s-rev-card.cal { background: var(--smart-teal-tint-soft); border: 1px solid var(--smart-teal-tint); }

.s-rev-dot {
  width: 36px; height: 36px; border-radius: 10px; flex-shrink: 0;
  background: linear-gradient(135deg, var(--smart-teal), oklch(70% 0.08 160));
}
.s-rev-dot.blu { background: linear-gradient(135deg, #6bb8e8, #8ac9f0); }
.s-rev-dot.grn { background: linear-gradient(135deg, var(--sage), oklch(75% 0.06 145)); }
.s-rev-dot.org { background: linear-gradient(135deg, #e8b86b, #f0d48a); }

.s-rev-body { flex: 1; display: flex; flex-direction: column; gap: 2px; }
.s-rev-lbl { font-size: 14px; font-weight: 600; color: var(--ink); }
.s-rev-meta { font-size: 12px; color: var(--neutral-muted); }

.s-rev-badge {
  font-size: 11px; font-weight: 600; padding: 3px 10px; border-radius: 999px;
  color: var(--neutral-muted);
}
.s-rev-badge.done { color: white; background: var(--smart-teal); }
.s-rev-badge.prog { color: #e88b3a; background: #f5e0c8; }
.s-rev-arrow { font-size: 20px; color: var(--smart-teal); }

@media (max-width: 768px) {
  .scene-title { font-size: 1.6rem; }
  .scene-desc { font-size: 0.92rem; }
  .s-reg-grid { grid-template-columns: repeat(3, 1fr); gap: 6px; }
  .s-reg-foot { flex-direction: column; gap: 10px; align-items: flex-start; }
}
@media (max-width: 640px) {
  .journey-sticky { height: auto; position: relative; overflow: visible; }
  .journey-slider { flex-direction: column; transform: none !important; transition: none !important; }
  .stage { height: auto; min-height: 90vh; padding: 60px 0; opacity: 1 !important; transform: none !important; }
  .scene { opacity: 1 !important; transform: none !important; }
}
</style>
