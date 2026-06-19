<template>
  <section id="hero" class="hero" aria-labelledby="hero-title">
    <!-- 动态光圈背景 -->
    <div class="hero-bg" aria-hidden="true">
      <div class="orb orb-1"></div>
      <div class="orb orb-2"></div>
      <div class="orb orb-3"></div>
    </div>

    <div class="wrap hero-inner reveal">
      <!-- 静态插画:手 + 云脑(纯 CSS) -->
      <div class="hero-illustration" aria-hidden="true">
        <div class="hand"></div>
        <div class="cloudbrain">
          <div class="cb-dot cb-1"></div>
          <div class="cb-dot cb-2"></div>
          <div class="cb-dot cb-3"></div>
          <div class="cb-line cb-line-1"></div>
          <div class="cb-line cb-line-2"></div>
        </div>
      </div>

      <span class="eyebrow">
        <span class="eyebrow-dot"></span>
        智慧云脑诊疗平台 · 教学原型
      </span>

      <h1 id="hero-title" class="hero-title">
        让每一次就医,都被<span class="accent">温柔以待</span>
      </h1>

      <p class="hero-sub">
        AI 辅助 · 24h 陪伴 · 让分诊、挂号、就诊、复诊全程可信赖。
      </p>

      <div class="hero-actions">
        <a href="http://localhost:5173" target="_blank" rel="noopener" class="btn-primary">
          立即体验
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
            <path d="M5 12h14" />
            <path d="m13 6 6 6-6 6" />
          </svg>
        </a>
        <a href="#journey" class="btn-ghost">了解产品详情</a>
      </div>

      <div class="hero-meta">
        <div class="meta-item">
          <div class="meta-num">6+</div>
          <div class="meta-lbl">教学医院合作</div>
        </div>
        <div class="meta-item">
          <div class="meta-num">100%</div>
          <div class="meta-lbl">数据本地</div>
        </div>
        <div class="meta-item">
          <div class="meta-num">24h</div>
          <div class="meta-lbl">复诊陪伴</div>
        </div>
      </div>

      <a href="#trust" class="scroll-hook" aria-label="向下滚动到下一段">
        <span>向下滚动</span>
        <span class="hook-line"></span>
      </a>
    </div>
  </section>
</template>

<script setup>
// 纯展示组件
</script>

<style scoped>
.hero {
  position: relative;
  min-height: calc(100vh - 80px);
  display: flex;
  align-items: center;
  overflow: hidden;
  padding: 80px 0 60px;
}

/* 动态光圈 */
.hero-bg {
  position: absolute;
  inset: 0;
  z-index: 0;
  pointer-events: none;
}
.orb {
  position: absolute;
  border-radius: 50%;
  filter: blur(60px);
  opacity: 0.55;
  animation: drift 30s ease-in-out infinite;
}
.orb-1 {
  width: 480px;
  height: 480px;
  top: -120px;
  left: -100px;
  background: radial-gradient(circle, var(--coral-soft), transparent 70%);
}
.orb-2 {
  width: 420px;
  height: 420px;
  bottom: -80px;
  right: -80px;
  background: radial-gradient(circle, var(--sage), transparent 70%);
  animation-delay: -10s;
  opacity: 0.4;
}
.orb-3 {
  width: 360px;
  height: 360px;
  top: 40%;
  left: 50%;
  background: radial-gradient(circle, var(--coral-tint), transparent 70%);
  animation-delay: -20s;
  opacity: 0.5;
}

.hero-inner {
  position: relative;
  z-index: 1;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 22px;
}

