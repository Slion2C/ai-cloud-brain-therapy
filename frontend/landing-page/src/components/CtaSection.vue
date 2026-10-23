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
          选择你的入口，在安全的独立工作区完成登录和后续诊疗流程。
        </p>
        <div class="cta-actions">
          <a href="#access" data-role="patient" class="cta-btn primary" @click="openRole('patient')">
            进入患者端
            <svg class="arr" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
              <path d="M5 12h14" />
              <path d="m13 6 6 6-6 6" />
            </svg>
          </a>
          <a href="#access" data-role="doctor" class="cta-btn secondary" @click="openRole('doctor')">
            进入医生端
            <svg class="arr" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
              <path d="M5 12h14" />
              <path d="m13 6 6 6-6 6" />
            </svg>
          </a>
        </div>
        <p class="cta-disclaimer">
          这是教学与辅助决策原型 · AI 建议不能替代执业医师判断
        </p>
      </div>
    </div>
  </section>
</template>

<script setup>
const openRole = (role) => {
  window.dispatchEvent(new CustomEvent('landing:open-role', { detail: role }))
}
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

@media (max-width: 900px) {
  .cta { padding: 90px 0; }
  .cta-title { font-size: clamp(2rem, 5vw, 3.2rem); }
}
@media (max-width: 620px) {
  .cta {
    padding: 70px 0;
  }
  .cta-inner {
    padding: 50px 22px 44px;
    border-radius: 32px;
  }
  .cta-title {
    font-size: clamp(1.6rem, 6vw, 2.2rem);
  }
  .cta-sub {
    font-size: 0.92rem;
    margin-bottom: 26px;
  }
  .cta-actions {
    flex-direction: column;
    gap: 10px;
  }
  .cta-btn {
    width: 100%;
    justify-content: center;
    padding: 14px 24px;
    font-size: 0.92rem;
  }
  .cta-disclaimer {
    font-size: 0.75rem;
    margin-top: 22px;
  }
}
@media (max-width: 400px) {
  .cta-inner {
    padding: 40px 18px 36px;
    border-radius: 24px;
  }
  .cta-eyebrow {
    font-size: 0.7rem;
    margin-bottom: 12px;
  }
  .cta-title {
    font-size: 1.4rem;
  }
  .cta-btn {
    padding: 12px 18px;
    font-size: 0.85rem;
  }
}
</style>
