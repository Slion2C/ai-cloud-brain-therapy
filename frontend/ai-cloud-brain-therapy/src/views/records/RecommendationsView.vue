<template>
  <section class="section">
    <div class="container stack" style="gap: var(--gap-lg);">

      <!-- ═══ Page head ═══ -->
      <div class="page-head" v-animate>
        <nav class="breadcrumb" aria-label="breadcrumb">
          <a href="/">首页</a>
          <span class="sep">/</span>
          <a href="/records">挂号记录</a>
          <span class="sep">/</span>
          <span class="current">生活与饮食推荐</span>
        </nav>
        <h1 class="h1">生活与饮食推荐</h1>
        <p class="lead">基于您最近一次就诊的综合健康建议，帮助您更好地恢复与调理。</p>
      </div>

      <!-- ═══ Loading ═══ -->
      <div v-if="loading" class="state-container">
        <div class="spinner" style="width:40px;height:40px;border-width:3px;"></div>
        <p style="color:var(--muted);margin-top:16px;">加载中…</p>
      </div>

      <!-- ═══ Empty ═══ -->
      <div v-else-if="empty" class="empty-state" style="margin-top:40px;">
        <svg width="44" height="44" viewBox="0 0 24 24" fill="none" stroke="var(--border)" stroke-width="1.5">
          <path d="M9 5H7a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2h-2"/>
          <rect x="9" y="3" width="6" height="4" rx="1"/>
          <path d="M9 14l2 2 4-4"/>
        </svg>
        <p>暂无推荐内容，完成就诊或检查后即可查看。</p>
        <router-link to="/triage" class="btn btn-primary" style="margin-top:12px;">去智能分诊</router-link>
      </div>

      <!-- ═══ Content ═══ -->
      <template v-else-if="advice">

        <!-- ── 就诊摘要 ── -->
        <div class="visit-banner" v-animate>
          <div class="visit-banner-icon">
            <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
              <circle cx="12" cy="12" r="10"/><path d="M12 6v6l4 2"/>
            </svg>
          </div>
          <div class="visit-banner-body">
            <div class="visit-banner-row">
              <span class="visit-dept">健康建议</span>
              <span class="visit-tag">基于最新就诊</span>
            </div>
            <div class="visit-diagnosis">
              AI 根据您的就诊记录生成的个性化健康建议
            </div>
          </div>
        </div>
        <AiNotice :fallback="!!advice.mockUsed" class="rec-notice" />
        <KnowledgeRefs :refs="advice.references" show-empty class="rec-notice" />

        <!-- ── 推荐卡片 ── -->
        <div class="rec-grid">

          <!-- ──── 饮食建议 ──── -->
          <div class="rec-card" v-animate>
            <div class="rec-bar rec-bar--accent"></div>
            <div class="rec-body">
              <div class="rec-head">
                <span class="rec-icon rec-icon--accent" v-html="icons.diet"></span>
                <h3 class="rec-title">饮食建议</h3>
              </div>
              <p class="rec-text">{{ advice.dietAdvice }}</p>
            </div>
          </div>

          <!-- ──── 生活方式建议 ──── -->
          <div class="rec-card" v-animate>
            <div class="rec-bar rec-bar--warn"></div>
            <div class="rec-body">
              <div class="rec-head">
                <span class="rec-icon rec-icon--warn" v-html="icons.lifestyle"></span>
                <h3 class="rec-title">生活方式建议</h3>
              </div>
              <p class="rec-text">{{ advice.lifestyleAdvice }}</p>
            </div>
          </div>

          <!-- ──── 运动建议 ──── -->
          <div class="rec-card" v-animate>
            <div class="rec-bar rec-bar--success"></div>
            <div class="rec-body">
              <div class="rec-head">
                <span class="rec-icon rec-icon--success" v-html="icons.exercise"></span>
                <h3 class="rec-title">运动建议</h3>
              </div>
              <p class="rec-text">{{ advice.exerciseAdvice }}</p>
            </div>
          </div>

          <!-- ──── 复诊提醒 ──── -->
          <div class="rec-card rec-card--followup" v-animate>
            <div class="rec-bar rec-bar--accent"></div>
            <div class="rec-body followup-body">
              <div class="rec-head">
                <span class="rec-icon rec-icon--accent" v-html="icons.followup"></span>
                <h3 class="rec-title">复诊提醒</h3>
              </div>
              <p class="rec-text">{{ advice.followUpReminder }}</p>
              <router-link to="/registration" class="btn btn-primary followup-cta" style="margin-top:var(--gap-md);">
                预约复诊
                <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5"><path d="M5 12h14M12 5l7 7-7 7"/></svg>
              </router-link>
            </div>
          </div>

        </div>

        <!-- ── 返回 ── -->
        <div style="text-align:center;padding-top:var(--gap-sm);">
          <router-link to="/records" class="btn btn-ghost">← 返回挂号记录</router-link>
        </div>

      </template>

    </div>
  </section>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import AiNotice from '@/components/AiNotice.vue'
import KnowledgeRefs from '@/components/KnowledgeRefs.vue'
import { useHealth } from '@/composables/useHealth'
import type { HealthAdvice } from '@/types'

