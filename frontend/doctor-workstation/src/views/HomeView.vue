<template>
  <div class="home-root">
    <!-- Full-screen background -->
    <div class="home-bg" role="img" aria-label="背景图片"></div>
    <div class="home-overlay"></div>

    <!-- Brand mark -->
    <div class="home-brand">
      <div class="home-brand-icon">
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" width="18" height="18">
          <circle cx="12" cy="12" r="10"/>
          <path d="M12 8v8M8 12h8"/>
        </svg>
      </div>
      <span class="home-brand-name">云脑诊疗</span>
    </div>

    <!-- Center content -->
    <div class="home-center">
      <div class="home-hero">
        <div class="home-hero-badge">教学实训系统</div>
        <h1 class="home-hero-title">医生工作站</h1>
        <p class="home-hero-desc">AI 辅助诊疗 · 完整临床工作流</p>
        <router-link to="/dashboard" class="home-hero-cta">
          进入工作台
          <svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="2" width="14" height="14"><path d="M6 3l5 5-5 5"/></svg>
        </router-link>
      </div>

      <div class="home-cards">
        <router-link v-for="item in quickEntries" :key="item.to" :to="item.to" class="home-card">
          <div class="home-card-icon" v-html="item.icon"></div>
          <div class="home-card-body">
            <div class="home-card-title">{{ item.title }}</div>
            <div class="home-card-desc">{{ item.desc }}</div>
          </div>
        </router-link>
      </div>
    </div>

    <!-- Footer -->
    <p class="home-footer">通过左侧导航栏访问全部功能 · 教学实训版本 v1.0</p>
  </div>
</template>

