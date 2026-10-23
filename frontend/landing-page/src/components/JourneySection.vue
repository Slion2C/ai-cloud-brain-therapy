<template>
  <section id="journey" ref="sectionRef" class="journey" aria-labelledby="journey-title">
    <div class="journey-head">
      <div class="wrap">
        <span class="journey-kicker">真实就诊闭环</span>
        <h2 id="journey-title" class="section-title">患者问诊,医生确认,AI 贯穿每一步</h2>
        <p class="section-sub">从症状、分诊和挂号,到影像、检验、病历与处方审核,每个建议都有来源并等待合适的人工确认。</p>
        <div class="journey-flow-key" aria-label="真实就诊流程">
          <span class="flow-chip flow-patient"><i aria-hidden="true"></i>患者问诊</span>
          <span class="flow-arrow" aria-hidden="true">→</span>
          <span class="flow-chip flow-ai"><i aria-hidden="true"></i>AI 分诊</span>
          <span class="flow-arrow" aria-hidden="true">→</span>
          <span class="flow-chip flow-doctor"><i aria-hidden="true"></i>医生确认</span>
          <span class="flow-arrow" aria-hidden="true">→</span>
          <span class="flow-chip flow-evidence"><i aria-hidden="true"></i>影像 · 检验</span>
          <span class="flow-arrow" aria-hidden="true">→</span>
          <span class="flow-chip flow-safe"><i aria-hidden="true"></i>安全输出</span>
        </div>
      </div>
    </div>

    <div class="journey-sticky">
      <NeuralScene class="journey-ambient" :active-stage="activeStageId" />
      <div class="journey-stage-wrapper">
        <div class="journey-slider" :class="{ snapping: isSnapping }" :style="sliderStyle">
          <article
            v-for="(phase, index) in journeyStages"
            :key="phase.id"
            class="stage"
            :class="{ active: currentIndex === index, prev: currentIndex - 1 === index, next: currentIndex + 1 === index }"
            :aria-labelledby="`phase-title-${phase.id}`"
          >
            <div class="scene wrap">
              <div class="scene-copy">
                <span class="scene-badge">{{ phase.label }}</span>
                <h3 :id="`phase-title-${phase.id}`" class="scene-title">{{ phase.title }}</h3>
                <p class="scene-summary">{{ phase.summary }}</p>
                <div class="scene-meta">
                  <span class="role-pill"><i aria-hidden="true"></i>{{ roleLabel(phase) }}</span>
                  <span class="gate-pill" :class="gateClass(phase.gate)">{{ gateLabel(phase.gate) }}</span>
                </div>
                <div class="evidence-list" aria-label="证据来源">
                  <span v-for="evidence in phase.evidence" :key="evidence" class="evidence-chip">{{ evidenceLabel(evidence) }}</span>
                </div>
                <button type="button" class="scene-jump" :aria-current="currentIndex === index ? 'step' : undefined" @click="selectPhase(index)">
                  {{ currentIndex === index ? '当前流程' : '查看这一步' }} <span aria-hidden="true">→</span>
                </button>
              </div>

              <div class="scene-visual">
                <div v-if="phase.id === 'consult-and-triage'" class="sv-card consult-card" aria-label="AI 问诊与分诊示意">
                  <div class="card-topline"><span class="live-dot"></span><span>AI 多轮问诊</span><span class="route">/triage</span></div>
                  <div class="chat-row ai"><span class="chat-avatar">AI</span><p>请描述最困扰你的症状和持续时间。</p></div>
                  <div class="chat-row patient"><p>咳嗽、发热 3 天,活动后更明显。</p></div>
                  <div class="chat-row ai"><span class="chat-avatar">AI</span><p>已提取主诉,正在核对风险信号和知识依据。</p></div>
                  <div class="recommendation">
                    <div><small>推荐方向 · 待医生确认</small><strong>呼吸内科</strong></div>
                    <span class="risk-tag">需要复核</span>
                  </div>
                </div>

                <div v-else-if="phase.id === 'booking'" class="sv-card booking-card" aria-label="预约挂号示意">
                  <div class="card-topline"><span class="step-number">02</span><span>预约挂号</span><span class="route">/registration</span></div>
                  <div class="booking-context"><strong>呼吸内科</strong><span>AI 推荐科室 · 可用号源实时查询</span></div>
                  <div class="slot-grid" aria-label="可预约时间段">
                    <span>09:00</span><span>09:30</span><span class="selected">10:00</span><span>10:30</span><span>14:00</span><span>14:30</span>
                  </div>
                  <div class="booking-footer"><span>预约信息将进入医生工作台</span><strong>确认预约 →</strong></div>
                </div>

                <div v-else-if="phase.id === 'clinical-review'" class="sv-card evidence-card" aria-label="医生接诊和检查检验示意">
                  <div class="card-topline"><span class="step-number">03</span><span>医生接诊与证据复核</span><span class="route">/workbench</span></div>
                  <div class="review-header"><span class="doctor-mark">D</span><div><strong>医生工作台</strong><small>问诊摘要 · 待确认</small></div><span class="review-state">REVIEW_REQUIRED</span></div>
                  <div class="evidence-row"><span class="evidence-icon vision">影</span><div><strong>胸部影像</strong><small>来源已绑定 · VISION</small></div><span>查看</span></div>
                  <div class="evidence-row"><span class="evidence-icon lab">检</span><div><strong>血常规</strong><small>白细胞结果 · LAB</small></div><span>已回传</span></div>
                  <div class="review-note"><span>AI 建议仅供辅助</span><strong>医生确认后继续</strong></div>
                </div>

                <div v-else class="sv-card safe-output-card" aria-label="病历处方和患者结果示意">
                  <div class="card-topline"><span class="step-number">04</span><span>病历与处方安全门控</span><span class="route">/prescription-review</span></div>
                  <div class="output-row"><span class="output-icon">文</span><div><strong>AI 病历草稿</strong><small>/ai-records · 医生可编辑</small></div><span class="confirmed">待确认</span></div>
                  <div class="output-row"><span class="output-icon rx">药</span><div><strong>处方审核</strong><small>禁忌与相互作用检查</small></div><span class="confirmed">已通过</span></div>
                  <div class="patient-result"><span>患者端</span><strong>病历 · 检查结果 · 处方</strong><small>/records/medical · /records/prescriptions</small></div>
                </div>
              </div>
            </div>
          </article>
        </div>
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import NeuralScene from './NeuralScene.vue'
import { careJourney, careJourneyPhases, getCareStagesForPhase, type CareEvidence, type CareGate, type CareJourneyPhase } from '@/data/careJourney'

