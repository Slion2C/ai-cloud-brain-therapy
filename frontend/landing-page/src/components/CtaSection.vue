<template>
  <section id="cta" class="cta" aria-labelledby="cta-title">
    <div class="wrap">
      <div class="cta-inner">
        <div class="cta-orb" aria-hidden="true"></div>
        <div class="cta-orb cta-orb-2" aria-hidden="true"></div>

        <span class="cta-eyebrow reveal">READY WHEN YOU ARE</span>
        <h2 id="cta-title" class="cta-title reveal">
          准备好开始一段<br />
          <span class="accent">温暖的诊疗</span>了吗?
        </h2>
        <p class="cta-sub reveal">
          3 步完成体验,无注册门槛,本落地页不收集任何信息。
        </p>
        <div class="cta-actions reveal">
          <a href="http://localhost:5173" target="_blank" rel="noopener" class="cta-btn primary">
            进入患者端
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
              <path d="M5 12h14" /><path d="m13 6 6 6-6 6" />
            </svg>
          </a>
          <a href="http://localhost:5174" target="_blank" rel="noopener" class="cta-btn secondary">
            进入医生端
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
              <path d="M5 12h14" /><path d="m13 6 6 6-6 6" />
            </svg>
          </a>
        </div>
        <p class="cta-disclaimer reveal">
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
  background: linear-gradient(135deg, var(--smart-teal), oklch(60% 0.08 160));
  overflow: hidden;
  color: white;
}

/* 装饰光晕—缓慢漂浮 */
.cta-orb {
  position: absolute;
  border-radius: 50%;
  filter: blur(80px);
  pointer-events: none;
  z-index: 0;
  animation: orbFloat 25s ease-in-out infinite;
}
.cta-orb {
  width: 500px;
  height: 500px;
  top: -120px;
  right: -100px;
  background: radial-gradient(circle, rgba(255,255,255,0.15), transparent 70%);
}
.cta-orb-2 {
  width: 400px;
  height: 400px;
  bottom: -80px;
  left: -80px;
  background: radial-gradient(circle, rgba(255,255,255,0.08), transparent 70%);
  animation-delay: -12s;
  animation-duration: 35s;
}

@keyframes orbFloat {
  0%   { transform: translate3d(0, 0, 0) scale(1); }
  50%  { transform: translate3d(30px, -20px, 0) scale(1.05); }
  100% { transform: translate3d(0, 0, 0) scale(1); }
}

.cta-inner > * { position: relative; z-index: 1; }

/* 交错入场 */
.cta-eyebrow.reveal,
.cta-title.reveal,
.cta-sub.reveal,
.cta-actions.reveal,
.cta-disclaimer.reveal {
  opacity: 0;
  transform: translateY(24px);
  transition: opacity 0.8s cubic-bezier(0.22, 1, 0.36, 1),
              transform 0.8s cubic-bezier(0.22, 1, 0.36, 1);
}
.cta-eyebrow.reveal { transition-delay: 0s; }
.cta-title.reveal { transition-delay: 0.1s; }
.cta-sub.reveal { transition-delay: 0.2s; }
.cta-actions.reveal { transition-delay: 0.3s; }
.cta-disclaimer.reveal { transition-delay: 0.4s; }
.cta-inner :deep(.reveal.in) {
  opacity: 1;
  transform: none;
}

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
  color: white;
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
  transition: all 0.4s cubic-bezier(0.22, 1, 0.36, 1);
}

.cta-btn.primary {
  background: white;
  color: var(--smart-teal);
}
.cta-btn.primary:hover {
  transform: translateY(-3px);
  box-shadow: 0 14px 38px rgba(61, 46, 42, 0.18);
}

.cta-btn.secondary {
  background: rgba(255, 255, 255, 0.12);
  color: white;
  border: 1px solid rgba(255, 255, 255, 0.4);
  backdrop-filter: blur(6px);
}
.cta-btn.secondary:hover {
  background: rgba(255, 255, 255, 0.22);
  transform: translateY(-3px);
}

/* 箭头滑入 */
.cta-btn svg {
  transition: transform 0.3s cubic-bezier(0.22, 1, 0.36, 1);
}
.cta-btn:hover svg {
  transform: translateX(4px);
}

.cta-disclaimer {
  margin-top: 28px;
  font-size: 0.82rem;
  color: rgba(255, 255, 255, 0.7);
  letter-spacing: 0.04em;
}

@media (max-width: 620px) {
  .cta-inner { padding: 56px 26px 50px; }
}

@media (prefers-reduced-motion: reduce) {
  .cta-orb { animation: none; }
  .cta-eyebrow.reveal,
  .cta-title.reveal,
  .cta-sub.reveal,
  .cta-actions.reveal,
  .cta-disclaimer.reveal {
    opacity: 1;
    transform: none;
    transition: none;
  }
}
</style>
