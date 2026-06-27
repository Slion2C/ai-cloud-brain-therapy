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
      <template v-else>

        <!-- ── 就诊摘要 ── -->
        <div class="visit-banner" v-animate>
          <div class="visit-banner-icon">
            <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
              <circle cx="12" cy="12" r="10"/><path d="M12 6v6l4 2"/>
            </svg>
          </div>
          <div class="visit-banner-body">
            <div class="visit-banner-row">
              <span class="visit-dept">{{ visit.dept }}</span>
              <span class="visit-doctor">{{ visit.doctor }}</span>
              <span class="visit-date">{{ visit.date }}</span>
            </div>
            <div class="visit-diagnosis">
              <span class="diag-label">诊断：</span>{{ visit.diagnosis }}
              <router-link to="/records/medical" class="visit-link">查看病历 →</router-link>
            </div>
          </div>
        </div>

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
              <div class="diet-groups">
                <div class="diet-group">
                  <span class="diet-group-label">💧 饮水</span>
                  <ul class="rec-list">
                    <li>多喝温水，每日不少于 2000ml，促进代谢</li>
                  </ul>
                </div>
                <div class="diet-group">
                  <span class="diet-group-label">🥗 食物选择</span>
                  <ul class="rec-list">
                    <li>饮食清淡，多食新鲜蔬菜水果</li>
                    <li>适当增加优质蛋白摄入，如鸡蛋、鱼肉、豆制品</li>
                  </ul>
                </div>
                <div class="diet-group">
                  <span class="diet-group-label">🍚 饮食习惯</span>
                  <ul class="rec-list">
                    <li>避免辛辣、油炸、生冷等刺激性食物</li>
                    <li>少食多餐，减轻消化负担</li>
                  </ul>
                </div>
              </div>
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
              <p class="rec-intro">良好的生活习惯是康复的基础。请注意以下几点：</p>
              <ul class="rec-list rec-list--check">
                <li><span class="rec-check">✓</span> 保证充足睡眠，每日 7-8 小时，午间小憩 20 分钟</li>
                <li><span class="rec-check">✓</span> 室内保持通风干燥，温湿度适宜</li>
                <li><span class="rec-check">✓</span> 避免熬夜、过度劳累，注意劳逸结合</li>
                <li><span class="rec-check">✓</span> 保持良好心态，避免焦虑紧张</li>
                <li><span class="rec-check">✓</span> 注意个人卫生，勤洗手、佩戴口罩</li>
              </ul>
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

              <!-- 恢复阶段指示器 -->
              <div class="phase-track">
                <div class="phase-step phase-step--active">
                  <span class="phase-dot"></span>
                  <span class="phase-label">静养恢复</span>
                </div>
                <div class="phase-connector"></div>
                <div class="phase-step">
                  <span class="phase-dot"></span>
                  <span class="phase-label">温和运动</span>
                </div>
                <div class="phase-connector"></div>
                <div class="phase-step">
                  <span class="phase-dot"></span>
                  <span class="phase-label">正常运动</span>
                </div>
              </div>

              <ul class="rec-list" style="margin-top:var(--gap-md);">
                <li>症状完全消失后再逐步恢复运动</li>
                <li>初期以散步、太极等温和运动为主，每次 20-30 分钟</li>
                <li>运动强度以不感到疲劳、不引起不适为准</li>
                <li>避免剧烈运动、大量出汗及受凉</li>
                <li>建议记录每日运动情况，便于调整</li>
              </ul>
            </div>
          </div>

          <!-- ──── 用药注意事项 ──── -->
          <div class="rec-card" v-animate>
            <div class="rec-bar rec-bar--danger"></div>
            <div class="rec-body">
              <div class="rec-head">
                <span class="rec-icon rec-icon--danger" v-html="icons.medication"></span>
                <h3 class="rec-title">用药注意事项</h3>
              </div>
              <div class="med-stack">
                <div v-for="med in medItems" :key="med.name" class="med-entry">
                  <div class="med-entry-top">
                    <span class="med-entry-name">{{ med.name }}</span>
                    <span class="badge" :class="med.badgeClass">{{ med.badge }}</span>
                  </div>
                  <div class="med-entry-info">
                    <span class="med-entry-detail">{{ med.dosage }}</span>
                    <span class="med-entry-sep">·</span>
                    <span class="med-entry-detail">{{ med.freq }}</span>
                    <span class="med-entry-sep">·</span>
                    <span class="med-entry-detail">{{ med.route }}</span>
                  </div>
                </div>
              </div>
              <div class="med-warning">
                <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
                  <path d="M10.29 3.86L1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0z"/>
                  <line x1="12" y1="9" x2="12" y2="13"/><line x1="12" y1="17" x2="12.01" y2="17"/>
                </svg>
                <span>服药期间禁止饮酒。如出现皮疹、腹泻等不适，请及时就医。</span>
              </div>
              <router-link to="/records/prescriptions" class="rec-foot-link">查看完整处方记录 →</router-link>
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
              <div class="followup-layout">
                <div class="followup-date-block">
                  <span class="followup-label-sm">建议复诊日期</span>
                  <strong class="followup-date-value">{{ followup.date }}</strong>
                  <span class="followup-remaining">距今日 7 天</span>
                </div>
                <div class="followup-content-area">
                  <div class="followup-meta">
                    <div class="followup-row">
                      <span class="followup-label">科室</span>
                      <span>{{ followup.dept }}</span>
                    </div>
                    <div class="followup-row">
                      <span class="followup-label">医生</span>
                      <span>{{ followup.doctor }}</span>
                    </div>
                    <div class="followup-row">
                      <span class="followup-label">备注</span>
                      <span>{{ followup.note }}</span>
                    </div>
                  </div>
                  <router-link to="/registration" class="btn btn-primary followup-cta">
                    预约复诊
                    <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5"><path d="M5 12h14M12 5l7 7-7 7"/></svg>
                  </router-link>
                </div>
              </div>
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
// @ts-nocheck
import { ref, computed, onMounted } from 'vue'

