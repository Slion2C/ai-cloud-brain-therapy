<template>
  <section id="hero" class="hero" aria-labelledby="hero-title">
    <div class="wrap hero-inner">
      <!-- eyebrow -->
      <div class="reveal">
        <span class="eyebrow">
          <span class="eyebrow-dot"></span>
          智慧云脑诊疗平台 · 教学原型
        </span>
      </div>

      <!-- 主标题:衬线斜体强调"温柔" -->
      <h1 id="hero-title" class="hero-title reveal">
        让每一次就医,都被<span class="serif-italic">温柔</span>以待
      </h1>

      <p class="hero-sub reveal">
        AI 辅助 · 24h 陪伴 · 让分诊、挂号、就诊、复诊全程可信赖。
      </p>

      <div class="hero-actions reveal">
        <a href="http://localhost:5173" target="_blank" rel="noopener" class="btn-primary">
          立即体验
        </a>
        <a href="#journey" class="btn-ghost">
          <svg width="16" height="16" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
            <path d="M8 5v14l11-7z" />
          </svg>
          了解产品详情
        </a>
      </div>

      <div class="hero-meta reveal">
        <div class="meta-item">
          <div class="m-num">6+</div>
          <div class="m-lbl">教学医院合作</div>
        </div>
        <div class="meta-item">
          <div class="m-num">100%</div>
          <div class="m-lbl">数据本地</div>
        </div>
        <div class="meta-item">
          <div class="m-num">24h</div>
          <div class="m-lbl">复诊陪伴</div>
        </div>
      </div>
    </div>
  </section>
</template>

<script setup>
// 纯展示组件
</script>

<style scoped>
/* ───────── 复刻自 临时参考.html 的 hero 布局规格 ───────── */

.hero {
  position: relative;
  min-height: 100vh;
  display: flex;
  align-items: flex-end;
  padding: 0 0 70px;
  overflow: hidden;
  background: var(--bg-dark);
  color: var(--on-dark-fg);
}

/* 内容容器(覆盖全局 .wrap 的 align-items) */
.hero .wrap,
.hero-inner {
  position: relative;
  z-index: 2;
  width: 100%;
}

/* 顶部状态条深色(从 reference 借用) */
.hero::after {
  content: '';
  position: absolute;
  inset: 0;
  z-index: 1;
  background: linear-gradient(
    180deg,
    oklch(18% 0.015 160 / 0.55) 0%,
    oklch(18% 0.015 160 / 0.1) 40%,
    oklch(18% 0.015 160 / 0.92) 100%
  );
  pointer-events: none;
}

/* Eyebrow(基础规则在 global.css) */
.eyebrow {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 0.72rem;
  font-weight: 600;
  letter-spacing: 0.18em;
  text-transform: uppercase;
  color: var(--smart-teal);
  background: transparent;
  border: none;
  padding: 0;
  border-radius: 0;
  margin-bottom: 20px;
}
.eyebrow-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--smart-teal);
}

/* 主标题 */
.hero-title {
  font-size: clamp(3rem, 8vw, 6.5rem);
  line-height: 0.96;
  letter-spacing: -0.03em;
  font-weight: 800;
  color: var(--on-dark-fg);
  max-width: 14ch;
  margin: 0;
}
/* 衬线斜体强调(reference .serif italic) */
.hero-title .serif-italic {
  font-family: Georgia, 'Songti SC', 'STSong', serif;
  font-style: italic;
  font-weight: 400;
  font-size: 1.05em;
  color: var(--smart-teal);
}

/* 副标题 */
.hero-sub {
  margin-top: 26px;
  max-width: 46ch;
  font-size: 1.12rem;
  line-height: 1.55;
  color: var(--on-dark-muted);
}

/* 双 CTA */
.hero-actions {
  margin-top: 36px;
  display: flex;
  gap: 14px;
  align-items: center;
  flex-wrap: wrap;
}
.btn-primary {
  padding: 16px 30px;
  border-radius: 100px;
  background: var(--smart-teal);
  color: oklch(100% 0 0);
  font-weight: 700;
  font-size: 1rem;
  transition: all 0.5s cubic-bezier(0.22, 1, 0.36, 1);
  display: inline-flex;
  align-items: center;
  text-decoration: none;
}
.btn-primary:hover {
  background: var(--smart-teal-hover);
  transform: translateY(-3px);
  box-shadow: var(--shadow-teal);
}
.btn-ghost {
  padding: 16px 28px;
  border-radius: 100px;
  border: 1px solid oklch(97.5% 0.006 160 / 0.25);
  font-weight: 600;
  font-size: 1rem;
  color: var(--on-dark-fg);
  display: inline-flex;
  align-items: center;
  gap: 10px;
  transition: all 0.5s cubic-bezier(0.22, 1, 0.36, 1);
  text-decoration: none;
}
.btn-ghost:hover {
  background: oklch(97.5% 0.006 160 / 0.08);
}

/* 微型指标 */
.hero-meta {
  margin-top: 46px;
  display: flex;
  gap: 38px;
  flex-wrap: wrap;
}
.hero-meta .m-num {
  font-size: 2rem;
  font-weight: 800;
  letter-spacing: -0.02em;
  color: var(--on-dark-fg);
  line-height: 1;
}
.hero-meta .m-lbl {
  font-size: 0.82rem;
  color: var(--on-dark-muted);
  margin-top: 2px;
}

/* reveal 动画(为避免与全局 .reveal 冲突,这里只控制初始可见性) */
.hero-title.reveal,
.hero-sub.reveal,
.hero-actions.reveal,
.hero-meta.reveal,
.eyebrow.reveal {
  opacity: 0;
  transform: translateY(34px);
  transition: opacity 0.9s cubic-bezier(0.22, 1, 0.36, 1),
              transform 0.9s cubic-bezier(0.22, 1, 0.36, 1);
}
/* 外层 reveal 容器:渐入 5 步交错 */
.hero-title.reveal { transition-delay: 0s; }
.hero-sub.reveal { transition-delay: 0.08s; }
.hero-actions.reveal { transition-delay: 0.16s; }
.hero-meta.reveal { transition-delay: 0.24s; }

/* 滚动揭示:进入视口后加 .in(class 由 useReveal 注入) */
.hero :deep(.reveal.in) {
  opacity: 1;
  transform: none;
}

@media (max-width: 768px) {
  .hero {
    min-height: auto;
    padding: 120px 0 60px;
    align-items: flex-start;
  }
  .hero-title {
    font-size: clamp(2.4rem, 8vw, 3.5rem);
  }
  .hero-actions {
    gap: 10px;
  }
  .btn-primary,
  .btn-ghost {
    padding: 12px 22px;
    font-size: 0.92rem;
  }
  .hero-meta {
    gap: 26px;
    margin-top: 36px;
  }
  .hero-meta .m-num {
    font-size: 1.5rem;
  }
}

@media (max-width: 480px) {
  .hero {
    padding: 100px 0 50px;
  }
  .hero-meta {
    flex-direction: column;
    gap: 16px;
  }
}
</style>