/* 静态插画:手 + 云脑 */
.hero-illustration {
  position: relative;
  width: 120px;
  height: 120px;
  margin-bottom: 8px;
}
.hand {
  position: absolute;
  bottom: 0;
  left: 0;
  width: 70px;
  height: 50px;
  background: var(--coral-tint);
  border-radius: 35px 35px 22px 22px;
  box-shadow: inset 0 -4px 0 rgba(61, 46, 42, 0.08);
}
.hand::before {
  content: '';
  position: absolute;
  top: -10px;
  right: 8px;
  width: 18px;
  height: 30px;
  background: var(--coral-tint);
  border-radius: 9px 9px 0 0;
  box-shadow: inset 0 -4px 0 rgba(61, 46, 42, 0.08);
}
.cloudbrain {
  position: absolute;
  top: 0;
  right: 0;
  width: 80px;
  height: 70px;
  background: var(--bg-white);
  border: 1.5px solid var(--ink-line);
  border-radius: 24px 24px 24px 8px;
  display: grid;
  place-items: center;
}
.cb-dot {
  position: absolute;
  width: 8px;
  height: 8px;
  background: var(--smart-teal);
  border-radius: 50%;
}
.cb-1 { top: 18px; left: 18px; }
.cb-2 { top: 14px; right: 18px; }
.cb-3 { bottom: 18px; left: 24px; }
.cb-line {
  position: absolute;
  background: var(--ink-line);
}
.cb-line-1 {
  width: 24px;
  height: 1px;
  top: 26px;
  left: 28px;
  transform: rotate(15deg);
}
.cb-line-2 {
  width: 18px;
  height: 1px;
  top: 38px;
  left: 30px;
  transform: rotate(-10deg);
}

/* Eyebrow */
.eyebrow {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 6px 14px;
  background: var(--bg-white);
  border: 1px solid var(--ink-line);
  border-radius: var(--radius-pill);
  font-size: 0.78rem;
  font-weight: 600;
  letter-spacing: 0.04em;
  color: var(--ink-soft);
}
.eyebrow-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--coral);
}

/* 主标 */
.hero-title {
  font-size: clamp(2.6rem, 6vw, 5rem);
  font-weight: 800;
  line-height: 1.05;
  letter-spacing: -0.03em;
  color: var(--ink);
  max-width: 14ch;
}
.hero-title .accent {
  color: var(--smart-teal);
}

.hero-sub {
  font-size: 1.1rem;
  color: var(--ink-soft);
  max-width: 50ch;
  line-height: 1.6;
}

/* 双 CTA */
.hero-actions {
  display: flex;
  gap: 14px;
  flex-wrap: wrap;
  align-items: center;
}
.btn-primary,
.btn-ghost {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 14px 28px;
  border-radius: var(--radius-pill);
  font-size: 1rem;
  font-weight: 700;
  transition: all 0.4s var(--ease);
}
.btn-primary {
  background: var(--coral);
  color: var(--bg-white);
}
.btn-primary:hover {
  background: #D26B53;
  transform: translateY(-3px);
  box-shadow: 0 14px 38px rgba(232, 130, 107, 0.4);
}
.btn-ghost {
  background: transparent;
  color: var(--ink);
  border: 1px solid var(--ink-line);
}
.btn-ghost:hover {
  border-color: var(--ink-soft);
  background: rgba(61, 46, 42, 0.04);
}

/* 微型指标 */
.hero-meta {
  display: flex;
  gap: 48px;
  flex-wrap: wrap;
  margin-top: 12px;
}
.meta-num {
  font-size: 2rem;
  font-weight: 800;
  color: var(--ink);
  letter-spacing: -0.02em;
  line-height: 1;
}
.meta-lbl {
  font-size: 0.85rem;
  color: var(--ink-soft);
  margin-top: 6px;
}

/* 滚动钩子 */
.scroll-hook {
  position: absolute;
  bottom: -20px;
  left: 0;
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 0.78rem;
  color: var(--ink-soft);
  letter-spacing: 0.12em;
  text-transform: uppercase;
}
.hook-line {
  display: block;
  width: 1px;
  height: 36px;
  background: var(--coral);
  position: relative;
  overflow: hidden;
}
.hook-line::after {
  content: '';
  position: absolute;
  top: 0;
  left: 0;
  width: 1px;
  height: 50%;
  background: var(--coral-soft);
  animation: scrollHint 2s ease-in-out infinite;
}
@keyframes scrollHint {
  0%, 100% { transform: translateY(-100%); }
  50% { transform: translateY(100%); }
}

@media (max-width: 768px) {
  .hero {
    min-height: auto;
    padding: 60px 0 80px;
  }
  .hero-meta {
    gap: 24px;
  }
  .meta-num {
    font-size: 1.5rem;
  }
  .scroll-hook {
    position: static;
    margin-top: 24px;
  }
}
</style>