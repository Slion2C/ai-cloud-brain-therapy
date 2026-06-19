<template>
  <a href="#main" class="skip-link">跳到主要内容</a>
  <nav class="nav" :class="{ scrolled }" aria-label="主导航">
    <div class="wrap nav-inner">
      <a href="#hero" class="brand" aria-label="智慧云脑 首页">
        <span class="mark" aria-hidden="true">
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">
            <path d="M12 2v8" />
            <path d="M5 10c0 4 3 7 7 7s7-3 7-7" />
            <path d="M12 17v5" />
          </svg>
        </span>
        <span class="brand-name">智慧云脑</span>
      </a>

      <button
        class="hamburger"
        :class="{ open: mobileOpen }"
        :aria-expanded="mobileOpen"
        aria-label="切换导航菜单"
        @click="mobileOpen = !mobileOpen"
      >
        <span></span><span></span><span></span>
      </button>

      <ul class="nav-links" :class="{ open: mobileOpen }" @click="mobileOpen = false">
        <li><a href="#hero">产品</a></li>
        <li><a href="#journey">旅程</a></li>
        <li><a href="#capabilities">能力</a></li>
        <li><a href="#cta">关于</a></li>
      </ul>

      <div class="nav-ctas">
        <a href="http://localhost:5174" target="_blank" rel="noopener" class="cta-secondary">进入医生端</a>
        <a href="http://localhost:5173" target="_blank" rel="noopener" class="cta-primary">进入患者端</a>
      </div>
    </div>
  </nav>
</template>

<script setup>
import { ref, onMounted, onUnmounted } from 'vue'

const scrolled = ref(false)
const mobileOpen = ref(false)

const onScroll = () => {
  scrolled.value = window.scrollY > 40
}

onMounted(() => {
  window.addEventListener('scroll', onScroll, { passive: true })
  onScroll()
})

onUnmounted(() => {
  window.removeEventListener('scroll', onScroll)
})
</script>

<style scoped>
.nav {
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  z-index: 50;
  display: flex;
  align-items: center;
  padding: 22px 0;
  transition: all 0.5s var(--ease);
}

.nav.scrolled {
  top: 14px;
  left: 16px;
  right: 16px;
  padding: 14px 0;
  background: var(--bg-glass);
  backdrop-filter: blur(14px);
  -webkit-backdrop-filter: blur(14px);
  border: 1px solid var(--neutral-border);
  border-radius: 100px;
}

.nav-inner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
  width: 100%;
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  font-weight: 800;
  font-size: 1.05rem;
  letter-spacing: -0.02em;
  color: var(--on-dark-fg);
  transition: color 0.5s var(--ease);
}
.nav.scrolled .brand {
  color: var(--neutral-fg);
}

.brand .mark {
  width: 32px;
  height: 32px;
  border-radius: 10px;
  background: var(--smart-teal);
  display: grid;
  place-items: center;
  color: oklch(100% 0 0);
  transition: transform 0.4s var(--ease), box-shadow 0.4s var(--ease);
}
.brand:hover .mark {
  transform: scale(1.06);
  box-shadow: 0 0 20px oklch(54% 0.12 160 / 0.3);
}

.nav-links {
  list-style: none;
  display: flex;
  gap: 30px;
  font-size: 0.92rem;
  font-weight: 500;
  color: var(--on-dark-muted);
  transition: color 0.5s var(--ease);
}
.nav.scrolled .nav-links {
  color: var(--neutral-muted);
}

.nav-links a {
  padding: 6px 10px;
  border-radius: 8px;
  transition: all 0.3s var(--ease);
}

.nav-links a:hover {
  color: var(--on-dark-fg);
  background: oklch(97.5% 0.006 160 / 0.08);
}
.nav.scrolled .nav-links a:hover {
  color: var(--neutral-fg);
  background: var(--neutral-soft);
}

.nav-ctas {
  display: flex;
  gap: 10px;
  align-items: center;
}

.cta-primary,
.cta-secondary {
  padding: 10px 18px;
  border-radius: var(--radius-pill);
  font-size: 0.9rem;
  font-weight: 700;
  transition: all 0.4s var(--ease);
  white-space: nowrap;
}

.cta-primary {
  background: var(--smart-teal);
  color: oklch(100% 0 0);
}
.cta-primary:hover {
  background: var(--smart-teal-hover);
  transform: translateY(-2px);
  box-shadow: var(--shadow-teal);
}
.nav.scrolled .cta-primary {
  background: var(--smart-teal);
  color: oklch(100% 0 0);
}
.nav.scrolled .cta-primary:hover {
  background: var(--smart-teal-hover);
  box-shadow: var(--shadow-teal);
}

.cta-secondary {
  background: transparent;
  color: var(--on-dark-fg);
  border: 1px solid oklch(97.5% 0.006 160 / 0.3);
  transition: all 0.4s var(--ease);
}
.cta-secondary:hover {
  border-color: oklch(97.5% 0.006 160 / 0.6);
  background: oklch(97.5% 0.006 160 / 0.08);
}
.nav.scrolled .cta-secondary {
  color: var(--neutral-fg);
  border-color: var(--neutral-border);
}
.nav.scrolled .cta-secondary:hover {
  border-color: var(--neutral-muted);
  background: var(--neutral-soft);
}

/* 移动端 */
.hamburger {
  display: none;
  width: 36px;
  height: 36px;
  flex-direction: column;
  justify-content: center;
  align-items: center;
  gap: 5px;
  border-radius: 8px;
}
.hamburger span {
  display: block;
  width: 18px;
  height: 1.5px;
  background: var(--ink);
  transition: all 0.3s var(--ease);
}
.hamburger.open span:nth-child(1) { transform: translateY(6.5px) rotate(45deg); }
.hamburger.open span:nth-child(2) { opacity: 0; }
.hamburger.open span:nth-child(3) { transform: translateY(-6.5px) rotate(-45deg); }

@media (max-width: 768px) {
  .nav-links {
    position: fixed;
    top: 70px;
    left: 16px;
    right: 16px;
    flex-direction: column;
    gap: 0;
    padding: 12px;
    background: var(--neutral-surface);
    border: 1px solid var(--neutral-border);
    border-radius: var(--radius-md);
    box-shadow: var(--shadow-lg);
    transform: translateY(-20px);
    opacity: 0;
    pointer-events: none;
    transition: all 0.3s var(--ease);
  }
  .nav-links.open {
    transform: translateY(0);
    opacity: 1;
    pointer-events: auto;
  }
  .nav-links a {
    display: block;
    padding: 12px;
  }
  .hamburger {
    display: flex;
  }
  .cta-secondary {
    display: none;
  }
}

@media (max-width: 480px) {
  .cta-primary {
    padding: 8px 14px;
    font-size: 0.82rem;
  }
  .brand-name {
    display: none;
  }
}
</style>
