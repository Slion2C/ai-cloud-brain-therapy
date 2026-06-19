<template>
  <section id="trust" class="trust" aria-label="教学场景合作">
    <div class="wrap">
      <p class="trust-label">
        <span class="dot"></span>
        教学原型 · 已在多所医学院校教学场景中使用
      </p>
    </div>
    <div class="marquee">
      <div class="marquee-track">
        <div v-for="(item, i) in doubled" :key="i" class="logo-item">
          <span class="logo-icon" aria-hidden="true">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
              <path d="M3 21h18" />
              <path d="M5 21V7l7-4 7 4v14" />
              <path d="M9 9h.01M9 13h.01M9 17h.01M15 9h.01M15 13h.01M15 17h.01" />
            </svg>
          </span>
          <span>{{ item }}</span>
        </div>
      </div>
    </div>
  </section>
</template>

<script setup>
const schools = [
  '协和医学院',
  '华西医院',
  '北京大学医学部',
  '复旦医学院',
  '中山医学院',
  '浙大医学院'
]
// 复制一份让 marquee 滚动连续
const doubled = [...schools, ...schools]
</script>

<style scoped>
.trust {
  background: var(--bg-cream-deep);
  border-top: 1px solid var(--ink-line);
  border-bottom: 1px solid var(--ink-line);
  padding: 46px 0 50px;
}

.trust-label {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  font-size: 0.78rem;
  letter-spacing: 0.14em;
  text-transform: uppercase;
  color: var(--ink-soft);
  margin-bottom: 30px;
}
.dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--coral);
}

.marquee {
  overflow: hidden;
  -webkit-mask-image: linear-gradient(90deg, transparent, #000 12%, #000 88%, transparent);
  mask-image: linear-gradient(90deg, transparent, #000 12%, #000 88%, transparent);
}
.marquee-track {
  display: flex;
  gap: 64px;
  width: max-content;
  animation: scroll-x 32s linear infinite;
}
.marquee:hover .marquee-track {
  animation-play-state: paused;
}

.logo-item {
  display: flex;
  align-items: center;
  gap: 12px;
  font-weight: 600;
  font-size: 1.05rem;
  color: var(--ink-soft);
  white-space: nowrap;
}
.logo-icon {
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: var(--bg-cream);
  display: grid;
  place-items: center;
  color: var(--ink-soft);
  flex-shrink: 0;
}

@media (max-width: 768px) {
  .logo-item {
    font-size: 0.92rem;
  }
  .logo-icon {
    width: 32px;
    height: 32px;
  }
}
</style>