<script setup>
const quickEntries = [
  { title: '工作台', desc: '今日概览与待办', to: '/dashboard',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6"><rect x="3" y="3" width="8" height="8" rx="1.5"/><rect x="13" y="3" width="8" height="8" rx="1.5"/><rect x="3" y="13" width="8" height="8" rx="1.5"/><rect x="13" y="13" width="8" height="8" rx="1.5"/></svg>' },
  { title: '患者列表', desc: '今日挂号队列', to: '/patient-list',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6"><rect x="3" y="3" width="18" height="18" rx="2"/><path d="M3 9h18"/><path d="M9 21V9"/></svg>' },
  { title: '问诊录入', desc: 'AI 辅助病历生成', to: '/consultation-record',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6"><path d="M17 3a2.83 2.83 0 1 1 4 4L7.5 20.5 2 22l1.5-5.5L17 3z"/></svg>' },
  { title: '处方开具', desc: 'AI 处方审核', to: '/prescription',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6"><rect x="4" y="2" width="16" height="20" rx="2"/><path d="M9 8h6"/><path d="M9 12h6"/><path d="M9 16h4"/></svg>' },
]
</script>

<style scoped>
.home-root {
  min-height: 100vh;
  width: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  position: relative;
  overflow: hidden;
}

/* Full-screen background image placeholder */
/*
  Replace the gradient below with your actual image:
  background-image: url('/images/hero-clinic.jpg');
  Recommended: a wide-angle clinic interior or medical abstract,
  keep it subdued (brightness 0.4-0.6) so text remains readable.
*/
.home-bg {
  position: fixed;
  inset: 0;
  z-index: 0;
  background:
    radial-gradient(ellipse 80% 60% at 30% 40%, oklch(75% 0.04 160 / 0.3) 0%, transparent 70%),
    radial-gradient(ellipse 60% 50% at 70% 60%, oklch(70% 0.03 200 / 0.2) 0%, transparent 60%),
    linear-gradient(165deg, oklch(92% 0.01 160) 0%, oklch(96% 0.005 180) 40%, oklch(94% 0.008 140) 100%);
  background-size: cover;
  background-position: center;
}

/* Soft overlay for readability if image is used */
.home-overlay {
  position: fixed;
  inset: 0;
  z-index: 1;
  background: radial-gradient(ellipse 100% 80% at 50% 50%, transparent 40%, oklch(97% 0.005 160 / 0.6) 100%);
  pointer-events: none;
}

/* Brand */
.home-brand {
  position: fixed;
  top: 24px;
  left: 28px;
  z-index: 10;
  display: flex;
  align-items: center;
  gap: 8px;
}
.home-brand-icon {
  width: 32px;
  height: 32px;
  border-radius: 8px;
  background: var(--accent);
  color: #fff;
  display: grid;
  place-items: center;
}
.home-brand-name {
  font: 600 15px/1 var(--font-display);
  color: var(--fg);
}

/* Center content */
.home-center {
  position: relative;
  z-index: 5;
  width: 100%;
  max-width: 480px;
  padding: 0 24px;
  display: flex;
  flex-direction: column;
  align-items: center;
}

/* Hero */
.home-hero {
  text-align: center;
  margin-bottom: 36px;
}
.home-hero-badge {
  display: inline-block;
  font: 500 10px/1 var(--font-body);
  letter-spacing: 0.06em;
  text-transform: uppercase;
  color: var(--muted);
  background: oklch(93% 0.008 160 / 0.7);
  padding: 4px 12px;
  border-radius: 999px;
  margin-bottom: 16px;
  backdrop-filter: blur(4px);
}
.home-hero-title {
  font: 700 30px/1.2 var(--font-display);
  letter-spacing: -0.025em;
  margin-bottom: 8px;
  color: var(--fg);
}
.home-hero-desc {
  font: 400 14px/1.5 var(--font-body);
  color: var(--muted);
  margin-bottom: 28px;
}
.home-hero-cta {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 11px 32px;
  background: var(--accent);
  color: #fff;
  border-radius: var(--radius-md);
  font: 500 14px/1 var(--font-body);
  text-decoration: none;
  transition: background 0.2s, transform 0.05s;
  box-shadow: 0 2px 12px oklch(54% 0.12 160 / 0.25);
}
.home-hero-cta:hover {
  background: var(--accent-hover);
  text-decoration: none;
  color: #fff;
  box-shadow: 0 4px 20px oklch(54% 0.12 160 / 0.3);
}
.home-hero-cta:active {
  transform: translateY(1px);
}

/* Quick cards */
.home-cards {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
  width: 100%;
}
.home-card {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 16px 18px;
  background: color-mix(in oklch, var(--surface) 88%, transparent);
  border: 1px solid oklch(89% 0.007 160 / 0.5);
  border-radius: var(--radius-lg);
  text-decoration: none;
  color: var(--fg);
  transition: background 0.2s, border-color 0.2s, box-shadow 0.2s;
  backdrop-filter: blur(8px);
}
.home-card:hover {
  background: var(--surface);
  border-color: var(--border);
  box-shadow: var(--shadow-sm);
  text-decoration: none;
}
.home-card-icon {
  width: 36px;
  height: 36px;
  border-radius: 8px;
  display: grid;
  place-items: center;
  flex-shrink: 0;
  color: var(--accent);
  background: var(--accent-soft);
}
.home-card-icon svg {
  width: 18px;
  height: 18px;
}
.home-card-body {
  flex: 1;
  min-width: 0;
}
.home-card-title {
  font: 500 13px/1.3 var(--font-display);
}
.home-card-desc {
  font: 400 11px/1.3 var(--font-body);
  color: var(--muted);
  margin-top: 2px;
}

/* Footer */
.home-footer {
  position: fixed;
  bottom: 20px;
  z-index: 5;
  font: 400 11px/1 var(--font-body);
  color: oklch(78% 0.007 160);
  text-align: center;
}

@media (max-width: 480px) {
  .home-hero-title { font-size: 26px; }
  .home-cards { grid-template-columns: 1fr; }
  .home-brand { top: 18px; left: 20px; }
}
</style>
