<template>
  <section id="hero" class="hero" aria-labelledby="hero-title">
    <img class="hero-bg-img" :src="bgImage" alt="" aria-hidden="true" />
    <div class="wrap hero-inner">
      <div class="hero-eyebrow reveal"><span class="hero-eyebrow-dot" aria-hidden="true"></span>证据约束 · AI 医疗协作</div>
      <h1 id="hero-title" class="hero-title reveal">
        患者问诊,<br /><span class="serif-italic">医生确认</span>
      </h1>

      <p class="hero-sub reveal">
        从症状到检查、病历和处方,所有 AI 建议都留有依据并等待医生确认。
      </p>

      <div class="hero-actions reveal">
        <a href="#access" data-role="patient" class="btn-primary" @click="openRole('patient')">
          进入患者端
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M5 12h14"/><path d="m13 6 6 6-6 6"/></svg>
        </a>
        <a href="#access" data-role="doctor" class="btn-ghost" @click="openRole('doctor')">
          进入医生端
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M5 12h14"/><path d="m13 6 6 6-6 6"/></svg>
        </a>
        <a href="#capabilities" class="hero-detail-link">
          <svg width="16" height="16" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
            <path d="M8 5v14l11-7z" />
          </svg>
          了解产品详情
        </a>
      </div>
    </div>
  </section>
</template>

<script setup>
import { ref } from 'vue'
import bgImg1 from '../assets/hero-bg.png'
import bgImg2 from '../assets/hero-bg-warm.png'

const images = [bgImg1, bgImg2]
const bgImage = ref(images[Math.floor(Math.random() * images.length)])

const openRole = (role) => {
  window.dispatchEvent(new CustomEvent('landing:open-role', { detail: role }))
}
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
  background: #e8ddd0;
  color: var(--on-dark-fg);
}

.hero-bg-img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: center 30%;
  filter: saturate(.72) brightness(.72);
  z-index: 0;
}

/* 内容容器(覆盖全局 .wrap 的 align-items) */
.hero .wrap,
.hero-inner {
  position: relative;
  z-index: 3;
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
    rgba(4, 28, 31, 0.24) 0%,
    rgba(4, 28, 31, 0.12) 30%,
    rgba(3, 21, 23, 0.78) 100%
  );
  pointer-events: none;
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
.hero-eyebrow {
  display: inline-flex;
  align-items: center;
  gap: 9px;
  margin-bottom: 18px;
  color: var(--on-dark-muted);
  font-size: .78rem;
  font-weight: 750;
  letter-spacing: .14em;
}
.hero-eyebrow-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #69efda;
  box-shadow: 0 0 0 5px rgba(105, 239, 218, .14), 0 0 22px rgba(105, 239, 218, .75);
}
/* 衬线斜体强调(reference .serif italic) + 呼吸光晕 */
.hero-title .serif-italic {
  font-family: Georgia, 'Songti SC', 'STSong', serif;
  font-style: italic;
  font-weight: 400;
  font-size: 1.05em;
  color: var(--smart-teal);
  text-shadow: 0 0 20px oklch(54% 0.12 160 / 0.3);
  animation: breathe 4s ease-in-out infinite;
}
@keyframes breathe {
  0%, 100% { text-shadow: 0 0 20px oklch(54% 0.12 160 / 0.3); }
  50% { text-shadow: 0 0 40px oklch(54% 0.12 160 / 0.5), 0 0 60px oklch(54% 0.12 160 / 0.15); }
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
.btn-primary svg {
  transition: transform 0.4s var(--ease);
}
.btn-primary:hover svg {
  transform: translateX(4px);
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
.hero-detail-link {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 12px 4px;
  color: var(--on-dark-muted);
  font-size: .92rem;
  font-weight: 600;
}
.hero-detail-link:hover { color: var(--on-dark-fg); }
.hero-detail-link svg { transition: transform .3s var(--ease); }
.hero-detail-link:hover svg { transform: translateX(3px); }
.btn-ghost svg {
  transition: transform 0.4s var(--ease);
}
.btn-ghost:hover svg {
  transform: translateX(4px);
}

/* reveal 动画(为避免与全局 .reveal 冲突,这里只控制初始可见性) */
.hero-title.reveal,
.hero-eyebrow.reveal,
.hero-sub.reveal,
.hero-actions.reveal {
  /* 首屏内容必须在首帧可读，避免 IntersectionObserver 尚未回调时整块空白。 */
  opacity: 1;
  transform: none;
  transition: opacity 0.9s cubic-bezier(0.22, 1, 0.36, 1),
              transform 0.9s cubic-bezier(0.22, 1, 0.36, 1);
}
/* 外层 reveal 容器:渐入 3 步交错 */
.hero-title.reveal { transition-delay: 0s; }
.hero-eyebrow.reveal { transition-delay: 0s; }
.hero-sub.reveal { transition-delay: 0.08s; }
.hero-actions.reveal { transition-delay: 0.16s; }

/* 滚动揭示:进入视口后加 .in(class 由 useReveal 注入) */
.hero :deep(.reveal.in) {
  opacity: 1;
  transform: none;
}

@media (prefers-reduced-motion: reduce) {
  .hero-title .serif-italic {
    animation: none;
    text-shadow: 0 0 20px oklch(54% 0.12 160 / 0.3);
  }
}

/* ── 响应式：中等屏(平板) ── */
@media (max-width: 900px) {
  .hero {
    min-height: auto;
    padding: 120px 0 60px;
    align-items: flex-start;
  }
  .hero-title {
    font-size: clamp(2.4rem, 9vw, 4rem);
    max-width: 12ch;
  }
  .hero-eyebrow { margin-bottom: 14px; font-size: .7rem; }
  .hero-sub {
    font-size: 1.05rem;
    max-width: 40ch;
  }
  .hero-actions {
    gap: 10px;
  }
  .btn-primary,
  .btn-ghost {
    padding: 14px 24px;
    font-size: 0.92rem;
  }
  .hero-detail-link { width: 100%; justify-content: center; }
  .hero-bg-img {
    object-position: center 20%;
  }
}

/* ── 响应式：手机 ── */
@media (max-width: 620px) {
  .hero {
    padding: 108px 0 50px;
  }
  .hero-title {
    font-size: clamp(2rem, 10vw, 2.8rem);
    max-width: 10ch;
  }
  .hero-sub {
    margin-top: 20px;
    font-size: 0.92rem;
    max-width: 34ch;
  }
  .hero-actions {
    margin-top: 28px;
    flex-direction: column;
    align-items: flex-start;
    gap: 12px;
  }
  .btn-primary,
  .btn-ghost {
    width: 100%;
    justify-content: center;
    padding: 14px 20px;
    font-size: 0.92rem;
  }
  .hero-bg-img {
    object-position: 30% 15%;
  }
  .hero::after {
    background: linear-gradient(
      180deg,
      rgba(0, 0, 0, 0.12) 0%,
      rgba(0, 0, 0, 0.04) 25%,
      rgba(0, 0, 0, 0.75) 100%
    );
  }
}

/* ── 响应式：小屏手机 ── */
@media (max-width: 400px) {
  .hero {
    padding: 96px 0 40px;
  }
  .hero-title {
    font-size: clamp(1.7rem, 10vw, 2.2rem);
    max-width: 100%;
  }
  .hero-sub {
    font-size: 0.85rem;
    margin-top: 16px;
  }
  .btn-primary,
  .btn-ghost {
    padding: 12px 16px;
    font-size: 0.85rem;
  }
  .hero-actions {
    margin-top: 22px;
  }
}
</style>
