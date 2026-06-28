<template>
  <section class="section">
    <div class="container stack" style="gap: var(--gap-lg);">
      <div class="page-head" v-animate>
        <nav class="breadcrumb" aria-label="breadcrumb">
          <a href="/">首页</a>
          <span class="sep">/</span>
          <span class="current">生活方式</span>
        </nav>
        <h1 class="h1">生活方式管理</h1>
        <p class="lead">记录和管理您的生活习惯，获取个性化健康建议。</p>
      </div>

      <div v-if="loading" class="state-container">
        <div class="spinner" style="width:40px;height:40px;border-width:3px;"></div>
        <p style="color:var(--muted);margin-top:16px;">加载中…</p>
      </div>

      <template v-else>
        <!-- 今日状态（暂隐藏，后端尚未实现） -->
        <div v-if="false" class="card fade-in">
          <h3 class="h3" style="margin-bottom:var(--gap-md)">今日状态</h3>
          <div class="today-grid">
            <div v-for="item in todayStats" :key="item.label" class="today-item">
              <div class="today-icon" v-html="item.icon"></div>
              <div class="today-value">{{ item.value }}</div>
              <div class="today-label">{{ item.label }}</div>
            </div>
          </div>
        </div>

        <!-- 习惯追踪（暂隐藏，后端尚未实现） -->
        <div v-if="false" class="card fade-in">
          <h3 class="h3" style="margin-bottom:var(--gap-md)">习惯追踪</h3>
          <div v-for="habit in habits" :key="habit.name" class="habit-item">
            <div class="habit-info">
              <div class="habit-name">{{ habit.name }}</div>
              <div class="habit-desc">{{ habit.desc }}</div>
            </div>
            <div class="habit-progress">
              <div class="progress-bar">
                <div class="progress-fill" :style="{ width: habit.percent + '%', background: habit.color }"></div>
              </div>
              <span class="habit-percent">{{ habit.percent }}%</span>
            </div>
          </div>
        </div>

        <div v-if="error" class="card fade-in error-card">
          <h3 class="h3" style="font-size:15px;margin-bottom:6px;">建议加载失败</h3>
          <p style="font-size:14px;color:var(--muted);line-height:1.6;">{{ error }}</p>
          <button class="btn btn-secondary btn-sm" style="margin-top:12px;" @click="loadAdvice">重试</button>
        </div>

        <!-- AI 建议 -->
        <div class="card fade-in" style="background: var(--accent-bg);">
          <div style="display:flex;align-items:flex-start;gap:var(--gap-sm);">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="var(--accent)" stroke-width="1.8" style="flex-shrink:0;margin-top:2px;">
              <circle cx="12" cy="12" r="10"/><path d="M12 16v-4M12 8h.01"/>
            </svg>
            <div class="advice-content">
              <div class="advice-head">
                <div>
                  <h3 class="h3" style="font-size:15px;margin-bottom:6px;">AI 健康建议</h3>
                  <p class="advice-basis">正在根据近期诊疗数据生成建议。</p>
                </div>
                <span v-if="advice" class="badge" :class="advice.modelUsed ? 'badge-success' : 'badge-accent'">
                  {{ advice.modelUsed ? 'AI 生成' : '基础建议' }}
                </span>
              </div>

              <div v-if="advice" class="advice-grid">
                <section v-for="group in adviceGroups" :key="group.title" class="advice-group">
                  <h4>{{ group.title }}</h4>
                  <ul>
                    <li v-for="item in group.items" :key="item">{{ item }}</li>
                  </ul>
                </section>
              </div>

              <div class="advice-actions">
                <button class="btn btn-primary btn-sm" :disabled="generating" @click="handleGenerate">
                  {{ generating ? '生成中…' : '重新生成建议' }}
                </button>
                <span v-if="advice?.mockUsed" class="advice-tip">当前为 Mock / 规则库降级结果。</span>
              </div>
            </div>
          </div>
        </div>

        <div class="fade-in" style="text-align:center;">
          <router-link to="/profile" class="btn btn-ghost">← 返回个人中心</router-link>
        </div>
      </template>
    </div>
  </section>
</template>

<script setup lang="ts">
// @ts-nocheck
import { computed, ref, onMounted } from 'vue'
import { useHealth } from '@/composables/useHealth'
import type { HealthAdvice } from '@/types'
const { getLatestAdvice, generateAdvice } = useHealth()

const loading = ref(true)
const generating = ref(false)
const error = ref('')
const advice = ref<HealthAdvice | null>(null)

