<template>
  <section class="section companion-page">
    <div class="container stack companion-stack">
      <div class="page-head" v-animate>
        <nav class="breadcrumb" aria-label="breadcrumb">
          <router-link to="/">首页</router-link>
          <span class="sep">/</span>
          <span class="current">健康副驾</span>
        </nav>
        <div class="eyebrow">AI HEALTH COPILOT</div>
        <h1 class="h1">把今天的感受，变成下一步</h1>
        <p class="lead">健康副驾会读懂你的近期就诊信息，再把它翻译成今天能完成的小行动。它帮助你准备就医、观察变化，也会明确告诉你什么时候应该找医生。</p>
      </div>

      <div class="intro-grid" v-animate>
        <div class="intro-panel">
          <div class="intro-mark" aria-hidden="true">
            <svg viewBox="0 0 32 32" fill="none" stroke="currentColor" stroke-width="1.7">
              <path d="M16 27s-9-5.8-9-13.4A5.2 5.2 0 0 1 16 10a5.2 5.2 0 0 1 9 3.6C25 21.2 16 27 16 27Z" stroke-linejoin="round" />
              <path d="M11.5 16h9M16 11.5v9" stroke-linecap="round" />
            </svg>
          </div>
          <div>
            <h2>先理解，再行动</h2>
            <p>每次生成都会展示依据、置信度和安全边界。你可以补充感受，也可以只用已有记录开始。</p>
          </div>
        </div>
        <div class="how-panel" aria-label="健康副驾工作方式">
          <div v-for="item in workflow" :key="item.step" class="how-item">
            <span class="how-step">{{ item.step }}</span>
            <div>
              <strong>{{ item.title }}</strong>
              <span>{{ item.description }}</span>
            </div>
          </div>
        </div>
      </div>

      <div class="builder card" v-animate>
        <div class="builder-head">
          <div>
            <span class="section-kicker">今天的入口</span>
            <h2 class="h2">你现在最想照顾什么？</h2>
          </div>
          <span class="badge badge-accent">不做诊断，只做整理</span>
        </div>

        <div class="focus-row" role="list" aria-label="关注方向">
          <button
            v-for="item in focusOptions"
            :key="item.value"
            type="button"
            class="focus-chip"
            :class="{ active: focus === item.value }"
            @click="focus = item.value"
          >
            <span class="focus-chip-icon" v-html="item.icon" aria-hidden="true"></span>
            {{ item.label }}
          </button>
        </div>

        <label class="feeling-label" for="feeling">补充一句今天的感受 <span>可选</span></label>
        <textarea
          id="feeling"
          v-model="feeling"
          class="feeling-input"
          rows="3"
          maxlength="160"
          placeholder="例如：昨晚睡得不太好，下午有一点胸闷，休息后缓解。"
        ></textarea>
        <div class="builder-foot">
          <span class="privacy-note">
            <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" aria-hidden="true"><path d="M10 2l6 2v5c0 4-2.6 7-6 9-3.4-2-6-5-6-9V4l6-2Z"/><path d="m7.2 10 1.8 1.8 3.8-4" stroke-linecap="round" stroke-linejoin="round"/></svg>
            仅用于本次健康计划
          </span>
          <button type="button" class="btn btn-primary" :disabled="loading" @click="createPlan">
            <span v-if="loading" class="spinner spinner-sm"></span>
            {{ loading ? '正在整理…' : plan ? '重新生成计划' : '生成今日计划' }}
          </button>
        </div>
        <p v-if="error" class="error-text" role="alert">{{ error }}</p>
      </div>

      <div v-if="!plan && !loading" class="starter" v-animate>
        <div class="starter-icon" aria-hidden="true">✦</div>
        <div>
          <h2>你的健康信息还没有被串起来</h2>
          <p>生成后，你会看到行动卡、需要观察的信号，以及下次和医生沟通时可以直接使用的问题。</p>
        </div>
      </div>

      <template v-if="plan">
        <section class="plan-card" v-animate aria-labelledby="plan-title">
          <div class="plan-topline">
            <span class="section-kicker">今日健康计划 · {{ formatTime(plan.generatedAt) }}</span>
            <span class="confidence" :aria-label="`建议置信度 ${plan.confidence}%`">
              <span class="confidence-ring" :style="{ '--progress': `${plan.confidence * 3.6}deg` }">{{ plan.confidence }}%</span>
              <span>建议置信度</span>
            </span>
          </div>
          <div class="plan-intro">
            <div class="plan-avatar" aria-hidden="true">AI</div>
            <div>
              <h2 id="plan-title">{{ plan.greeting }}</h2>
              <p>{{ plan.summary }}</p>
            </div>
          </div>
          <div class="plan-meta">
            <span class="badge badge-accent">关注：{{ plan.focus }}</span>
            <span class="badge" :class="plan.modelUsed ? 'badge-success' : 'badge-neutral'">{{ plan.modelUsed ? '模型生成' : '规则兜底' }}</span>
            <span class="meta-copy">已结合 {{ plan.evidence.length }} 项近期信息</span>
          </div>
          <AiNotice :fallback="!plan.modelUsed" />
        </section>

        <section class="action-section" v-animate aria-labelledby="action-title">
          <div class="section-heading-row">
            <div>
              <span class="section-kicker">ACTION LOOP</span>
              <h2 id="action-title" class="h2">今天只做三件小事</h2>
            </div>
            <span class="progress-copy">已完成 {{ completedCount }} / {{ plan.actions.length }}</span>
          </div>
          <div class="action-grid">
            <article v-for="action in plan.actions" :key="action.id" class="action-card" :class="{ done: isCompleted(action.id) }">
              <button class="action-check" type="button" :aria-label="`${isCompleted(action.id) ? '取消完成' : '完成'}：${action.title}`" @click="toggleAction(action.id)">
                <svg v-if="isCompleted(action.id)" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="2"><path d="m4 10 4 4 8-8" stroke-linecap="round" stroke-linejoin="round"/></svg>
                <span v-else></span>
              </button>
              <div class="action-body">
                <div class="action-type">{{ actionTypeLabel(action.type) }} · {{ action.duration }}</div>
                <h3>{{ action.title }}</h3>
                <p>{{ action.description }}</p>
              </div>
            </article>
          </div>
        </section>

        <div class="detail-grid">
          <section class="detail-card" v-animate aria-labelledby="signals-title">
            <div class="detail-card-head">
              <span class="detail-icon detail-icon--warn" aria-hidden="true">⌁</span>
              <div><span class="section-kicker">NOTICE</span><h2 id="signals-title">接下来留意这些信号</h2></div>
            </div>
            <ul class="signal-list">
              <li v-for="signal in plan.signals" :key="signal"><span class="signal-dot"></span>{{ signal }}</li>
            </ul>
          </section>

          <section class="detail-card" v-animate aria-labelledby="evidence-title">
            <div class="detail-card-head">
              <span class="detail-icon detail-icon--accent" aria-hidden="true">◌</span>
              <div><span class="section-kicker">WHY THIS PLAN</span><h2 id="evidence-title">建议来自哪里</h2></div>
            </div>
            <div class="evidence-list">
              <div v-for="evidence in plan.evidence" :key="evidence.label" class="evidence-row">
                <span class="evidence-label">{{ evidence.label }}</span>
                <div><strong>{{ evidence.value }}</strong><small>{{ evidence.source }}</small></div>
              </div>
            </div>
          </section>
        </div>

        <section class="questions-card" v-animate aria-labelledby="questions-title">
          <div class="questions-copy">
            <span class="section-kicker">NEXT VISIT</span>
            <h2 id="questions-title">下次见医生，可以这样问</h2>
            <p>把模糊的担心变成可回答的问题，减少就诊时“想不起来”。</p>
          </div>
          <ul class="question-list">
            <li v-for="question in plan.questions" :key="question">
              <span>?</span>{{ question }}
            </li>
          </ul>
        </section>

        <aside class="safety-note" role="note">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" aria-hidden="true"><circle cx="12" cy="12" r="9"/><path d="M12 10v5M12 7.5h.01" stroke-linecap="round"/></svg>
          <p>{{ plan.safetyNote }}</p>
        </aside>
      </template>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import AiNotice from '@/components/AiNotice.vue'