const loading = ref(true)
const empty = ref(false)

const icons = {
  diet: '<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M6 2L3 6v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6l-3-4z"/><line x1="3" y1="6" x2="21" y2="6"/><path d="M16 10a4 4 0 0 1-8 0"/></svg>',
  lifestyle: '<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z"/></svg>',
  exercise: '<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><circle cx="12" cy="5" r="2"/><path d="M5 22l3-8 4 2 4-2 3 8"/><path d="M12 11v4l-3 3"/></svg>',
  medication: '<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><rect x="8" y="2" width="8" height="20" rx="2"/><line x1="10" y1="8" x2="14" y2="8"/><line x1="10" y1="12" x2="14" y2="12"/><line x1="10" y1="16" x2="12" y2="16"/></svg>',
  followup: '<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><rect x="3" y="4" width="18" height="18" rx="2"/><path d="M3 10h18"/><path d="M8 2v4M16 2v4"/><line x1="12" y1="14" x2="12" y2="18"/><line x1="10" y1="16" x2="14" y2="16"/></svg>'
}

const visit = {
  dept: '呼吸内科',
  doctor: '李敏 副主任医师',
  date: '2026-06-10',
  diagnosis: '急性上呼吸道感染 · 轻度发热'
}

const medItems = [
  { name: '硝苯地平缓释片', dosage: '30mg', freq: '每日一次', route: '口服', badge: '服用中', badgeClass: 'badge-warn' },
  { name: '阿莫西林胶囊', dosage: '0.5g', freq: '每日三次', route: '口服，连服 7 天', badge: '按需服用', badgeClass: 'badge-accent' },
  { name: '氨溴索片', dosage: '30mg', freq: '每日三次', route: '饭后服用', badge: '按需服用', badgeClass: 'badge-accent' }
]

const followup = {
  date: '2026-06-24',
  dept: '呼吸内科',
  doctor: '李敏 副主任医师',
  note: '请携带本次检查报告及病历前来复诊'
}

onMounted(() => {
  setTimeout(() => {
    if (Math.random() > 0.05) {
      loading.value = false
    } else {
      loading.value = false
      empty.value = true
    }
  }, 400)
})
</script>

<style scoped>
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

.visit-doctor {
  font-size: 13px;
  color: var(--muted);
}

