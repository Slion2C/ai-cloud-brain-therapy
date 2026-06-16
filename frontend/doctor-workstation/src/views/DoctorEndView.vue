<template>
  <div class="main-content" style="background:var(--bg);min-height:100vh;">
    <div class="launcher">
      <div class="launcher-hero">
        <div class="emblem">
          <svg viewBox="0 0 24 24"><path d="M12 2L2 7l10 5 10-5-10-5z"/><path d="M2 17l10 5 10-5"/><path d="M2 12l10 5 10-5"/></svg>
        </div>
        <h1>AI 智慧云脑诊疗平台 · 医生端</h1>
        <p>教学实训医院医生工作站 · 完整诊疗工作流原型</p>
      </div>

      <div class="workflow-bar">
        <h3>诊疗工作流</h3>
        <div class="workflow-steps">
          <span class="workflow-step">待诊列表</span><span class="workflow-arrow">→</span>
          <span class="workflow-step">患者详情</span><span class="workflow-arrow">→</span>
          <span class="workflow-step">问诊录入</span><span class="workflow-arrow">→</span>
          <span class="workflow-step">AI 病历</span><span class="workflow-arrow">→</span>
          <span class="workflow-step">处方开具</span><span class="workflow-arrow">→</span>
          <span class="workflow-step">AI 审核</span><span class="workflow-arrow">→</span>
          <span class="workflow-step">完成诊疗</span>
        </div>
      </div>

      <div class="section-label">核心工作流程</div>
      <div class="screen-grid">
        <router-link v-for="card in workflowCards" :key="card.title" :to="card.to" class="screen-card workflow">
          <div class="card-icon" :style="{ background: card.iconBg, color: card.iconColor }" v-html="card.icon"></div>
          <h3>{{ card.title }}</h3>
          <p>{{ card.desc }}</p>
          <span class="tag" :class="card.tagClass">{{ card.tag }}</span>
        </router-link>
      </div>

      <div class="section-label">查阅与管理</div>
      <div class="screen-grid two-col">
        <router-link v-for="card in refCards" :key="card.title" :to="card.to" class="screen-card reference">
          <div class="card-icon" :style="{ background: card.iconBg, color: card.iconColor }" v-html="card.icon"></div>
          <h3>{{ card.title }}</h3>
          <p>{{ card.desc }}</p>
          <span class="tag muted">{{ card.tag }}</span>
        </router-link>
      </div>
    </div>
  </div>
</template>

<script setup>
const workflowCards = [
  { title: '医生登录', desc: '身份验证与安全登录', to: '/login', iconBg: 'var(--surface)', iconColor: 'var(--accent)', tag: '入口', tagClass: 'primary',
    icon: '<svg viewBox="0 0 24 24"><circle cx="12" cy="8" r="3.5"/><path d="M5 20c1.2-2.8 4-4.5 7-4.5s5.8 1.7 7 4.5"/><path d="M15 3l4 4-4 4"/><path d="M19 7h-8"/></svg>' },
  { title: '工作台首页', desc: '今日诊疗任务概览、统计数据与待办', to: '/dashboard', iconBg: 'var(--info-bg)', iconColor: 'var(--info)', tag: '核心', tagClass: 'primary',
    icon: '<svg viewBox="0 0 24 24"><rect x="3" y="3" width="8" height="8" rx="1.5"/><rect x="13" y="3" width="8" height="8" rx="1.5"/><rect x="3" y="13" width="8" height="8" rx="1.5"/><rect x="13" y="13" width="8" height="8" rx="1.5"/></svg>' },
  { title: '今日挂号患者', desc: '待诊队列，风险标记，快速操作', to: '/patient-list', iconBg: 'var(--success-bg)', iconColor: 'var(--success)', tag: '核心', tagClass: 'primary',
    icon: '<svg viewBox="0 0 24 24"><rect x="3" y="3" width="18" height="18" rx="2"/><path d="M3 9h18"/><path d="M9 21V9"/></svg>' },
  { title: '患者详情', desc: '病史、处方记录、AI 风险提醒', to: '/patient-detail', iconBg: 'var(--warning-bg)', iconColor: 'var(--warning)', tag: '核心', tagClass: 'primary',
    icon: '<svg viewBox="0 0 24 24"><circle cx="12" cy="8" r="3.5"/><path d="M5 20c1.2-2.8 4-4.5 7-4.5s5.8 1.7 7 4.5"/></svg>' },
  { title: '问诊记录录入', desc: '主诉、体格检查、初步诊断', to: '/consultation-record', iconBg: 'var(--accent-light)', iconColor: 'var(--accent)', tag: '流程', tagClass: 'success',
    icon: '<svg viewBox="0 0 24 24"><path d="M17 3a2.83 2.83 0 1 1 4 4L7.5 20.5 2 22l1.5-5.5L17 3z"/></svg>' },
  { title: 'AI 病历生成', desc: 'AI 辅助结构化病历草稿', to: '/ai-records', iconBg: '#eef0ff', iconColor: '#6666dd', tag: '流程', tagClass: 'success',
    icon: '<svg viewBox="0 0 24 24"><path d="M12 2a4 4 0 0 0-4 4v1"/><path d="M16 7V6a4 4 0 0 0-4-4"/><path d="M18 22H6a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v13a2 2 0 0 1-2 2z"/><path d="M9 12h6"/><path d="M12 15V9"/></svg>' },
  { title: '处方开具', desc: '药品录入、AI 自动审核触发', to: '/prescription', iconBg: 'var(--danger-bg)', iconColor: 'var(--danger)', tag: '流程', tagClass: 'success',
    icon: '<svg viewBox="0 0 24 24"><rect x="4" y="2" width="16" height="20" rx="2"/><path d="M9 8h6"/><path d="M9 12h6"/><path d="M9 16h4"/></svg>' },
  { title: 'AI 处方审核', desc: '风险等级、药物相互作用、审核建议', to: '/prescription-review', iconBg: 'var(--warning-bg)', iconColor: 'var(--warning)', tag: '流程', tagClass: 'success',
    icon: '<svg viewBox="0 0 24 24"><circle cx="12" cy="12" r="9"/><path d="M12 8v5"/><path d="M12 16v.5"/></svg>' },
]

