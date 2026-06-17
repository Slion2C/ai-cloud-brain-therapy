<template>
  <div class="home-root">
    <div class="home-bg" role="img" aria-label="背景图片"></div>

    <div class="home-brand">
      <div class="home-brand-icon">
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" width="18" height="18">
          <circle cx="12" cy="12" r="10"/>
          <path d="M12 8v8M8 12h8"/>
        </svg>
      </div>
      <span class="home-brand-name">云脑诊疗</span>
    </div>

    <div class="home-content">
      <div class="home-hero">
        <div class="home-hero-badge">教学实训系统</div>
        <h1 class="home-hero-title">医生工作站</h1>
        <p class="home-hero-desc">AI 辅助诊疗 · 完整临床工作流</p>
        <router-link to="/dashboard" class="home-hero-cta">
          <span>进入工作台</span>
          <svg class="cta-arrow" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="2" width="14" height="14"><path d="M6 3l5 5-5 5"/></svg>
        </router-link>
      </div>

      <div class="home-cards">
        <router-link
          v-for="item in quickEntries"
          :key="item.to"
          :to="item.to"
          class="home-card"
        >
          <div class="home-card-icon" v-html="item.icon"></div>
          <div class="home-card-body">
            <div class="home-card-title">{{ item.title }}</div>
            <div class="home-card-desc">{{ item.desc }}</div>
          </div>
        </router-link>
      </div>
    </div>

    <p class="home-footer">教学实训版本 v1.0</p>
  </div>
</template>

<script setup>
const quickEntries = [
  { title: '工作台', desc: '今日概览与待办', to: '/dashboard',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6"><rect x="3" y="3" width="8" height="8" rx="1.5"/><rect x="13" y="3" width="8" height="8" rx="1.5"/><rect x="3" y="13" width="8" height="8" rx="1.5"/><rect x="13" y="13" width="8" height="8" rx="1.5"/></svg>' },
  { title: '候诊', desc: '今日挂号队列', to: '/queue',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6"><rect x="3" y="3" width="18" height="18" rx="2"/><path d="M3 9h18"/><path d="M9 21V9"/></svg>' },
  { title: '病历', desc: '历史与 AI 病历', to: '/records',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6"><path d="M17 3a2.83 2.83 0 1 1 4 4L7.5 20.5 2 22l1.5-5.5L17 3z"/></svg>' },
  { title: '处方', desc: 'AI 处方审核', to: '/prescription',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6"><rect x="4" y="2" width="16" height="20" rx="2"/><path d="M9 8h6"/><path d="M9 12h6"/><path d="M9 16h4"/></svg>' },
]
</script>

<style scoped>
/*
  Distilled: removed animated entrance, bgDrift, hover scale, CTA glow,
  arrow translate. Kept a single static gradient and gentle hover lift.
*/
.home-root {
  min-height: 100vh;
  width: 100%;
  display: flex;
  flex-direction: column;
  position: relative;
  overflow: hidden;
}

.home-bg {
  position: fixed;
  inset: 0;
  z-index: 0;
  background: linear-gradient(170deg, oklch(94% 0.012 160) 0%, oklch(96% 0.008 180) 50%, oklch(95% 0.015 140) 100%);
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

.home-hero { margin-bottom: 40px; }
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
  transition: background 0.2s, transform 0.05s;
}
.home-hero-cta:hover {
  background: var(--accent-hover);
  color: #fff;
}
.home-hero-cta:active { transform: translateY(1px); }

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
  gap: 14px;
  padding: 18px 20px;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  text-decoration: none;
  color: var(--fg);
  transition: border-color 0.15s;
}
.home-card:hover {
  border-color: var(--accent);
  text-decoration: none;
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
}
.home-card-icon svg { width: 20px; height: 20px; }
.home-card-body { flex: 1; min-width: 0; }
.home-card-title { font: 600 14px/1.3 var(--font-display); letter-spacing: -0.01em; }
.home-card-desc { font: 400 12px/1.3 var(--font-body); color: var(--muted); margin-top: 2px; }

/* Footer */
.home-footer {
  position: fixed;
  bottom: 22px;
  left: 48px;
  z-index: 5;
  font: 400 11px/1 var(--font-body);
  color: var(--muted);
}

@media (prefers-reduced-motion: reduce) {
  .home-hero-cta, .home-card { transition: none; }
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