const { getLatestAdvice } = useHealth()

const loading = ref(true)
const empty = ref(false)
const advice = ref<HealthAdvice | null>(null)

const icons = {
  diet: '<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M6 2L3 6v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6l-3-4z"/><line x1="3" y1="6" x2="21" y2="6"/><path d="M16 10a4 4 0 0 1-8 0"/></svg>',
  lifestyle: '<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z"/></svg>',
  exercise: '<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><circle cx="12" cy="5" r="2"/><path d="M5 22l3-8 4 2 4-2 3 8"/><path d="M12 11v4l-3 3"/></svg>',
  followup: '<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><rect x="3" y="4" width="18" height="18" rx="2"/><path d="M3 10h18"/><path d="M8 2v4M16 2v4"/><line x1="12" y1="14" x2="12" y2="18"/><line x1="10" y1="16" x2="14" y2="16"/></svg>'
}

onMounted(async () => {
  try {
    const result = await getLatestAdvice()
    if (result) {
      advice.value = result
    } else {
      empty.value = true
    }
  } catch {
    empty.value = true
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.rec-notice { margin: 0 0 16px; }
/* ═══════════════════════════════════════════════════════════
   RecommendationsView — 生活与饮食推荐
   ═══════════════════════════════════════════════════════════ */

.state-container {
  text-align: center;
  padding: 80px 0;
  display: flex;
  flex-direction: column;
  align-items: center;
}

/* ── 就诊摘要 ── */
.visit-banner {
  display: flex;
  align-items: center;
  gap: var(--gap-md);
  padding: 18px 22px;
  background: var(--accent-bg);
  border: 1px solid var(--accent-soft);
  border-radius: var(--radius-lg);
}

.visit-banner-icon {
  width: 44px;
  height: 44px;
  border-radius: 50%;
  background: var(--accent-soft);
  display: grid;
  place-items: center;
  color: var(--accent);
  flex-shrink: 0;
}

.visit-banner-body {
  flex: 1;
  min-width: 0;
}

.visit-banner-row {
  display: flex;
  align-items: center;
  gap: var(--gap-sm);
  flex-wrap: wrap;
}

.visit-dept {
  font-size: 15px;
  font-weight: 700;
  color: var(--fg);
}

.visit-tag {
  font-size: 12px;
  color: var(--muted);
  padding: 2px 10px;
  background: var(--accent-soft);
  border-radius: 999px;
}

.visit-diagnosis {
  font-size: 13px;
  color: var(--accent);
  margin-top: 4px;
  font-weight: 500;
  display: flex;
  align-items: center;
  gap: var(--gap-sm);
  flex-wrap: wrap;
}

/* ── 推荐卡片网格 ── */
.rec-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: var(--gap-lg);
}

.rec-card {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  overflow: hidden;
  display: flex;
  flex-direction: column;
  transition: box-shadow 0.25s var(--ease-out);
}

.rec-card:hover {
  box-shadow: var(--shadow-sm);
}

.rec-bar {
  height: 4px;
  flex-shrink: 0;
}

.rec-bar--accent  { background: var(--accent); }
.rec-bar--warn    { background: var(--warn); }
.rec-bar--success { background: var(--success); }
.rec-bar--danger  { background: var(--danger); }

.rec-body {
  padding: var(--gap-lg);
  flex: 1;
  display: flex;
  flex-direction: column;
}

.rec-head {
  display: flex;
  align-items: center;
  gap: var(--gap-sm);
  margin-bottom: var(--gap-md);
}

.rec-icon {
  width: 38px;
  height: 38px;
  border-radius: var(--radius);
  display: grid;
  place-items: center;
  flex-shrink: 0;
}

.rec-icon--accent  { background: var(--accent-soft); color: var(--accent); }
.rec-icon--warn    { background: var(--warn-soft); color: var(--warn); }
.rec-icon--success { background: var(--success-soft); color: var(--success); }
.rec-icon--danger  { background: var(--danger-soft); color: var(--danger); }

.rec-icon svg {
  display: block;
}

.rec-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--fg);
}

.rec-text {
  font-size: 14px;
  line-height: 1.7;
  color: var(--fg);
  margin: 0;
}

/* ── 复诊提醒 — 全宽高优先级 ── */
.rec-card--followup {
  grid-column: span 2;
}

.followup-body {
  padding: var(--gap-lg);
}

.followup-cta {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  align-self: flex-start;
}

.followup-cta svg {
  transition: transform 0.2s;
}

.followup-cta:hover svg {
  transform: translateX(3px);
}

/* ── 响应式 ── */
@media (max-width: 960px) {
  .rec-grid {
    grid-template-columns: repeat(2, 1fr);
  }

  .rec-card--followup {
    grid-column: 1 / -1;
  }
}

@media (max-width: 640px) {
  .rec-grid {
    grid-template-columns: 1fr;
  }

  .rec-card--followup {
    grid-column: 1;
  }

  .visit-banner {
    flex-direction: column;
    text-align: center;
  }

  .visit-banner-row {
    justify-content: center;
  }

  .visit-diagnosis {
    justify-content: center;
  }

  .rec-body {
    padding: var(--gap-md);
  }
}
</style>
