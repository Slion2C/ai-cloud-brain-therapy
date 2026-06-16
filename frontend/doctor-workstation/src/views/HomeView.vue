<template>
  <div class="home-wrap">
    <div class="home">
      <div class="home-hero">
        <div class="home-hero-badge">诊疗工作流</div>
        <h1>AI 智慧云脑诊疗平台</h1>
        <p>医生工作站 · 教学实训系统</p>
      </div>
      <div class="feature-grid">
        <router-link v-for="card in coreFeatures" :key="card.title" :to="card.to" class="feature-card fade-in">
          <div class="fc-icon" v-html="card.icon"></div>
          <div class="fc-body">
            <h3>{{ card.title }}</h3>
            <p>{{ card.desc }}</p>
          </div>
          <span class="fc-arrow">→</span>
        </router-link>
      </div>
      <div class="section-label">更多功能</div>
      <div class="secondary-grid">
        <router-link v-for="card in moreFeatures" :key="card.title" :to="card.to" class="secondary-card fade-in">
          <div class="sc-icon" v-html="card.icon"></div>
          <h4>{{ card.title }}</h4>
          <p>{{ card.desc }}</p>
        </router-link>
      </div>
    </div>
  </div>
</template>

<script setup>
const coreFeatures = [
  { title: '工作台', desc: '今日诊疗概览、待办事项、统计数据', to: '/dashboard',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6"><rect x="3" y="3" width="8" height="8" rx="1.5"/><rect x="13" y="3" width="8" height="8" rx="1.5"/><rect x="3" y="13" width="8" height="8" rx="1.5"/><rect x="13" y="13" width="8" height="8" rx="1.5"/></svg>' },
  { title: '患者列表', desc: '今日挂号患者队列与快速操作', to: '/patient-list',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6"><rect x="3" y="3" width="18" height="18" rx="2"/><path d="M3 9h18"/><path d="M9 21V9"/></svg>' },
  { title: '问诊录入', desc: '主诉、体格检查、AI 病历生成', to: '/consultation-record',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6"><path d="M17 3a2.83 2.83 0 1 1 4 4L7.5 20.5 2 22l1.5-5.5L17 3z"/></svg>' },
  { title: '处方开具', desc: '药品录入与 AI 处方审核', to: '/prescription',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6"><rect x="4" y="2" width="16" height="20" rx="2"/><path d="M9 8h6"/><path d="M9 12h6"/><path d="M9 16h4"/></svg>' },
]
const moreFeatures = [
  { title: '患者详情', desc: '病史、处方记录、AI 风险提醒', to: '/patient-detail',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6"><circle cx="12" cy="8" r="3.5"/><path d="M5 20c1.2-2.8 4-4.5 7-4.5s5.8 1.7 7 4.5"/></svg>' },
  { title: 'AI 病历生成', desc: '结构化病历草稿', to: '/ai-records',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6"><path d="M12 2a4 4 0 0 0-4 4v1"/><path d="M16 7V6a4 4 0 0 0-4-4"/><path d="M18 22H6a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v13a2 2 0 0 1-2 2z"/><path d="M9 12h6"/><path d="M12 15V9"/></svg>' },
  { title: 'AI 处方审核', desc: '药物相互作用与风险提示', to: '/prescription-review',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6"><circle cx="12" cy="12" r="9"/><path d="M12 8v5"/><path d="M12 16v.5"/></svg>' },
  { title: '历史病历', desc: '患者历史就诊记录', to: '/medical-history',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><polyline points="14 2 14 8 20 8"/><path d="M16 13H8"/><path d="M16 17H8"/></svg>' },
  { title: '个人中心', desc: '医生信息与系统设置', to: '/profile',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6"><circle cx="12" cy="8" r="3.5"/><path d="M5 20c1.2-2.8 4-4.5 7-4.5s5.8 1.7 7 4.5"/></svg>' },
  { title: '医生端首页', desc: '诊疗工作流全景展示', to: '/doctor-end',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6"><circle cx="12" cy="8" r="3.5"/><path d="M5 20c1.2-2.8 4-4.5 7-4.5s5.8 1.7 7 4.5"/><path d="M15 3l4 4-4 4"/><path d="M19 7h-8"/></svg>' },
]
</script>

<style scoped>
.home-wrap { background: var(--bg); min-height: 100vh; padding-top: 20px; }
.home { max-width: 960px; margin: 0 auto; padding: 0 24px; }
.home-hero { padding: 48px 0 36px; }
.home-hero-badge { display: inline-block; font: 500 11px/1 var(--font-body); letter-spacing: 0.06em; text-transform: uppercase; color: var(--accent); background: var(--accent-soft); padding: 4px 12px; border-radius: 999px; margin-bottom: 12px; }
.home-hero h1 { font: 700 26px/1.3 var(--font-display); letter-spacing: -0.02em; }
.home-hero p { font: 400 14px/1.5 var(--font-body); color: var(--muted); margin-top: 4px; }
.feature-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; margin-bottom: 32px; }
.feature-card { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); padding: 28px 24px; display: flex; align-items: center; gap: 18px; text-decoration: none; color: var(--fg); transition: box-shadow 0.2s, border-color 0.2s; }
.feature-card:hover { box-shadow: var(--shadow-md); border-color: var(--muted); text-decoration: none; }
.fc-icon { width: 48px; height: 48px; border-radius: 12px; display: flex; align-items: center; justify-content: center; flex-shrink: 0; color: var(--accent); background: var(--accent-soft); }
.fc-icon svg { width: 22px; height: 22px; }
.fc-body { flex: 1; min-width: 0; }
.fc-body h3 { font: 600 15px/1.3 var(--font-display); letter-spacing: -0.01em; }
.fc-body p { font: 400 13px/1.4 var(--font-body); color: var(--muted); margin-top: 3px; }
.fc-arrow { color: var(--border); font-size: 18px; flex-shrink: 0; transition: color 0.2s, transform 0.2s; }
.feature-card:hover .fc-arrow { color: var(--accent); transform: translateX(3px); }
.section-label { font: 500 12px/1 var(--font-body); letter-spacing: 0.04em; text-transform: uppercase; color: var(--muted); padding-top: 12px; border-top: 1px solid var(--border); margin-bottom: 14px; }
.secondary-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(200px, 1fr)); gap: 10px; }
.secondary-card { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-md); padding: 18px 20px; display: flex; flex-direction: column; gap: 8px; text-decoration: none; color: var(--fg); transition: box-shadow 0.15s, border-color 0.15s; }
.secondary-card:hover { border-color: var(--muted); box-shadow: var(--shadow-sm); text-decoration: none; }
.sc-icon { width: 32px; height: 32px; border-radius: 8px; display: flex; align-items: center; justify-content: center; color: var(--accent); background: var(--accent-bg); }
.sc-icon svg { width: 16px; height: 16px; }
.secondary-card h4 { font: 500 13px/1.3 var(--font-display); }
.secondary-card p { font: 400 12px/1.4 var(--font-body); color: var(--muted); }
@media (max-width: 768px) { .home { padding: 0 16px; } .home-hero { padding: 40px 0 28px; } .home-hero h1 { font-size: 22px; } .feature-grid { grid-template-columns: 1fr; } .secondary-grid { grid-template-columns: 1fr 1fr; } }
@media (max-width: 480px) { .secondary-grid { grid-template-columns: 1fr; } }
</style>