.visit-date {
  font-size: 12px;
  color: var(--muted);
  margin-left: auto;
  white-space: nowrap;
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

.diag-label {
  color: var(--muted);
  font-weight: 400;
}

.visit-link {
  font-size: 12px;
  font-weight: 600;
  color: var(--accent);
  text-decoration: none;
  transition: opacity 0.15s;
}

.visit-link:hover {
  opacity: 0.7;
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

/* ── 共享列表样式 ── */
.rec-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.rec-list li {
  position: relative;
  padding-left: 16px;
  font-size: 14px;
  line-height: 1.6;
  color: var(--fg);
}

.rec-list li::before {
  content: '';
  position: absolute;
  left: 0;
  top: 10px;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--muted);
}

/* ── 1. 饮食建议 — 分组式 ── */
.diet-groups {
  display: flex;
  flex-direction: column;
  gap: var(--gap-md);
}

.diet-group {
  background: var(--accent-bg);
  border-radius: var(--radius);
  padding: 10px 12px;
}

.diet-group .rec-list {
  gap: 4px;
}

.diet-group .rec-list li {
  font-size: 13px;
  padding-left: 14px;
}

.diet-group .rec-list li::before {
  top: 9px;
  width: 5px;
  height: 5px;
}

.diet-group-label {
  display: block;
  font-size: 13px;
  font-weight: 600;
  color: var(--accent);
  margin-bottom: 6px;
}

/* ── 2. 生活方式建议 — 勾选式 ── */
.rec-intro {
  font-size: 13px;
  color: var(--muted);
  line-height: 1.5;
  margin: -4px 0 var(--gap-sm);
}

.rec-list--check li {
  padding-left: 26px;
}

.rec-list--check li::before {
  display: none;
}

.rec-check {
  position: absolute;
  left: 0;
  top: 2px;
  width: 18px;
  height: 18px;
  border-radius: 50%;
  background: var(--warn-soft);
  color: var(--warn);
  display: grid;
  place-items: center;
  font-size: 10px;
  font-weight: 700;
  flex-shrink: 0;
}

/* ── 3. 运动建议 — 阶段指示器 ── */
.phase-track {
  display: flex;
  align-items: center;
  margin-bottom: var(--gap-sm);
}

.phase-step {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  flex: 1;
  text-align: center;
}

.phase-dot {
  width: 12px;
  height: 12px;
  border-radius: 50%;
  background: var(--border);
  flex-shrink: 0;
  transition: background 0.3s;
}

.phase-step--active .phase-dot {
  background: var(--success);
  box-shadow: 0 0 0 4px var(--success-soft);
}

.phase-label {
  font-size: 11px;
  color: var(--muted);
  font-weight: 500;
  white-space: nowrap;
}

.phase-step--active .phase-label {
  color: var(--success);
  font-weight: 600;
}

.phase-connector {
  flex: 0 0 24px;
  height: 2px;
  background: var(--border);
  margin-bottom: 22px;
}

/* ── 4. 用药注意事项 ── */
.med-stack {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: var(--gap-md);
}

.med-entry {
  background: var(--danger-soft);
  border: 1px solid color-mix(in oklch, var(--danger) 15%, transparent);
  border-radius: var(--radius);
  padding: 10px 12px;
}

.med-entry-top {
  display: flex;
  align-items: center;
  gap: var(--gap-sm);
  margin-bottom: 4px;
}

.med-entry-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--fg);
}

.med-entry-info {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.med-entry-detail {
  font-size: 12px;
  color: var(--muted);
}

.med-entry-sep {
  font-size: 10px;
  color: var(--border);
}

.med-warning {
  display: flex;
  align-items: flex-start;
  gap: var(--gap-sm);
  padding: 10px 12px;
  background: var(--warn-soft);
  border-radius: var(--radius);
  font-size: 13px;
  color: var(--warn);
  line-height: 1.5;
  margin-bottom: var(--gap-sm);
}

.med-warning svg {
  flex-shrink: 0;
  margin-top: 2px;
}

.rec-foot-link {
  display: inline-flex;
  align-items: center;
  font-size: 12px;
  font-weight: 600;
  color: var(--accent);
  text-decoration: none;
  margin-top: auto;
  transition: opacity 0.15s;
}

.rec-foot-link:hover {
  opacity: 0.7;
}

/* ── 5. 复诊提醒 — 全宽高优先级 ── */
.rec-card--followup {
  grid-column: span 2;
}

.followup-body {
  padding: var(--gap-lg);
}

.followup-layout {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: var(--gap-lg);
  align-items: start;
}

.followup-date-block {
  text-align: center;
  padding: 20px 16px;
  background: var(--accent-bg);
  border: 1px solid var(--accent-soft);
  border-radius: var(--radius);
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
}

.followup-label-sm {
  font-size: 12px;
  color: var(--muted);
  font-weight: 500;
}

.followup-date-value {
  font-size: 32px;
  font-weight: 700;
  font-family: var(--font-mono);
  color: var(--accent);
  letter-spacing: 0.02em;
  font-variant-numeric: tabular-nums;
  line-height: 1.2;
}

.followup-remaining {
  font-size: 12px;
  color: var(--muted);
  background: var(--accent-soft);
  padding: 2px 10px;
  border-radius: 999px;
  font-weight: 500;
}

.followup-content-area {
  display: flex;
  flex-direction: column;
  gap: var(--gap-md);
}

.followup-meta {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.followup-row {
  display: flex;
  align-items: baseline;
  gap: var(--gap-sm);
  font-size: 14px;
  color: var(--fg);
}

.followup-label {
  font-size: 12px;
  color: var(--muted);
  min-width: 40px;
  flex-shrink: 0;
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

  .followup-layout {
    grid-template-columns: 1fr;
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

  .visit-date {
    margin-left: 0;
  }

  .visit-diagnosis {
    justify-content: center;
  }

  .rec-body {
    padding: var(--gap-md);
  }

  .rec-list li {
    font-size: 13px;
  }

  .followup-layout {
    grid-template-columns: 1fr;
  }

  .followup-date-value {
    font-size: 26px;
  }

  .med-entry-info {
    flex-direction: column;
    align-items: flex-start;
    gap: 2px;
  }

  .med-entry-sep {
    display: none;
  }
}
</style>