const sectionRef = ref<HTMLElement | null>(null)
const currentIndex = ref(0)
const isSnapping = ref(false)
let ticking = false
let scrollTimer: ReturnType<typeof setTimeout> | null = null

const journeyStages = careJourneyPhases
const activePhase = computed(() => journeyStages[currentIndex.value] || journeyStages[0])
const activeStageId = computed(() => getCareStagesForPhase(activePhase.value)[0]?.id || careJourney[0].id)
const sliderStyle = computed(() => ({ transform: `translateY(-${currentIndex.value * 100}vh)` }))

const EVIDENCE_LABELS: Record<CareEvidence, string> = { RULE: '规则依据', RAG: '知识检索', VISION: '影像来源', LAB: '检验来源', TOOL: '业务工具' }
const ROLE_LABELS: Record<string, string> = { PATIENT: '患者端', AI: 'AI 辅助', DOCTOR: '医生端', EXAM: '影像工作台', LAB: '检验工作台' }

function evidenceLabel(value: CareEvidence) { return EVIDENCE_LABELS[value] }
function gateLabel(value: CareGate) { return value === 'READY_FOR_REVIEW' ? '可进入复核' : value === 'BLOCKED' ? '已阻断' : '需要人工确认' }
function gateClass(value: CareGate) { return value.toLowerCase().replace(/_/g, '-') }
function roleLabel(phase: CareJourneyPhase) { return ROLE_LABELS[getCareStagesForPhase(phase)[0]?.role || 'AI'] || 'AI 辅助' }

function selectPhase(index: number) {
  currentIndex.value = Math.max(0, Math.min(journeyStages.length - 1, index))
  isSnapping.value = true
  if (scrollTimer) clearTimeout(scrollTimer)
  scrollTimer = setTimeout(() => { isSnapping.value = false }, 450)
}

function handleScroll() {
  if (!sectionRef.value || ticking) return
  ticking = true
  requestAnimationFrame(() => {
    const rect = sectionRef.value?.getBoundingClientRect()
    const sectionHeight = sectionRef.value?.offsetHeight || 0
    const headHeight = 220
    const adjustedRange = sectionHeight - window.innerHeight - headHeight
    if (!rect || adjustedRange <= 0) { ticking = false; return }
    const progress = Math.max(0, Math.min(1, (-rect.top - headHeight) / adjustedRange))
    selectPhase(Math.round(progress * (journeyStages.length - 1)))
    ticking = false
  })
}