import { useCompanion } from '@/composables/useCompanion'
import type { CompanionPlan } from '@/types'

const { plan, loading, error, generatePlan } = useCompanion()
const feeling = ref('')
const focus = ref('综合恢复')
const completedActionIds = ref<string[]>([])

const workflow = [
  { step: '01', title: '汇总', description: '读取你的近期诊疗记录' },
  { step: '02', title: '解释', description: '说明建议和信息来源' },
  { step: '03', title: '行动', description: '拆成今天能完成的小事' },
]

const focusOptions = [
  { value: '综合恢复', label: '整体状态', icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5"><path d="M10 17s-6-3.7-6-8.5A3.2 3.2 0 0 1 10 6a3.2 3.2 0 0 1 6 2.5C16 13.3 10 17 10 17Z"/></svg>' },
  { value: '睡眠', label: '睡眠恢复', icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5"><path d="M16.5 12.5A6.5 6.5 0 0 1 7.5 3.5a6.5 6.5 0 1 0 9 9Z"/></svg>' },
  { value: '症状观察', label: '症状变化', icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5"><path d="M2.5 10h3l1.5-4 3 8 1.8-4H17.5" stroke-linecap="round" stroke-linejoin="round"/></svg>' },
  { value: '用药管理', label: '用药节奏', icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5"><rect x="3" y="3" width="14" height="14" rx="3"/><path d="M7 10h6M10 7v6" stroke-linecap="round"/></svg>' },
]

const completedCount = computed(() => plan.value?.actions.filter(action => completedActionIds.value.includes(action.id)).length || 0)

function isCompleted(id: string) {
  return completedActionIds.value.includes(id)
}

function toggleAction(id: string) {
  completedActionIds.value = isCompleted(id)
    ? completedActionIds.value.filter(item => item !== id)
    : [...completedActionIds.value, id]
  localStorage.setItem('companion-completed-actions', JSON.stringify(completedActionIds.value))
}

function actionTypeLabel(type: CompanionPlan['actions'][number]['type']) {
  return { observe: '观察', act: '行动', care: '照护' }[type]
}

function formatTime(value: string) {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '刚刚'
  return `${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`
}

async function createPlan() {
  try {
    await generatePlan({ feeling: feeling.value, focus: focus.value, completedActionIds: completedActionIds.value })
  } catch {
    // 错误信息已由 useCompanion 写入 error 并在页面内展示
  }
}

onMounted(() => {
  try {
    const saved = JSON.parse(localStorage.getItem('companion-completed-actions') || '[]')
    if (Array.isArray(saved)) completedActionIds.value = saved.filter(item => typeof item === 'string')
  } catch {
    completedActionIds.value = []
  }
})
</script>

<style scoped>
.companion-stack { gap: var(--gap-lg); }
.page-head { max-width: 760px; }
.page-head .eyebrow { margin-top: 24px; margin-bottom: 10px; }
.page-head .h1 { max-width: 680px; }
.intro-grid { display: grid; grid-template-columns: minmax(0, 1.15fr) minmax(320px, .85fr); gap: var(--gap-md); }
.intro-panel, .how-panel { min-height: 150px; border: 1px solid var(--border); border-radius: var(--radius-lg); background: var(--surface); padding: var(--gap-lg); }
.intro-panel { display: flex; align-items: flex-start; gap: var(--gap-md); background: var(--accent-bg); border-color: var(--accent-soft); }
.intro-mark { display: grid; place-items: center; width: 48px; height: 48px; flex: 0 0 48px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); }
.intro-mark svg { width: 28px; height: 28px; }
.intro-panel h2 { font-size: 18px; margin-bottom: 8px; }
.intro-panel p { color: var(--muted); font-size: 14px; line-height: 1.7; }
.how-panel { display: grid; gap: 14px; }
.how-item { display: flex; align-items: flex-start; gap: 10px; }
.how-step { color: var(--accent); font: 600 11px/1 var(--font-mono); padding-top: 4px; }
.how-item strong, .how-item span:last-child { display: block; }
.how-item strong { font-size: 13px; margin-bottom: 2px; }
.how-item div span { color: var(--muted); font-size: 12px; }
.builder { padding: clamp(20px, 3vw, 32px); }
.builder-head, .builder-foot, .plan-topline, .section-heading-row { display: flex; align-items: center; justify-content: space-between; gap: var(--gap-md); }
.section-kicker { display: block; color: var(--accent); font-size: 11px; letter-spacing: .1em; font-weight: 700; margin-bottom: 6px; }
.builder-head .h2 { font-size: 22px; }
.focus-row { display: flex; flex-wrap: wrap; gap: 8px; margin: 24px 0 18px; }
.focus-chip { display: inline-flex; align-items: center; gap: 7px; border: 1px solid var(--border); border-radius: 999px; color: var(--muted); background: var(--surface); padding: 8px 13px; font-size: 13px; transition: border-color .15s, color .15s, background .15s; }
.focus-chip:hover, .focus-chip.active { border-color: var(--accent); color: var(--accent); background: var(--accent-bg); }
.focus-chip-icon { width: 17px; height: 17px; }
.focus-chip-icon :deep(svg) { width: 17px; height: 17px; }
.feeling-label { display: flex; gap: 8px; align-items: baseline; font-size: 13px; font-weight: 600; margin-bottom: 8px; }
.feeling-label span { color: var(--muted); font-size: 11px; font-weight: 400; }
.feeling-input { display: block; width: 100%; resize: vertical; border: 1px solid var(--border); border-radius: var(--radius); background: var(--surface); color: var(--fg); padding: 12px 14px; font-size: 14px; line-height: 1.6; outline: none; transition: border-color .15s, box-shadow .15s; }
.feeling-input:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.builder-foot { margin-top: 14px; }
.privacy-note { display: inline-flex; align-items: center; gap: 6px; color: var(--muted); font-size: 12px; }
.privacy-note svg { width: 16px; height: 16px; color: var(--success); }
.error-text { color: var(--danger); font-size: 13px; margin-top: 12px; }
.starter { display: flex; align-items: center; gap: var(--gap-md); border-top: 1px solid var(--border); padding: 24px 4px 8px; }
.starter-icon { display: grid; place-items: center; width: 40px; height: 40px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); font-size: 22px; }
.starter h2 { font-size: 16px; margin-bottom: 4px; }
.starter p { color: var(--muted); font-size: 13px; }
.plan-card { background: var(--accent-bg); border: 1px solid var(--accent-soft); border-radius: var(--radius-lg); padding: clamp(20px, 3vw, 32px); }
.plan-topline { align-items: flex-start; }
.confidence { display: inline-flex; align-items: center; gap: 8px; color: var(--muted); font-size: 11px; }
.confidence-ring { --progress: 300deg; display: grid; place-items: center; width: 38px; height: 38px; border-radius: 50%; background: conic-gradient(var(--accent) var(--progress), var(--border) 0); color: var(--fg); font: 700 10px var(--font-mono); }
.plan-intro { display: flex; align-items: flex-start; gap: 14px; margin-top: 22px; }
.plan-avatar { display: grid; place-items: center; width: 42px; height: 42px; border-radius: 12px; background: var(--accent); color: white; font: 700 12px var(--font-mono); flex-shrink: 0; }
.plan-intro h2 { font-size: 21px; line-height: 1.4; margin-bottom: 8px; }
.plan-intro p { font-size: 14px; color: var(--muted); line-height: 1.7; }
.plan-meta { display: flex; align-items: center; gap: 10px; margin: 20px 0 0 56px; }
.meta-copy { color: var(--muted); font-size: 12px; }
.action-section { padding-top: 4px; }
.section-heading-row .h2 { font-size: 22px; }
.progress-copy { color: var(--muted); font: 12px var(--font-mono); }
.action-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: var(--gap-md); margin-top: var(--gap-md); }
.action-card { display: flex; gap: 12px; min-height: 180px; border: 1px solid var(--border); border-radius: var(--radius-lg); background: var(--surface); padding: 18px; transition: border-color .15s, background .15s; }
.action-card.done { border-color: var(--success); background: var(--success-soft); }
.action-check { display: grid; place-items: center; width: 22px; height: 22px; flex: 0 0 22px; border: 1.5px solid var(--border); border-radius: 7px; color: var(--success); margin-top: 1px; }
.action-check:hover { border-color: var(--accent); }
.action-check svg { width: 16px; height: 16px; }
.action-check span { width: 5px; height: 5px; border-radius: 50%; background: var(--border); }
.action-type { color: var(--accent); font-size: 11px; font-weight: 600; letter-spacing: .04em; margin-bottom: 8px; }
.action-body h3 { font-size: 15px; margin-bottom: 7px; }
.action-body p { color: var(--muted); font-size: 13px; line-height: 1.65; }
.action-card.done h3 { text-decoration: line-through; text-decoration-color: var(--success); }
.detail-grid { display: grid; grid-template-columns: 1fr 1fr; gap: var(--gap-md); }
.detail-card { border: 1px solid var(--border); border-radius: var(--radius-lg); background: var(--surface); padding: 22px; }
.detail-card-head { display: flex; align-items: flex-start; gap: 10px; margin-bottom: 18px; }
.detail-card-head h2 { font-size: 16px; }
.detail-icon { display: grid; place-items: center; width: 32px; height: 32px; border-radius: 9px; font-size: 19px; flex-shrink: 0; }
.detail-icon--warn { background: var(--warn-soft); color: var(--warn); }
.detail-icon--accent { background: var(--accent-soft); color: var(--accent); }
.signal-list { display: grid; gap: 11px; }
.signal-list li { display: flex; align-items: flex-start; gap: 9px; color: var(--muted); font-size: 13px; line-height: 1.55; }
.signal-dot { width: 6px; height: 6px; flex: 0 0 6px; border-radius: 50%; background: var(--warn); margin-top: 7px; }
.evidence-list { display: grid; gap: 12px; }
.evidence-row { display: flex; align-items: flex-start; gap: 12px; padding-bottom: 12px; border-bottom: 1px solid var(--border); }
.evidence-row:last-child { border-bottom: 0; padding-bottom: 0; }
.evidence-label { min-width: 58px; color: var(--muted); font-size: 12px; }
.evidence-row strong, .evidence-row small { display: block; }
.evidence-row strong { font-size: 13px; font-weight: 600; }
.evidence-row small { color: var(--muted); font-size: 11px; margin-top: 2px; }
.questions-card { display: grid; grid-template-columns: .8fr 1.2fr; gap: var(--gap-xl); border: 1px solid var(--border); border-radius: var(--radius-lg); background: var(--surface); padding: 24px; }
.questions-copy h2 { font-size: 17px; margin-bottom: 7px; }
.questions-copy p { color: var(--muted); font-size: 13px; line-height: 1.6; }
.question-list { display: grid; gap: 8px; }
.question-list li { display: flex; align-items: center; gap: 10px; border-radius: var(--radius); background: var(--bg); padding: 10px 12px; color: var(--fg); font-size: 13px; }
.question-list li span { display: grid; place-items: center; width: 20px; height: 20px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); font-weight: 700; }
.safety-note { display: flex; align-items: flex-start; gap: 10px; border: 1px solid var(--danger-soft); border-radius: var(--radius); background: color-mix(in oklch, var(--danger) 4%, var(--surface)); padding: 14px 16px; }
.safety-note svg { width: 18px; height: 18px; flex-shrink: 0; color: var(--danger); margin-top: 2px; }
.safety-note p { color: var(--muted); font-size: 12px; line-height: 1.65; }
@media (max-width: 800px) {
  .intro-grid, .detail-grid, .questions-card { grid-template-columns: 1fr; }
  .action-grid { grid-template-columns: 1fr; }
  .action-card { min-height: auto; }
  .questions-card { gap: var(--gap-lg); }
}
@media (max-width: 540px) {
  .builder-head, .builder-foot, .plan-topline, .section-heading-row { align-items: flex-start; flex-direction: column; }
  .builder-foot .btn { width: 100%; }
  .plan-intro h2 { font-size: 18px; }
  .plan-meta { margin-left: 0; flex-wrap: wrap; }
  .intro-panel, .how-panel, .detail-card, .questions-card { padding: 16px; }
}
</style>
