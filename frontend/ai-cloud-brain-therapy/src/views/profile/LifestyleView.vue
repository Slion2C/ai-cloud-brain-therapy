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
        <!-- 今日状态 -->
        <div class="card fade-in">
          <h3 class="h3" style="margin-bottom:var(--gap-md)">今日状态</h3>
          <div class="today-grid">
            <div v-for="item in todayStats" :key="item.label" class="today-item">
              <div class="today-icon" v-html="item.icon"></div>
              <div class="today-value">{{ item.value }}</div>
              <div class="today-label">{{ item.label }}</div>
            </div>
          </div>
        </div>

        <!-- 习惯追踪 -->
        <div class="card fade-in">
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

        <!-- AI 建议 -->
        <div class="card fade-in" style="background: var(--accent-bg);">
          <div style="display:flex;align-items:flex-start;gap:var(--gap-sm);">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="var(--accent)" stroke-width="1.8" style="flex-shrink:0;margin-top:2px;">
              <circle cx="12" cy="12" r="10"/><path d="M12 16v-4M12 8h.01"/>
            </svg>
            <div>
              <h3 class="h3" style="font-size:15px;margin-bottom:6px;">AI 健康建议</h3>
              <p style="font-size:14px;color:var(--muted);line-height:1.6;">
                基于您的健康数据和生活方式，建议：<br/>
                ① 保持每日 30 分钟有氧运动<br/>
                ② 饮食减少盐分摄入，增加膳食纤维<br/>
                ③ 睡眠时间建议提前至 23:00 前<br/>
                ④ 每周测量血压 2-3 次
              </p>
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

<script setup>
import { ref, onMounted } from 'vue'

const loading = ref(true)

const todayStats = [
  { label: '步数', value: '6,842', icon: '<svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="var(--accent)" stroke-width="1.6"><path d="M12 2a10 10 0 1 0 10 10"/><path d="M12 6v6l4 2"/></svg>' },
  { label: '睡眠', value: '6.5h', icon: '<svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="var(--accent)" stroke-width="1.6"><path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z"/></svg>' },
  { label: '饮水', value: '1.2L', icon: '<svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="var(--accent)" stroke-width="1.6"><path d="M12 2a5 5 0 0 0-5 5c0 5 5 9 5 9s5-4 5-9a5 5 0 0 0-5-5z"/><circle cx="12" cy="7" r="1" fill="var(--accent)"/></svg>' },
  { label: '心率', value: '72', icon: '<svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="var(--accent)" stroke-width="1.6"><polyline points="22 12 18 12 15 21 9 3 6 12 2 12"/></svg>' },
]

const habits = [
  { name: '运动', desc: '每日运动目标 30 分钟', percent: 75, color: 'var(--accent)' },
  { name: '饮食', desc: '饮食记录完成率', percent: 60, color: 'var(--warn)' },
  { name: '睡眠', desc: '睡眠质量评分', percent: 80, color: 'var(--success)' },
  { name: '用药', desc: '按时用药率', percent: 95, color: 'var(--success)' },
]

onMounted(() => { setTimeout(() => { loading.value = false }, 600) })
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

@media (max-width: 600px) { .today-grid { grid-template-columns: repeat(2, 1fr); } }
</style>