// HARDCODED — 无后端 API。需求待决策：删除此区块或后端新增 /api/patient/health-stats 接口
const todayStats = [
  { label: '步数', value: '6,842', icon: '<svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="var(--accent)" stroke-width="1.6"><path d="M12 2a10 10 0 1 0 10 10"/><path d="M12 6v6l4 2"/></svg>' },
  { label: '睡眠', value: '6.5h', icon: '<svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="var(--accent)" stroke-width="1.6"><path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z"/></svg>' },
  { label: '饮水', value: '1.2L', icon: '<svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="var(--accent)" stroke-width="1.6"><path d="M12 2a5 5 0 0 0-5 5c0 5 5 9 5 9s5-4 5-9a5 5 0 0 0-5-5z"/><circle cx="12" cy="7" r="1" fill="var(--accent)"/></svg>' },
  { label: '心率', value: '72', icon: '<svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="var(--accent)" stroke-width="1.6"><polyline points="22 12 18 12 15 21 9 3 6 12 2 12"/></svg>' },
]

// HARDCODED — 无后端 API。需求待决策：删除此区块或后端新增 /api/patient/health-habits 接口
const habits = [
  { name: '运动', desc: '每日运动目标 30 分钟', percent: 75, color: 'var(--accent)' },
  { name: '饮食', desc: '饮食记录完成率', percent: 60, color: 'var(--warn)' },
  { name: '睡眠', desc: '睡眠质量评分', percent: 80, color: 'var(--success)' },
  { name: '用药', desc: '按时用药率', percent: 95, color: 'var(--success)' },
]

const adviceGroups = computed(() => {
  if (!advice.value) return []
  const groups: { title: string; items: string[] }[] = []
  if (advice.value.dietAdvice) groups.push({ title: '饮食建议', items: [advice.value.dietAdvice] })
  if (advice.value.lifestyleAdvice) groups.push({ title: '生活方式建议', items: [advice.value.lifestyleAdvice] })
  if (advice.value.exerciseAdvice) groups.push({ title: '运动建议', items: [advice.value.exerciseAdvice] })
  if (advice.value.followUpReminder) groups.push({ title: '复诊提醒', items: [advice.value.followUpReminder] })
  return groups
})

async function loadAdvice() {
  loading.value = true
  error.value = ''
  try {
    advice.value = await getLatestAdvice()
  } catch (e) {
    error.value = e.message || '健康建议加载失败'
  } finally {
    loading.value = false
  }
}

async function handleGenerate() {
  generating.value = true
  error.value = ''
  try {
    advice.value = await generateAdvice()
  } catch (e) {
    error.value = e.message || '健康建议生成失败'
  } finally {
    generating.value = false
  }
}

onMounted(loadAdvice)
</script>

<style scoped>
.state-container { text-align: center; padding: 80px 0; display: flex; flex-direction: column; align-items: center; }

.today-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: var(--gap-md); text-align: center; }
.today-item { padding: 16px 8px; background: var(--bg); border-radius: var(--radius); }
.today-icon { margin-bottom: 8px; }
.today-icon svg { width: 24px; height: 24px; margin: 0 auto; }
.today-value { font-size: 22px; font-weight: 700; font-family: var(--font-mono); }
.today-label { font-size: 12px; color: var(--muted); margin-top: 4px; }

.habit-item { display: flex; align-items: center; gap: var(--gap-md); padding: 12px 0; border-bottom: 1px solid var(--border); }
.habit-item:last-child { border-bottom: 0; }
.habit-info { flex: 1; }
.habit-name { font-size: 14px; font-weight: 500; }
.habit-desc { font-size: 12px; color: var(--muted); margin-top: 2px; }
.habit-progress { display: flex; align-items: center; gap: var(--gap-sm); flex-shrink: 0; }
.progress-bar { width: 120px; height: 8px; background: var(--border); border-radius: 999px; overflow: hidden; }
.progress-fill { height: 100%; border-radius: 999px; transition: width 0.5s; }
.habit-percent { font-size: 13px; font-weight: 600; min-width: 36px; text-align: right; font-family: var(--font-mono); }

.error-card { border-color: color-mix(in oklch, var(--danger) 30%, var(--border)); }
.advice-content { flex: 1; min-width: 0; }
.advice-head { display: flex; align-items: flex-start; justify-content: space-between; gap: var(--gap-md); margin-bottom: var(--gap-md); }
.advice-basis { font-size: 13px; color: var(--muted); line-height: 1.6; margin: 0; }
.advice-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: var(--gap-md); }
.advice-group { background: color-mix(in oklch, var(--bg) 80%, transparent); border: 1px solid var(--border); border-radius: var(--radius); padding: 12px; }
.advice-group--wide { grid-column: 1 / -1; }
.advice-group h4 { font-size: 13px; font-weight: 700; margin: 0 0 8px; color: var(--fg); }
.advice-group ul { margin: 0; padding-left: 18px; color: var(--muted); font-size: 13px; line-height: 1.65; }
.advice-group p { margin: 0; color: var(--muted); font-size: 13px; line-height: 1.65; }
.advice-actions { display: flex; align-items: center; gap: var(--gap-sm); flex-wrap: wrap; margin-top: var(--gap-md); }
.advice-tip { font-size: 12px; color: var(--muted); }

@media (max-width: 600px) {
  .today-grid { grid-template-columns: repeat(2, 1fr); }
  .advice-grid { grid-template-columns: 1fr; }
  .advice-head { flex-direction: column; }
}
</style>
