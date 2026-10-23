<template>
  <div class="home-root">
    <!-- Full-screen background -->
    <div class="home-bg" role="img" aria-label="背景图片"></div>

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

    <!-- Left-aligned content -->
    <div class="home-content">
      <div class="home-hero">
        <div class="home-hero-badge">教学实训系统</div>
        <h1 class="home-hero-title">医生工作站</h1>
        <p class="home-hero-desc">AI 辅助诊疗 · 完整临床工作流</p>
        <router-link to="/dashboard" class="home-hero-cta">
          <span>进入仪表盘</span>
          <svg class="cta-arrow" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="2" width="14" height="14"><path d="M6 3l5 5-5 5"/></svg>
        </router-link>
      </div>

      <div class="home-cards">
        <router-link
          v-for="(item, i) in quickEntries"
          :key="item.to"
          :to="item.to"
          class="home-card"
          :style="{ animationDelay: i * 0.08 + 's' }"
        >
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
  { title: '仪表盘', desc: '今日概览与待办', to: '/dashboard',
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
  position: relative;
  overflow: hidden;
}

/*
  Full-screen background.
  Replace gradient with your image:
  background: url('/images/hero-clinic.jpg') center/cover no-repeat;
*/
.home-bg {
  position: fixed;
  inset: 0;
  z-index: 0;
  background:
    radial-gradient(ellipse 70% 55% at 25% 45%, oklch(80% 0.08 150 / 0.22) 0%, transparent 65%),
    radial-gradient(ellipse 50% 40% at 75% 65%, oklch(85% 0.05 140 / 0.14) 0%, transparent 55%),
    linear-gradient(170deg, oklch(97% 0.012 150) 0%, #fff 50%, oklch(95% 0.02 145) 100%);
  background-size: 200% 200%;
  animation: bgDrift 24s ease-in-out infinite alternate;
}

@keyframes bgDrift {
  0%   { background-position: 0% 50%; }
  50%  { background-position: 100% 50%; }
  100% { background-position: 0% 50%; }
}

/* Brand */
.home-brand {
  position: fixed;
  top: 28px;
  left: 48px;
  z-index: 10;
  display: flex;
  align-items: center;
  gap: 10px;
  animation: fadeSlideIn 0.6s ease-out both;
}
.home-brand-icon {
  width: 34px;
  height: 34px;
  border-radius: 9px;
  background: var(--accent);
  color: #fff;
  display: grid;
  place-items: center;
}
.home-brand-name {
  font: 700 16px/1 var(--font-display);
  color: var(--fg);
  letter-spacing: -0.01em;
}

/* Left content */
.home-content {
  position: relative;
  z-index: 5;
  width: 100%;
  max-width: 540px;
  padding: 0 48px;
  margin-top: 14vh;
  display: flex;
  flex-direction: column;
}

/* Hero entrance */
.home-hero {
  margin-bottom: 40px;
  animation: fadeSlideIn 0.5s ease-out both;
}
.home-hero-badge {
  display: inline-block;
  font: 500 10px/1 var(--font-body);
  letter-spacing: 0.08em;
  text-transform: uppercase;
  color: var(--accent);
  background: var(--accent-soft);
  padding: 5px 14px;
  border-radius: 999px;
  margin-bottom: 20px;
}
.home-hero-title {
  font: 800 42px/1.1 var(--font-display);
  letter-spacing: -0.03em;
  margin-bottom: 10px;
  color: var(--fg);
}
.home-hero-desc {
  font: 400 15px/1.6 var(--font-body);
  color: var(--muted);
  max-width: 40ch;
  margin-bottom: 32px;
}
.home-hero-cta {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  padding: 13px 36px;
  background: var(--accent);
  color: #fff;
  border-radius: var(--radius-md);
  font: 600 15px/1 var(--font-body);
  text-decoration: none;
  transition: background 0.2s, transform 0.05s, box-shadow 0.2s;
  box-shadow: 0 4px 24px oklch(54% 0.12 160 / 0.3);
}
.home-hero-cta:hover {
  background: var(--accent-hover);
  text-decoration: none;
  color: #fff;
  box-shadow: 0 6px 32px oklch(54% 0.12 160 / 0.35);
}
.home-hero-cta:active {
  transform: translateY(1px);
}
.cta-arrow {
  transition: transform 0.2s var(--ease-out);
}
.home-hero-cta:hover .cta-arrow {
  transform: translateX(4px);
}

/* Quick cards entrance */
.home-cards {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
  width: 100%;
}
.home-card {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 18px 20px;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  text-decoration: none;
  color: var(--fg);
  transition: box-shadow 0.25s var(--ease-out), border-color 0.25s var(--ease-out);
  animation: fadeSlideIn 0.5s ease-out both;
  animation-fill-mode: both;
}
.home-card:hover {
  box-shadow: var(--shadow-md);
  border-color: color-mix(in oklch, var(--accent) 30%, var(--border));
  text-decoration: none;
}
.home-card:hover .home-card-icon {
  transform: scale(1.08);
}
.home-card-icon {
  width: 40px;
  height: 40px;
  border-radius: 10px;
  display: grid;
  place-items: center;
  flex-shrink: 0;
  color: var(--accent);
  background: var(--accent-soft);
  transition: transform 0.25s var(--ease-out);
}
.home-card-icon svg {
  width: 20px;
  height: 20px;
}
.home-card-body {
  flex: 1;
  min-width: 0;
}
.home-card-title {
  font: 600 14px/1.3 var(--font-display);
  letter-spacing: -0.01em;
}
.home-card-desc {
  font: 400 12px/1.3 var(--font-body);
  color: var(--muted);
  margin-top: 2px;
}

/* Entrance keyframes */
@keyframes fadeSlideIn {
  from {
    opacity: 0;
    transform: translateY(12px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

/* Footer */
.home-footer {
  position: fixed;
  bottom: 22px;
  left: 48px;
  z-index: 5;
  font: 400 11px/1 var(--font-body);
  color: oklch(62% 0.01 150);
  animation: fadeSlideIn 0.6s ease-out 0.5s both;
}

/* Reduced motion */
@media (prefers-reduced-motion: reduce) {
  .home-bg { animation: none; }
  .home-brand, .home-hero, .home-card, .home-footer { animation: none; }
  .home-card-icon { transition: none; }
  .home-card:hover .home-card-icon { transform: none; }
  .cta-arrow { transition: none; }
  .home-hero-cta:hover .cta-arrow { transform: none; }
}

@media (max-width: 480px) {
  .home-content { padding: 0 24px; margin-top: 10vh; }
  .home-hero-title { font-size: 32px; }
  .home-hero-cta { width: 100%; justify-content: center; }
  .home-cards { grid-template-columns: 1fr; }
  .home-brand { left: 24px; top: 20px; }
  .home-footer { left: 24px; }
}
</style>