const refCards = [
  { title: '历史病历查看', desc: '患者历史就诊记录查询', to: '/medical-history', iconBg: 'transparent', iconColor: 'var(--muted)', tag: '查阅',
    icon: '<svg viewBox="0 0 24 24"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><polyline points="14 2 14 8 20 8"/><path d="M16 13H8"/><path d="M16 17H8"/></svg>' },
  { title: '个人中心', desc: '医生信息、排班、系统设置', to: '/profile', iconBg: 'transparent', iconColor: 'var(--muted)', tag: '设置',
    icon: '<svg viewBox="0 0 24 24"><circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 0 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 0 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 0 1-2.83-2.83l.06-.06A1.65 1.65 0 0 0 4.68 15a1.65 1.65 0 0 0-1.51-1H3a2 2 0 0 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 0 1 2.83-2.83l.06.06A1.65 1.65 0 0 0 9 4.68a1.65 1.65 0 0 0 1-1.51V3a2 2 0 0 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 0 1 2.83 2.83l-.06.06A1.65 1.65 0 0 0 19.4 9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 0 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z"/></svg>' },
]
</script>

<style scoped>
.launcher { max-width: 1120px; margin: 0 auto; padding: 0 24px; }
.launcher-hero { text-align: center; padding: 72px 20px 52px; position: relative; }
.launcher-hero::before { content: ''; position: absolute; top: 20px; left: 50%; transform: translateX(-50%); width: 200px; height: 200px; background: radial-gradient(ellipse, oklch(52% 0.18 255 / 0.08) 0%, transparent 70%); border-radius: 50%; pointer-events: none; }
.launcher-hero .emblem { width: 72px; height: 72px; margin: 0 auto 24px; background: linear-gradient(135deg, var(--accent), oklch(45% 0.22 260)); border-radius: 18px; display: flex; align-items: center; justify-content: center; position: relative; z-index: 1; }
.launcher-hero .emblem svg { width: 34px; height: 34px; stroke: #fff; stroke-width: 1.8; fill: none; }
.launcher-hero h1 { font: 700 32px/1.2 var(--font-display); letter-spacing: -0.025em; position: relative; z-index: 1; }
.launcher-hero p { font: 400 15px/1.5 var(--font-body); color: var(--muted); max-width: 440px; margin: 8px auto 0; position: relative; z-index: 1; }
.workflow-bar { background: oklch(22% 0.012 240); border-radius: var(--radius-lg); padding: 28px 32px; margin-bottom: 44px; }
.workflow-bar h3 { font: 500 11px/1 var(--font-body); letter-spacing: 0.06em; text-transform: uppercase; color: rgba(255,255,255,0.35); margin-bottom: 16px; }
.workflow-steps { display: flex; align-items: center; gap: 2px; flex-wrap: wrap; }
.workflow-step { padding: 6px 14px; border-radius: 999px; background: rgba(255,255,255,0.06); font: 400 12px/1.3 var(--font-body); color: rgba(255,255,255,0.45); }
.workflow-arrow { color: rgba(255,255,255,0.12); font-size: 12px; padding: 0 2px; }
.section-label { font: 600 13px/1 var(--font-body); letter-spacing: 0.04em; text-transform: uppercase; color: var(--muted); padding-bottom: 12px; border-bottom: 1px solid var(--border); margin-bottom: 20px; }
.section-label:not(:first-of-type) { margin-top: 40px; }
.screen-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(210px, 1fr)); gap: 12px; }
.screen-grid.two-col { grid-template-columns: 1fr 1fr; }
.screen-card { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-md); padding: 20px; display: flex; flex-direction: column; transition: box-shadow 0.2s, border-color 0.2s; text-decoration: none; color: var(--fg); }
.screen-card:hover { box-shadow: 0 2px 12px rgba(0,0,0,0.06); border-color: var(--muted); text-decoration: none; color: var(--fg); }
.screen-card .card-icon { width: 36px; height: 36px; border-radius: var(--radius-sm); display: flex; align-items: center; justify-content: center; margin-bottom: 12px; }
.screen-card .card-icon svg { width: 18px; height: 18px; stroke: currentColor; stroke-width: 1.6; fill: none; }
.screen-card h3 { font: 500 14px/1.3 var(--font-display); letter-spacing: -0.01em; }
.screen-card p { font: 400 12px/1.4 var(--font-body); color: var(--muted); margin-top: 4px; }
.screen-card .tag { display: inline-block; margin-top: auto; align-self: flex-start; font: 500 10px/1 var(--font-body); padding: 3px 8px; border-radius: 999px; color: var(--muted); background: var(--bg); }
.screen-card .tag.primary { background: var(--accent-light); color: var(--accent); }
.screen-card .tag.success { background: var(--success-bg); color: var(--success); }
.screen-card.reference { background: transparent; border-style: dashed; }
.screen-card.reference:hover { border-style: solid; background: var(--surface); }
.screen-card.reference .card-icon { width: 32px; height: 32px; }
.screen-card.reference h3 { font-weight: 450; }
</style>