onMounted(() => { window.addEventListener('scroll', handleScroll, { passive: true }); handleScroll() })
onUnmounted(() => { window.removeEventListener('scroll', handleScroll); if (scrollTimer) clearTimeout(scrollTimer) })
</script>

<style scoped>
.journey { position: relative; height: calc(220px + 400vh); background: var(--bg-cream); overflow: clip; }
.journey-head { text-align: center; padding: 108px 0 56px; }
.journey-kicker { display: inline-block; margin-bottom: 16px; color: var(--smart-teal); font-size: .76rem; font-weight: 750; letter-spacing: .16em; }
.section-title { margin-bottom: 14px; color: var(--ink); font-size: clamp(1.9rem, 3.7vw, 3rem); font-weight: 780; line-height: 1.16; letter-spacing: -.035em; }
.section-sub { max-width: 700px; margin: 0 auto; color: var(--ink-soft); font-size: 1.03rem; line-height: 1.7; }
.journey-flow-key { display: flex; justify-content: center; align-items: center; flex-wrap: wrap; gap: 8px; max-width: 960px; margin: 28px auto 0; }
.flow-chip { display: inline-flex; align-items: center; gap: 7px; min-height: 34px; padding: 7px 12px; border: 1px solid color-mix(in oklch, var(--neutral-border) 72%, var(--smart-teal)); border-radius: 999px; background: color-mix(in oklch, var(--neutral-surface) 88%, transparent); color: var(--ink-soft); font-size: .76rem; font-weight: 680; box-shadow: 0 5px 15px rgba(36, 91, 80, .05); }
.flow-chip i { width: 7px; height: 7px; border-radius: 50%; background: var(--smart-teal); box-shadow: 0 0 0 4px var(--smart-teal-tint); }
.flow-ai i { background: #8a70c7; box-shadow: 0 0 0 4px rgba(138,112,199,.14); }
.flow-doctor i { background: #d18b42; box-shadow: 0 0 0 4px rgba(209,139,66,.14); }
.flow-evidence i { background: #6c8bd9; box-shadow: 0 0 0 4px rgba(108,139,217,.14); }
.flow-safe i { background: #2f9b72; box-shadow: 0 0 0 4px rgba(47,155,114,.14); }
.flow-arrow { color: var(--neutral-faint); font-size: 1rem; font-weight: 700; }
.journey-sticky { position: sticky; top: 0; height: 100vh; overflow: hidden; isolation: isolate; }
.journey-sticky :deep(.journey-ambient) { z-index: 0; opacity: .2; mix-blend-mode: normal; filter: saturate(.86); }
.journey-stage-wrapper { height: 100vh; }
.journey-slider { position: relative; z-index: 2; display: flex; flex-direction: column; will-change: transform; }
.journey-slider.snapping { transition: transform .7s cubic-bezier(.22,1,.36,1); }
.stage { height: 100vh; display: flex; align-items: center; justify-content: center; transition: opacity .45s ease, transform .55s ease; }
.stage.active { opacity: 1; transform: scale(1); }
.stage.prev, .stage.next { opacity: 0; transform: scale(.94); }
.scene { width: 100%; display: grid; grid-template-columns: minmax(0, 1fr) minmax(340px, 520px); column-gap: clamp(38px, 8vw, 118px); align-items: center; }
.scene-copy { min-width: 0; }
.stage:not(.active) .scene-copy, .stage:not(.active) .scene-visual { opacity: 0; transform: translateY(20px); }
.stage.active .scene-copy, .stage.active .scene-visual { opacity: 1; transform: none; transition: opacity .65s ease, transform .7s cubic-bezier(.22,1,.36,1); }
.scene-badge { display: block; margin-bottom: 16px; color: var(--smart-teal); font-size: .76rem; font-weight: 750; letter-spacing: .13em; }
.scene-title { max-width: 15ch; margin: 0 0 18px; color: var(--ink); font-size: clamp(2rem, 4vw, 3.2rem); font-weight: 780; line-height: 1.12; letter-spacing: -.035em; }
.scene-summary { max-width: 48ch; margin: 0; color: var(--ink-soft); font-size: 1rem; line-height: 1.72; }
.scene-meta, .evidence-list { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; margin-top: 24px; }
.role-pill, .gate-pill, .evidence-chip { display: inline-flex; align-items: center; gap: 6px; min-height: 28px; padding: 5px 9px; border-radius: 999px; font-size: .72rem; font-weight: 700; }
.role-pill { color: var(--smart-teal); background: var(--smart-teal-tint-soft); border: 1px solid var(--smart-teal-tint); }
.role-pill i { width: 6px; height: 6px; border-radius: 50%; background: currentColor; }
.gate-pill { border: 1px solid rgba(209,139,66,.26); background: rgba(209,139,66,.1); color: #aa6c2d; }
.gate-pill.ready-for-review { border-color: rgba(47,155,114,.25); background: rgba(47,155,114,.1); color: #2c815f; }
.gate-pill.blocked { border-color: rgba(197,80,73,.25); background: rgba(197,80,73,.1); color: #b34e48; }
.evidence-chip { color: var(--neutral-muted); background: var(--neutral-surface); border: 1px solid var(--neutral-border); }
.scene-jump { display: inline-flex; align-items: center; gap: 8px; margin-top: 28px; padding: 0; color: var(--smart-teal); font-size: .86rem; font-weight: 750; }
.scene-jump span { transition: transform .25s ease; }
.scene-jump:hover span { transform: translateX(4px); }
.scene-visual { width: 100%; max-width: 520px; justify-self: end; }
.sv-card { position: relative; overflow: hidden; min-height: 286px; padding: 22px; border: 1px solid color-mix(in oklch, var(--neutral-border) 82%, white); border-radius: 20px; background: color-mix(in oklch, var(--neutral-surface) 91%, transparent); box-shadow: 0 24px 70px rgba(42,93,82,.14), 0 2px 12px rgba(42,93,82,.06); backdrop-filter: blur(18px); }
.sv-card::before { content: ''; position: absolute; inset: 0; pointer-events: none; opacity: .5; background: linear-gradient(120deg, transparent 0 34%, rgba(255,255,255,.66) 47%, transparent 60%), linear-gradient(rgba(41,137,119,.035) 1px, transparent 1px), linear-gradient(90deg, rgba(41,137,119,.035) 1px, transparent 1px); background-size: auto, 24px 24px, 24px 24px; }
.sv-card > * { position: relative; z-index: 1; }
.card-topline { display: flex; align-items: center; gap: 9px; margin-bottom: 20px; color: var(--ink); font-size: .86rem; font-weight: 750; }
.card-topline .route { margin-left: auto; color: var(--neutral-faint); font: 600 .68rem ui-monospace, SFMono-Regular, Consolas, monospace; }
.live-dot { width: 8px; height: 8px; border-radius: 50%; background: var(--smart-teal); box-shadow: 0 0 0 5px var(--smart-teal-tint); }
.step-number { display: grid; place-items: center; width: 25px; height: 25px; border-radius: 8px; background: var(--smart-teal); color: #fff; font-size: .7rem; }
.chat-row { display: flex; gap: 8px; margin-bottom: 12px; align-items: flex-start; }
.chat-row.patient { justify-content: flex-end; }
.chat-row p { max-width: 80%; margin: 0; padding: 9px 12px; border-radius: 12px; background: #f1f4ef; color: var(--ink); font-size: .78rem; line-height: 1.45; }
.chat-row.patient p { background: var(--smart-teal); color: #fff; border-bottom-right-radius: 4px; }
.chat-avatar { display: grid; place-items: center; width: 25px; height: 25px; flex: 0 0 auto; border-radius: 7px; background: var(--smart-teal); color: #fff; font-size: .64rem; font-weight: 800; }
.recommendation { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-top: 8px; padding: 13px 15px; border: 1px solid var(--smart-teal-tint); border-radius: 12px; background: var(--smart-teal-tint-soft); }
.recommendation small, .booking-context span, .review-header small, .evidence-row small, .output-row small, .patient-result small { display: block; color: var(--neutral-muted); font-size: .67rem; line-height: 1.45; }
.recommendation strong { display: block; margin-top: 2px; color: var(--smart-teal); font-size: 1rem; }
.risk-tag, .review-state { padding: 4px 8px; border-radius: 999px; color: #aa6c2d; background: rgba(209,139,66,.12); font-size: .65rem; font-weight: 750; white-space: nowrap; }
.booking-context { display: flex; align-items: baseline; justify-content: space-between; gap: 12px; margin-bottom: 18px; }
.booking-context strong { color: var(--smart-teal); font-size: 1.1rem; }
.slot-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 9px; }
.slot-grid span { padding: 10px 6px; border-radius: 9px; background: #f1f4ef; color: var(--ink); text-align: center; font-size: .78rem; }
.slot-grid .selected { background: var(--smart-teal); color: #fff; font-weight: 750; box-shadow: 0 7px 18px var(--smart-teal-tint); }
.booking-footer { display: flex; align-items: center; justify-content: space-between; gap: 10px; margin-top: 22px; color: var(--neutral-muted); font-size: .67rem; }
.booking-footer strong { color: var(--smart-teal); font-size: .78rem; }
.review-header, .evidence-row, .output-row { display: flex; align-items: center; gap: 10px; }
.review-header { padding-bottom: 14px; border-bottom: 1px solid var(--neutral-border); }
.doctor-mark, .evidence-icon, .output-icon { display: grid; place-items: center; width: 32px; height: 32px; flex: 0 0 auto; border-radius: 10px; background: rgba(209,139,66,.13); color: #aa6c2d; font-size: .76rem; font-weight: 800; }
.review-header > div, .evidence-row > div, .output-row > div { min-width: 0; flex: 1; }
.review-header strong, .evidence-row strong, .output-row strong { display: block; color: var(--ink); font-size: .78rem; }
.review-state { margin-left: auto; font-size: .58rem; }
.evidence-row { padding: 14px 0; border-bottom: 1px solid var(--neutral-border); }
.evidence-icon.vision { background: rgba(108,139,217,.14); color: #5d78c2; }
.evidence-icon.lab { background: rgba(138,112,199,.14); color: #785fbb; }
.evidence-row > span:last-child { color: var(--smart-teal); font-size: .68rem; font-weight: 700; }
.review-note { display: flex; align-items: center; justify-content: space-between; gap: 10px; margin-top: 18px; color: var(--neutral-muted); font-size: .68rem; }
.review-note strong { color: #aa6c2d; }
.output-row { padding: 14px 0; border-bottom: 1px solid var(--neutral-border); }
.output-icon { background: var(--smart-teal-tint); color: var(--smart-teal); }
.output-icon.rx { background: rgba(209,139,66,.13); color: #aa6c2d; }
.confirmed { color: #2c815f; font-size: .68rem; font-weight: 750; }
.patient-result { margin-top: 18px; padding: 13px 15px; border-radius: 12px; background: #f1f4ef; }
.patient-result span { color: var(--neutral-muted); font-size: .66rem; }
.patient-result strong { display: block; margin-top: 3px; color: var(--ink); font-size: .86rem; }
@media (max-width: 900px) { .scene { grid-template-columns: minmax(0,1fr) minmax(300px, 420px); column-gap: 34px; } .scene-title { font-size: 2rem; } }
@media (max-width: 820px) {
  .journey { height: auto; overflow: visible; }
  .journey-sticky { position: relative; height: auto; overflow: visible; }
  .journey-sticky :deep(.journey-ambient) { opacity: .1; }
  .journey-stage-wrapper { height: auto; }
  .journey-slider { transform: none !important; transition: none !important; }
  .stage, .stage.prev, .stage.next { height: auto; min-height: 0; padding: 52px var(--wrap-pad); opacity: 1; transform: none; }
  .scene { display: flex; flex-direction: column; align-items: stretch; gap: 26px; }
  .stage:not(.active) .scene-copy, .stage:not(.active) .scene-visual, .stage.active .scene-copy, .stage.active .scene-visual { opacity: 1; transform: none; }
  .scene-title { max-width: 18ch; margin-bottom: 12px; }
  .scene-visual { max-width: 100%; }
}
@media (max-width: 620px) {
  .journey-head { padding: 76px 0 42px; }
  .section-title { font-size: clamp(1.7rem, 7vw, 2.3rem); }
  .section-sub { font-size: .9rem; }
  .journey-flow-key { gap: 6px; margin-top: 22px; }
  .flow-chip { padding: 6px 8px; font-size: .68rem; }
  .flow-arrow { font-size: .82rem; }
  .stage, .stage.prev, .stage.next { padding: 38px var(--wrap-pad, 18px); }
  .scene-title { font-size: 1.55rem; }
  .sv-card { min-height: 0; padding: 17px; border-radius: 16px; }
  .card-topline { font-size: .78rem; }
  .card-topline .route { font-size: .58rem; }
  .booking-context { display: block; }
  .booking-context span { margin-top: 3px; }
  .scene-meta { margin-top: 17px; }
  .evidence-list { margin-top: 10px; }
}
</style>
