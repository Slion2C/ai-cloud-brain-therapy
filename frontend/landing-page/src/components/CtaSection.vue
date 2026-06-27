<template>
  <section id="cta" class="cta" aria-labelledby="cta-title">
    <div class="wrap">
      <div class="cta-inner reveal">
        <span class="cta-eyebrow">READY WHEN YOU ARE</span>
        <h2 id="cta-title" class="cta-title">
          准备好开始一段<br />
          <span class="accent">温暖的诊疗</span>了吗?
        </h2>
        <p class="cta-sub">
          3 步完成体验,无注册门槛,本落地页不收集任何信息。
        </p>
        <div class="cta-actions">
          <a href="http://localhost:5173" target="_blank" rel="noopener" class="cta-btn primary">
            进入患者端
            <svg class="arr" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
              <path d="M5 12h14" />
              <path d="m13 6 6 6-6 6" />
            </svg>
          </a>
          <a href="http://localhost:5174" target="_blank" rel="noopener" class="cta-btn secondary">
            进入医生端
            <svg class="arr" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
              <path d="M5 12h14" />
              <path d="m13 6 6 6-6 6" />
            </svg>
          </a>
        </div>
        <p class="cta-disclaimer">
          这是教学原型 · 临床决策请以执业医师为准
        </p>
      </div>
    </div>
  </section>
</template>

<script setup>
// 纯展示组件
</script>

<style scoped>
.cta {
  padding: 110px 0;
  background: var(--bg-cream);
}
.cta-inner {
  position: relative;
  border-radius: 48px;
  padding: 86px 56px 70px;
  text-align: center;
  background: linear-gradient(135deg, var(--coral), var(--coral-soft));
  overflow: hidden;
  color: var(--bg-white);
}
.cta-inner::before {
  content: '';
  position: absolute;
  inset: 0;
  background: radial-gradient(circle at 50% 0%, rgba(255, 255, 255, 0.18), transparent 60%);
  pointer-events: none;
}
.cta-inner > * { position: relative; z-index: 1; }

.cta-eyebrow {
  display: inline-block;
  font-size: 0.78rem;
  font-weight: 600;
  letter-spacing: 0.18em;
  color: rgba(255, 255, 255, 0.85);
  margin-bottom: 16px;
}
.cta-title {
  font-size: clamp(2.4rem, 5vw, 4rem);
  font-weight: 800;
  line-height: 1.05;
  letter-spacing: -0.03em;
  margin-bottom: 18px;
  color: var(--bg-white);
}
.cta-title .accent {
  color: var(--bg-cream);
  text-shadow: 0 2px 0 rgba(61, 46, 42, 0.06);
}
.cta-sub {
  font-size: 1.05rem;
  color: rgba(255, 255, 255, 0.85);
  max-width: 50ch;
  margin: 0 auto 32px;
  line-height: 1.6;
}
.cta-actions {
  display: flex;
  gap: 14px;
  justify-content: center;
  flex-wrap: wrap;
}
.cta-btn {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 14px 30px;
  border-radius: var(--radius-pill);
  font-size: 1rem;
  font-weight: 700;
  transition: all 0.4s var(--ease);
}
.cta-btn.primary {
  background: var(--bg-white);
  color: var(--coral);
}
.cta-btn.primary:hover {
  transform: translateY(-3px);
  box-shadow: 0 14px 38px rgba(61, 46, 42, 0.18);
}
.cta-btn.secondary {
  background: rgba(255, 255, 255, 0.12);
  color: var(--bg-white);
  border: 1px solid rgba(255, 255, 255, 0.4);
  backdrop-filter: blur(6px);
}
.cta-btn.secondary:hover {
  background: rgba(255, 255, 255, 0.22);
  transform: translateY(-3px);
}
.cta-btn .arr {
  transition: transform 0.4s var(--ease);
}
.cta-btn:hover .arr {
  transform: translateX(4px);
}
.cta-disclaimer {
  margin-top: 28px;
  font-size: 0.82rem;
  color: rgba(255, 255, 255, 0.7);
  letter-spacing: 0.04em;
}

@media (max-width: 620px) {
  .cta-inner {
    padding: 56px 26px 50px;
  }
}
</style>