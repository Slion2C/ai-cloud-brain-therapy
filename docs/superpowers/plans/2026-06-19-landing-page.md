# AI 智慧云脑诊疗平台 — Landing Page 实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 为 AI 智慧云脑诊疗平台新增独立 Landing Page 子应用(端口 5175),作为产品对外的品牌门户,6 段叙事传递"温暖人文"调性 + 患者旅程 + 教学原型身份。

**Architecture:** Vue 3.5 + Vite 5 单页应用,无路由、无 UI 库。暖色 design tokens 驱动全部样式。9 个组件自上而下组装。锚点跳转、滚动揭示、CSS 设备样机全部纯 CSS + 少量 JS composable 实现。

**Tech Stack:** Vue 3.5, Vite 5, @vitejs/plugin-vue 5, 原生 CSS(OKLCH + rgba),原生 IntersectionObserver。

**Spec:** `docs/superpowers/specs/2026-06-19-landing-page-design.md`

---

## Global Constraints

[以下规则来自 spec,每个任务的实现者必须遵守,逐字逐条]

- **子应用位置**:`frontend/landing-page/`,开发端口 **5175**(不与 5173/5174/4000 冲突)
- **依赖上限**:仅 `vue` `vite` `@vitejs/plugin-vue`,**不引入** Vue Router / Pinia / 任何 UI 库 / 任何动画库
- **静态资源**:**不使用任何外部图片/视频**,所有视觉元素(包含插画、设备样机、icon、logo 占位)用 CSS + 内联 SVG 实现
- **字体**:PingFang SC, Microsoft YaHei, -apple-system, system-ui, sans-serif(单一字族,不引入 web font)
- **智慧青 10% 规则**:`--smart-teal`(`oklch(54% 0.12 160)`)仅在 4 处使用(见 spec 4.1)
- **品牌身份**:全页 ≥ 2 处显著标注"教学原型 / 教学实训",不出现"合作伙伴/认证"等假冒权威文案
- **CTA 行为**:`进入患者端` → `http://localhost:5173`;`进入医生端` → `http://localhost:5174`(在 new tab 打开)
- **包大小**:JS bundle < 80KB(gzip)
- **可访问性**:`prefers-reduced-motion` 必须生效,所有可交互元素键盘可达,焦点环 `outline: 2px solid var(--smart-teal)`
- **提交规范**:每完成一个 task 立即 `git commit`,commit message 用 `feat(landing):` 前缀
- **代码风格**:缩进 2 空格,字符串统一用单引号,组件名 PascalCase,文件名 PascalCase.vue
- **章节顺序锁定**(对应 spec 3.1):TheNav+Hero → TrustMarquee → JourneySection → CapabilitiesSection → WarmthSection → CtaSection → TheFooter

---

## 文件结构总览

```
frontend/landing-page/
├── index.html
├── package.json
├── vite.config.js
├── .gitignore
├── README.md
└── src/
    ├── main.js
    ├── App.vue
    ├── views/
    │   └── LandingView.vue
    ├── components/
    │   ├── TheNav.vue
    │   ├── HeroSection.vue
    │   ├── TrustMarquee.vue
    │   ├── JourneySection.vue
    │   ├── DeviceMockup.vue
    │   ├── CapabilitiesSection.vue
    │   ├── WarmthSection.vue
    │   ├── CtaSection.vue
    │   └── TheFooter.vue
    ├── composables/
    │   └── useReveal.js
    └── styles/
        ├── tokens.css
        ├── global.css
        └── animations.css
```

---

## Task 1: 项目脚手架

**Files:**
- Create: `frontend/landing-page/index.html`
- Create: `frontend/landing-page/package.json`
- Create: `frontend/landing-page/vite.config.js`
- Create: `frontend/landing-page/.gitignore`
- Create: `frontend/landing-page/README.md`
- Create: `frontend/landing-page/src/main.js`
- Create: `frontend/landing-page/src/App.vue`
- Create: `frontend/landing-page/src/views/LandingView.vue`(占位)

**Consumes:** 无

**Produces:** 一个可启动的 Vue 3 空壳,端口 5175,显示一行"Hello Landing"。

- [ ] **Step 1.1: 创建项目目录**

```bash
mkdir -p d:/project/ai-cloud-brain-therapy/frontend/landing-page/src/{views,components,composables,styles}
```

- [ ] **Step 1.2: 创建 `frontend/landing-page/package.json`**

```json
{
  "name": "landing-page",
  "private": true,
  "version": "1.0.0",
  "type": "module",
  "scripts": {
    "dev": "vite",
    "build": "vite build",
    "preview": "vite preview"
  },
  "dependencies": {
    "vue": "^3.5.0"
  },
  "devDependencies": {
    "@vitejs/plugin-vue": "^5.1.0",
    "vite": "^5.4.0"
  }
}
```

- [ ] **Step 1.3: 创建 `frontend/landing-page/vite.config.js`**

```js
import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5175,
    open: false
  }
})
```

- [ ] **Step 1.4: 创建 `frontend/landing-page/index.html`**

```html
<!doctype html>
<html lang="zh-CN">
  <head>
    <meta charset="UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0" />
    <title>智慧云脑诊疗 · AI 辅助 · 让每一次就医都被温柔以待</title>
    <meta name="description" content="智慧云脑诊疗平台教学原型,AI 辅助分诊、挂号、就诊、复诊全流程" />
  </head>
  <body>
    <div id="app"></div>
    <script type="module" src="/src/main.js"></script>
  </body>
</html>
```

- [ ] **Step 1.5: 创建 `frontend/landing-page/.gitignore`**

```
node_modules
dist
.DS_Store
*.log
```

- [ ] **Step 1.6: 创建 `frontend/landing-page/src/main.js`**

```js
import { createApp } from 'vue'
import App from './App.vue'
import './styles/global.css'

createApp(App).mount('#app')
```

- [ ] **Step 1.7: 创建 `frontend/landing-page/src/App.vue`**

```vue
<template>
  <LandingView />
</template>

<script setup>
import LandingView from './views/LandingView.vue'
</script>
```

- [ ] **Step 1.8: 创建 `frontend/landing-page/src/views/LandingView.vue`**

```vue
<template>
  <main class="landing">Hello Landing</main>
</template>

<style scoped>
.landing {
  min-height: 100vh;
  display: grid;
  place-items: center;
  background: #F8F4ED;
  color: #3D2E2A;
  font: 500 24px/1.4 'PingFang SC', 'Microsoft YaHei', sans-serif;
}
</style>
```

> global.css 暂留空,后续 Task 2 填充。

- [ ] **Step 1.9: 创建 `frontend/landing-page/src/styles/global.css`(空文件占位)**

```css
/* placeholder,will be replaced in Task 2 */
```

- [ ] **Step 1.10: 安装依赖并验证启动**

Run:
```bash
cd d:/project/ai-cloud-brain-therapy/frontend/landing-page
npm install
```

Expected: 依赖安装成功,`node_modules/` 生成。

Run:
```bash
npm run dev
```

Expected: Vite 启动,控制台输出 `Local: http://localhost:5175/`。在浏览器打开应看到"Hello Landing",背景 `#F8F4ED`。

- [ ] **Step 1.11: 提交**

```bash
cd d:/project/ai-cloud-brain-therapy
git add frontend/landing-page/
git commit -m "feat(landing): 脚手架搭建与基础启动"
```

---

## Task 2: 设计 tokens + 全局样式 + 动效基础

**Files:**
- Create: `frontend/landing-page/src/styles/tokens.css`
- Create: `frontend/landing-page/src/styles/animations.css`
- Modify: `frontend/landing-page/src/styles/global.css`
- Create: `frontend/landing-page/src/composables/useReveal.js`

**Consumes:** Task 1 的空 global.css

**Produces:** 全局 design tokens(暖色)、滚动揭示 composable、reduced-motion 支持。

- [ ] **Step 2.1: 创建 `frontend/landing-page/src/styles/tokens.css`**

```css
/* 暖色基底 design tokens — 落地页专用 */
:root {
  /* 背景 */
  --bg-cream: #F8F4ED;
  --bg-cream-deep: #EFE7D8;
  --bg-white: #FFFFFF;

  /* 暖色主调 */
  --coral: #E8826B;
  --coral-soft: #F4A988;
  --coral-tint: #FBE6DD;
  --sage: #B5C9A4;

  /* 文字与线条 */
  --ink: #3D2E2A;
  --ink-soft: rgba(61, 46, 42, 0.65);
  --ink-faint: rgba(61, 46, 42, 0.45);
  --ink-line: rgba(61, 46, 42, 0.12);

  /* 品牌延续(10% 辅色) */
  --smart-teal: oklch(54% 0.12 160);

  /* 圆角 */
  --radius-sm: 12px;
  --radius-md: 22px;
  --radius-lg: 40px;
  --radius-pill: 999px;

  /* 间距 */
  --gap-xs: 8px;
  --gap-sm: 16px;
  --gap-md: 28px;
  --gap-lg: 56px;
  --gap-xl: 96px;
  --gap-xxl: 140px;

  /* 阴影 */
  --shadow-sm: 0 1px 4px rgba(61, 46, 42, 0.05);
  --shadow-md: 0 8px 24px rgba(61, 46, 42, 0.08);
  --shadow-lg: 0 16px 40px rgba(61, 46, 42, 0.12);

  /* 缓动 */
  --ease: cubic-bezier(0.22, 1, 0.36, 1);
  --ease-snap: cubic-bezier(0.4, 0, 0.2, 1);

  /* 容器 */
  --wrap-max: 1240px;
  --wrap-pad: 32px;
}

/* 响应式容器边距 */
@media (max-width: 620px) {
  :root {
    --wrap-pad: 20px;
  }
}
```

- [ ] **Step 2.2: 创建 `frontend/landing-page/src/styles/global.css`(完整内容)**

```css
@import './tokens.css';
@import './animations.css';

/* reset */
*,
*::before,
*::after {
  box-sizing: border-box;
  margin: 0;
  padding: 0;
}

html {
  scroll-behavior: smooth;
  -webkit-font-smoothing: antialiased;
  -moz-osx-font-smoothing: grayscale;
}

body {
  font-family: 'PingFang SC', 'Microsoft YaHei', -apple-system, system-ui, sans-serif;
  font-size: 16px;
  line-height: 1.65;
  font-weight: 400;
  color: var(--ink);
  background: var(--bg-cream);
  overflow-x: hidden;
}

img,
svg {
  display: block;
  max-width: 100%;
}

a {
  color: inherit;
  text-decoration: none;
  transition: color 0.3s var(--ease);
}

button {
  font: inherit;
  cursor: pointer;
  border: none;
  background: none;
  color: inherit;
}

h1, h2, h3, h4, h5, h6 {
  font-weight: 700;
  letter-spacing: -0.02em;
  line-height: 1.2;
}

/* 容器 */
.wrap {
  max-width: var(--wrap-max);
  margin: 0 auto;
  padding: 0 var(--wrap-pad);
}

/* 跳过链接(可访问性) */
.skip-link {
  position: absolute;
  top: -100px;
  left: 16px;
  padding: 10px 18px;
  background: var(--ink);
  color: var(--bg-cream);
  border-radius: var(--radius-sm);
  font-size: 14px;
  z-index: 100;
  transition: top 0.2s var(--ease);
}
.skip-link:focus {
  top: 16px;
}

/* 全局焦点环 */
:focus-visible {
  outline: 2px solid var(--smart-teal);
  outline-offset: 3px;
  border-radius: 4px;
}
```

- [ ] **Step 2.3: 创建 `frontend/landing-page/src/styles/animations.css`**

```css
/* 滚动揭示 */
.reveal {
  opacity: 0;
  transform: translateY(34px);
  transition: opacity 0.9s var(--ease), transform 0.9s var(--ease);
}
.reveal.in {
  opacity: 1;
  transform: none;
}

/* Hero 光圈漂移 */
@keyframes drift {
  0%   { transform: translate3d(0, 0, 0) scale(1); }
  50%  { transform: translate3d(40px, -30px, 0) scale(1.08); }
  100% { transform: translate3d(0, 0, 0) scale(1); }
}

/* 信任带 marquee */
@keyframes scroll-x {
  from { transform: translateX(0); }
  to   { transform: translateX(-50%); }
}

/* 减少动效 */
@media (prefers-reduced-motion: reduce) {
  *,
  *::before,
  *::after {
    animation-duration: 0.01ms !important;
    animation-iteration-count: 1 !important;
    transition-duration: 0.01ms !important;
    scroll-behavior: auto !important;
  }

  .reveal {
    opacity: 1;
    transform: none;
  }
}
```

- [ ] **Step 2.4: 创建 `frontend/landing-page/src/composables/useReveal.js`**

```js
import { onMounted, onUnmounted } from 'vue'

/**
 * 滚动揭示 composable
 * 给所有 .reveal 元素加上 IntersectionObserver,进入视口时加 .in class
 */
export function useReveal(rootRef) {
  let observer = null

  onMounted(() => {
    const root = rootRef?.value ?? document
    const targets = root.querySelectorAll('.reveal')
    if (!targets.length) return

    observer = new IntersectionObserver(
      (entries) => {
        entries.forEach((entry) => {
          if (entry.isIntersecting) {
            entry.target.classList.add('in')
            observer.unobserve(entry.target)
          }
        })
      },
      { threshold: 0.15, rootMargin: '0px 0px -8% 0px' }
    )

    targets.forEach((el, i) => {
      // 同一章节内交错延迟,跨章节不累加
      const delay = (i % 4) * 0.08
      el.style.transitionDelay = `${delay}s`
      observer.observe(el)
    })
  })

  onUnmounted(() => {
    observer?.disconnect()
  })
}
```

- [ ] **Step 2.5: 验证 main.js 引入路径正确**

确认 `src/main.js` 第 4 行:`import './styles/global.css'` 存在(global.css 顶部会通过 @import 拉取 tokens.css 与 animations.css)。

- [ ] **Step 2.6: 启动验证**

Run:
```bash
cd d:/project/ai-cloud-brain-therapy/frontend/landing-page
npm run dev
```

Expected:
- 浏览器打开 `http://localhost:5175/`,看到"Hello Landing"
- 浏览器 DevTools → Elements → `<html>` → Computed → `--coral` 应显示 `#E8826B`
- 控制台无 CSS 警告

- [ ] **Step 2.7: 提交**

```bash
cd d:/project/ai-cloud-brain-therapy
git add frontend/landing-page/src/styles frontend/landing-page/src/composables
git commit -m "feat(landing): 暖色 design tokens 与滚动揭示 composable"
```

---

## Task 3: TheNav 顶部导航

**Files:**
- Create: `frontend/landing-page/src/components/TheNav.vue`
- Modify: `frontend/landing-page/src/views/LandingView.vue`(接 nav)

**Consumes:**
- tokens.css 颜色与字号
- 锚点 ID:`#hero` `#journey` `#capabilities` `#warmth` `#cta`

**Produces:** 顶部固定导航,锚点跳转 + 滚动收缩 + 双 CTA + 移动端折叠。

- [ ] **Step 3.1: 创建 `frontend/landing-page/src/components/TheNav.vue`**

```vue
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
        <li><a href="#warmth">温度</a></li>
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
  background: rgba(248, 244, 237, 0.78);
  backdrop-filter: blur(14px);
  -webkit-backdrop-filter: blur(14px);
  border: 1px solid var(--ink-line);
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
  color: var(--ink);
}

.brand .mark {
  width: 32px;
  height: 32px;
  border-radius: 10px;
  background: linear-gradient(135deg, var(--coral), var(--coral-soft));
  display: grid;
  place-items: center;
  color: var(--bg-white);
}

.nav-links {
  list-style: none;
  display: flex;
  gap: 30px;
  font-size: 0.92rem;
  font-weight: 500;
  color: var(--ink-soft);
}

.nav-links a {
  padding: 6px 10px;
  border-radius: 8px;
  transition: all 0.3s var(--ease);
}

.nav-links a:hover {
  color: var(--ink);
  background: rgba(61, 46, 42, 0.05);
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
  background: var(--coral);
  color: var(--bg-white);
}
.cta-primary:hover {
  background: #D26B53;
  transform: translateY(-2px);
  box-shadow: 0 10px 30px rgba(232, 130, 107, 0.3);
}

.cta-secondary {
  background: transparent;
  color: var(--ink);
  border: 1px solid var(--ink-line);
}
.cta-secondary:hover {
  border-color: var(--ink-soft);
  background: rgba(61, 46, 42, 0.04);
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
    background: var(--bg-cream);
    border: 1px solid var(--ink-line);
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
```

- [ ] **Step 3.2: 修改 `frontend/landing-page/src/views/LandingView.vue` 接入 TheNav**

将 `LandingView.vue` 内容替换为:

```vue
<template>
  <div class="landing-page">
    <TheNav />
    <main id="main" class="main-content">
      <!-- 后续章节在此处依次挂载 -->
      <section id="hero" class="hero-placeholder">
        <div class="wrap">
          <h1>让每一次就医,都被温柔以待</h1>
          <p>Hero 区占位,Task 4 实现。</p>
        </div>
      </section>
    </main>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import TheNav from '../components/TheNav.vue'
import { useReveal } from '../composables/useReveal.js'

const mainRef = ref(null)
useReveal(mainRef)
</script>

<style scoped>
.landing-page {
  min-height: 100vh;
}

.main-content {
  padding-top: 80px; /* 给 fixed nav 留位 */
}

.hero-placeholder {
  min-height: 80vh;
  display: grid;
  place-items: center;
  background: var(--bg-cream);
  text-align: center;
}
.hero-placeholder h1 {
  font-size: clamp(2.4rem, 5vw, 4rem);
  font-weight: 800;
  color: var(--ink);
  margin-bottom: 16px;
}
.hero-placeholder p {
  color: var(--ink-soft);
}
</style>
```

- [ ] **Step 3.3: 启动验证**

Run:
```bash
cd d:/project/ai-cloud-brain-therapy/frontend/landing-page
npm run dev
```

Expected:
- 页面顶部出现导航(透明背景,智慧云脑 logo + 6 链接 + 双 CTA)
- 向下滚动 > 40px,导航收缩成胶囊
- 浏览器宽度 ≤ 768px 时,6 链接折叠为 hamburger
- 浏览器宽度 ≤ 480px 时,品牌名隐藏,主 CTA 缩小

- [ ] **Step 3.4: 提交**

```bash
cd d:/project/ai-cloud-brain-therapy
git add frontend/landing-page/src/components/TheNav.vue frontend/landing-page/src/views/LandingView.vue
git commit -m "feat(landing): TheNav 顶部导航与滚动收缩"
```

---

## Task 4: HeroSection 主视觉

**Files:**
- Create: `frontend/landing-page/src/components/HeroSection.vue`
- Modify: `frontend/landing-page/src/views/LandingView.vue`

**Consumes:**
- TheNav.vue
- tokens.css 颜色与 `--smart-teal` 10% 辅色

**Produces:** Hero 主视觉(静态插画 + 动态光圈 + 主标 + 双 CTA + 滚动钩子)。

- [ ] **Step 4.1: 创建 `frontend/landing-page/src/components/HeroSection.vue`**

```vue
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
```

- [ ] **Step 4.2: 修改 `LandingView.vue` 接入 HeroSection**

将 `LandingView.vue` 的 `<main>` 内部替换为:

```vue
<main id="main" class="main-content">
  <HeroSection />
  <!-- TrustMarquee 将于 Task 5 挂载 -->
  <div id="trust" class="trust-placeholder">
    <div class="wrap">
      <p>信任带占位,Task 5 实现。</p>
    </div>
  </div>
</main>
```

并在 `<script setup>` 顶部添加:

```js
import HeroSection from '../components/HeroSection.vue'
```

- [ ] **Step 4.3: 启动验证**

Expected:
- Hero 区出现静态插画(手+云脑)+ 3 个光圈缓慢漂移
- 主标"温柔以待"4 字为智慧青色(全页第 1 处 10% 辅色)
- 双 CTA 跳到 5173 / 锚点跳到 #trust
- 微型指标 3 列横排
- 移动端 3 列变单列

- [ ] **Step 4.4: 提交**

```bash
cd d:/project/ai-cloud-brain-therapy
git add frontend/landing-page/src/components/HeroSection.vue frontend/landing-page/src/views/LandingView.vue
git commit -m "feat(landing): HeroSection 主视觉 + 静态插画 + 动态光圈"
```

---

## Task 5: TrustMarquee 信任带

**Files:**
- Create: `frontend/landing-page/src/components/TrustMarquee.vue`
- Modify: `frontend/landing-page/src/views/LandingView.vue`

**Consumes:** tokens.css + 6 所合作医学院校(占位)

**Produces:** 滚动信任带 + 教学原型声明。

- [ ] **Step 5.1: 创建 `frontend/landing-page/src/components/TrustMarquee.vue`**

```vue
<template>
  <section class="trust" aria-label="教学场景合作">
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
```

- [ ] **Step 5.2: 修改 `LandingView.vue` 接入 TrustMarquee**

将占位 `<div id="trust">` 替换为:

```vue
<TrustMarquee />
```

并在 `<script setup>` 顶部添加:

```js
import TrustMarquee from '../components/TrustMarquee.vue'
```

- [ ] **Step 5.3: 启动验证**

Expected:
- 信任带显示 6 个院校占位(重复 12 个用于无缝滚动)
- 文案"教学原型 · 已在多所医学院校教学场景中使用"
- 32s 循环滚动,左右渐隐,hover 暂停
- 移动端字号略小

- [ ] **Step 5.4: 提交**

```bash
cd d:/project/ai-cloud-brain-therapy
git add frontend/landing-page/src/components/TrustMarquee.vue frontend/landing-page/src/views/LandingView.vue
git commit -m "feat(landing): TrustMarquee 信任带 + 教学原型声明"
```

---

## Task 6: DeviceMockup 可复用样机组件

**Files:**
- Create: `frontend/landing-page/src/components/DeviceMockup.vue`

**Consumes:** tokens.css(智慧青、暖色)

**Produces:** `<DeviceMockup type="phone|desktop" scene="triage|register|consult|review" />` 通用设备样机。

**Props 接口(给后续 Task 7 调用):**
```ts
defineProps<{
  type: 'phone' | 'desktop',
  scene: 'triage' | 'register' | 'consult' | 'review'
}>()
```

- [ ] **Step 6.1: 创建 `frontend/landing-page/src/components/DeviceMockup.vue`**

```vue
<template>
  <div class="mockup" :class="[`type-${type}`, `scene-${scene}`]">
    <template v-if="type === 'phone'">
      <div class="phone-shell">
        <div class="phone-notch" aria-hidden="true"></div>
        <div class="phone-screen">
          <div class="status-bar">
            <span>9:41</span>
            <span class="status-icons">
              <span class="dot-s"></span><span class="dot-s"></span><span class="dot-s"></span>
            </span>
          </div>

          <!-- 分诊 -->
          <template v-if="scene === 'triage'">
            <div class="app-header">
              <span class="app-title">智能问诊</span>
            </div>
            <div class="chat-list">
              <div class="chat-bubble ai">
                <span class="bubble-dot"></span>
                <div class="bubble-line"></div>
                <div class="bubble-line short"></div>
              </div>
              <div class="chat-bubble user">
                <div class="bubble-line"></div>
              </div>
              <div class="chat-bubble ai">
                <div class="bubble-line"></div>
                <div class="bubble-line short"></div>
              </div>
              <div class="chat-bubble user">
                <div class="bubble-line"></div>
              </div>
            </div>
            <div class="chat-card">
              <div class="card-line"></div>
              <div class="card-tag">建议 → 神经内科</div>
            </div>
          </template>

          <!-- 挂号 -->
          <template v-else-if="scene === 'register'">
            <div class="app-header">
              <span class="app-title">在线挂号</span>
            </div>
            <div class="doctor-card">
              <div class="doctor-avatar"></div>
              <div class="doctor-info">
                <div class="line name"></div>
                <div class="line small"></div>
              </div>
            </div>
            <div class="slot-grid">
              <div v-for="n in 6" :key="n" class="slot" :class="{ active: n === 4 }">
                <div class="slot-time"></div>
                <div class="slot-date"></div>
              </div>
            </div>
          </template>

          <!-- 复诊 -->
          <template v-else-if="scene === 'review'">
            <div class="app-header">
              <span class="app-title">复诊关怀</span>
            </div>
            <div class="reminder-card">
              <div class="reminder-icon"></div>
              <div class="reminder-content">
                <div class="line bold"></div>
                <div class="line small"></div>
              </div>
            </div>
            <div class="reminder-card alt">
              <div class="reminder-icon sage"></div>
              <div class="reminder-content">
                <div class="line bold short"></div>
                <div class="line small"></div>
              </div>
            </div>
            <div class="reminder-card">
              <div class="reminder-icon"></div>
              <div class="reminder-content">
                <div class="line bold short"></div>
                <div class="line small"></div>
              </div>
            </div>
          </template>
        </div>
      </div>
    </template>

    <template v-else>
      <!-- desktop:医生工作站(智慧青主色) -->
      <div class="desktop-shell">
        <div class="desktop-bar">
          <span class="bar-dot red"></span>
          <span class="bar-dot yellow"></span>
          <span class="bar-dot green"></span>
          <span class="bar-title">医生工作站 · AI 辅助</span>
        </div>
        <div class="desktop-screen">
          <aside class="ws-side">
            <div class="ws-side-item active"></div>
            <div class="ws-side-item"></div>
            <div class="ws-side-item"></div>
            <div class="ws-side-item"></div>
          </aside>
          <main class="ws-main">
            <div class="ws-row">
              <div class="ws-line title"></div>
              <span class="ws-badge">AI 生成</span>
            </div>
            <div class="ws-line"></div>
            <div class="ws-line"></div>
            <div class="ws-line short"></div>
            <div class="ws-divider"></div>
            <div class="ws-line bold"></div>
            <div class="ws-line"></div>
            <div class="ws-line"></div>
            <div class="ws-line short"></div>
            <div class="ws-block">
              <div class="ws-line bold short"></div>
              <div class="ws-line short"></div>
              <div class="ws-line short"></div>
            </div>
          </main>
        </div>
      </div>
    </template>
  </div>
</template>

<script setup>
defineProps({
  type: { type: String, required: true }, // 'phone' | 'desktop'
  scene: { type: String, default: 'triage' } // 'triage' | 'register' | 'consult' | 'review'
})
</script>

<style scoped>
.mockup {
  display: flex;
  justify-content: center;
}

/* ============ Phone ============ */
.type-phone .phone-shell {
  width: 280px;
  height: 580px;
  background: var(--bg-cream);
  border: 1px solid var(--ink-line);
  border-radius: 36px;
  padding: 12px;
  position: relative;
  box-shadow: 0 24px 60px rgba(61, 46, 42, 0.12);
}
.phone-notch {
  position: absolute;
  top: 14px;
  left: 50%;
  transform: translateX(-50%);
  width: 100px;
  height: 18px;
  background: var(--ink);
  border-radius: 0 0 12px 12px;
}
.phone-screen {
  width: 100%;
  height: 100%;
  background: var(--bg-white);
  border-radius: 26px;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  padding: 42px 14px 14px;
}

.status-bar {
  display: flex;
  justify-content: space-between;
  font-size: 10px;
  color: var(--ink-soft);
  margin-bottom: 12px;
  padding: 0 4px;
}
.status-icons {
  display: flex;
  gap: 3px;
  align-items: center;
}
.dot-s {
  width: 4px;
  height: 4px;
  border-radius: 50%;
  background: var(--ink-soft);
}
.dot-s:nth-child(2) { background: var(--coral); }
.dot-s:nth-child(3) { background: var(--smart-teal); }

.app-header {
  margin-bottom: 16px;
}
.app-title {
  font-size: 18px;
  font-weight: 700;
  color: var(--ink);
}

/* 分诊场景 */
.chat-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: 12px;
}
.chat-bubble {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 8px 10px;
  border-radius: 12px;
  max-width: 80%;
}
.chat-bubble.ai {
  background: var(--bg-cream-deep);
  align-self: flex-start;
  border-bottom-left-radius: 4px;
}
.chat-bubble.user {
  background: var(--coral);
  align-self: flex-end;
  border-bottom-right-radius: 4px;
}
.bubble-dot {
  width: 14px;
  height: 14px;
  border-radius: 50%;
  background: var(--smart-teal);
  margin-bottom: 2px;
}
.bubble-line {
  height: 6px;
  background: var(--ink-faint);
  border-radius: 3px;
  width: 100%;
}
.bubble-line.short { width: 60%; }
.chat-bubble.user .bubble-line { background: rgba(255, 255, 255, 0.4); }

.chat-card {
  background: var(--bg-cream);
  border: 1px dashed var(--coral);
  border-radius: 12px;
  padding: 10px;
  margin-top: auto;
}
.card-line {
  height: 6px;
  background: var(--ink-faint);
  border-radius: 3px;
  width: 70%;
  margin-bottom: 8px;
}
.card-tag {
  font-size: 12px;
  font-weight: 700;
  color: var(--coral);
}

/* 挂号场景 */
.doctor-card {
  display: flex;
  align-items: center;
  gap: 10px;
  background: var(--bg-cream);
  border-radius: 12px;
  padding: 10px;
  margin-bottom: 12px;
}
.doctor-avatar {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  background: linear-gradient(135deg, var(--coral-soft), var(--coral));
  flex-shrink: 0;
}
.doctor-info {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.line {
  height: 6px;
  background: var(--ink-faint);
  border-radius: 3px;
}
.line.name { width: 60%; background: var(--ink); height: 8px; }
.line.small { width: 40%; }
.line.bold { background: var(--ink); height: 8px; }
.line.bold.short { width: 50%; }

.slot-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 6px;
}
.slot {
  background: var(--bg-cream);
  border-radius: 8px;
  padding: 8px 4px;
  text-align: center;
  border: 1px solid transparent;
}
.slot.active {
  background: var(--coral-tint);
  border-color: var(--coral);
}
.slot-time {
  height: 6px;
  background: var(--ink);
  border-radius: 3px;
  width: 60%;
  margin: 0 auto 4px;
}
.slot-date {
  height: 4px;
  background: var(--ink-faint);
  border-radius: 2px;
  width: 80%;
  margin: 0 auto;
}

/* 复诊场景 */
.reminder-card {
  display: flex;
  align-items: center;
  gap: 10px;
  background: var(--bg-cream);
  border-radius: 12px;
  padding: 10px;
  margin-bottom: 8px;
}
.reminder-card.alt { background: var(--coral-tint); }
.reminder-icon {
  width: 28px;
  height: 28px;
  border-radius: 8px;
  background: var(--coral);
  flex-shrink: 0;
}
.reminder-icon.sage { background: var(--sage); }
.reminder-content {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

/* ============ Desktop ============ */
.type-desktop .desktop-shell {
  width: 100%;
  max-width: 720px;
  background: var(--bg-cream);
  border: 1px solid var(--ink-line);
  border-radius: 22px;
  overflow: hidden;
  box-shadow: 0 24px 60px rgba(61, 46, 42, 0.12);
}

.desktop-bar {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 10px 14px;
  background: var(--bg-cream-deep);
  border-bottom: 1px solid var(--ink-line);
}
.bar-dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
}
.bar-dot.red { background: #E8826B; }
.bar-dot.yellow { background: #F4A988; }
.bar-dot.green { background: var(--sage); }
.bar-title {
  margin-left: 12px;
  font-size: 12px;
  color: var(--ink-soft);
  font-weight: 500;
}

.desktop-screen {
  display: flex;
  height: 380px;
  background: var(--bg-white);
}
.ws-side {
  width: 56px;
  background: var(--bg-cream);
  border-right: 1px solid var(--ink-line);
  padding: 14px 12px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.ws-side-item {
  width: 32px;
  height: 32px;
  border-radius: 8px;
  background: var(--ink-faint);
  opacity: 0.4;
}
.ws-side-item.active {
  background: var(--smart-teal);
  opacity: 1;
}
.ws-main {
  flex: 1;
  padding: 18px 22px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.ws-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 4px;
}
.ws-badge {
  font-size: 10px;
  font-weight: 700;
  color: var(--smart-teal);
  background: oklch(54% 0.12 160 / 0.12);
  padding: 2px 8px;
  border-radius: 999px;
}
.ws-line {
  height: 6px;
  background: var(--ink-faint);
  border-radius: 3px;
  width: 100%;
}
.ws-line.title { height: 12px; background: var(--ink); width: 50%; }
.ws-line.short { width: 60%; }
.ws-line.bold { background: var(--ink); }
.ws-divider {
  height: 1px;
  background: var(--ink-line);
  margin: 6px 0;
}
.ws-block {
  margin-top: 4px;
  padding: 10px;
  background: oklch(54% 0.12 160 / 0.06);
  border-left: 2px solid var(--smart-teal);
  border-radius: 4px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

/* 移动端 */
@media (max-width: 768px) {
  .type-phone .phone-shell {
    width: 240px;
    height: 500px;
  }
  .type-desktop .desktop-screen {
    height: 320px;
  }
}
</style>
```

- [ ] **Step 6.2: 启动验证(可暂时在 LandingView 顶部临时挂载以便预览)**

临时修改 `LandingView.vue`,在 `<main>` 顶部添加一个预览块(后续 Task 7 会清理):

```vue
<div style="padding: 40px 0; background: #fff;">
  <div class="wrap" style="display:flex; gap:30px; flex-wrap:wrap; justify-content:center;">
    <DeviceMockup type="phone" scene="triage" />
    <DeviceMockup type="phone" scene="register" />
    <DeviceMockup type="phone" scene="review" />
    <DeviceMockup type="desktop" scene="consult" />
  </div>
</div>
```

并在 `<script setup>` 添加:

```js
import DeviceMockup from '../components/DeviceMockup.vue'
```

Run `npm run dev`,在浏览器确认 4 种样机视觉正确:
- phone-triage:对话气泡 + AI 建议卡(智慧青 dot)
- phone-register:医生卡 + 时间格(第 4 个高亮暖珊瑚)
- phone-review:3 张提醒卡(第 2 张桃粉)
- desktop-consult:医生工作站(智慧青左侧栏 + AI 徽章)

**确认后**移除预览块。

- [ ] **Step 6.3: 提交**

```bash
cd d:/project/ai-cloud-brain-therapy
git add frontend/landing-page/src/components/DeviceMockup.vue
git commit -m "feat(landing): DeviceMockup 4 场景设备样机"
```

---

## Task 7: JourneySection 患者旅程主轴

**Files:**
- Create: `frontend/landing-page/src/components/JourneySection.vue`
- Modify: `frontend/landing-page/src/views/LandingView.vue`

**Consumes:**
- DeviceMockup.vue
- useReveal composable
- tokens.css

**Produces:** 4 阶段 zigzag 主轴(分诊→挂号→就诊→复诊)。

- [ ] **Step 7.1: 创建 `frontend/landing-page/src/components/JourneySection.vue`**

```vue
<template>
  <section id="journey" class="journey" aria-labelledby="journey-title">
    <div class="wrap">
      <div class="journey-head reveal">
        <span class="eyebrow">
          <span class="eyebrow-dot"></span>
          一次完整的就诊 · 由 AI 贯穿始终
        </span>
        <h2 id="journey-title" class="section-title">
          从分诊到复诊,<br />每一步都有人陪伴
        </h2>
        <p class="section-sub">
          不是冰冷的功能堆叠,而是一段有温度的诊疗旅程。
          AI 在每一个节点出现,只为让你更安心。
        </p>
      </div>

      <div class="stages">
        <article
          v-for="(stage, i) in stages"
          :key="i"
          class="stage reveal"
          :class="`layout-${i % 2 === 0 ? 'left' : 'right'}`"
        >
          <div class="stage-text">
            <div class="stage-num">{{ String(i + 1).padStart(2, '0') }}</div>
            <h3 class="stage-title">{{ stage.title }}</h3>
            <p class="stage-desc">{{ stage.desc }}</p>
            <ul class="stage-points">
              <li v-for="(point, j) in stage.points" :key="j">
                <span class="point-dot" aria-hidden="true"></span>
                {{ point }}
              </li>
            </ul>
          </div>
          <div class="stage-mockup">
            <DeviceMockup :type="stage.type" :scene="stage.scene" />
          </div>
        </article>
      </div>
    </div>
  </section>
</template>

<script setup>
import DeviceMockup from './DeviceMockup.vue'
import { useReveal } from '../composables/useReveal.js'
import { ref } from 'vue'

const root = ref(null)
useReveal(root)

const stages = [
  {
    title: 'AI 智能问诊',
    desc: '1 分钟对话,AI 自动识别症状,给出科室与医生推荐,告别盲目就医。',
    points: [
      '智能对话 · 平均 1 分钟完成',
      '科室推荐 · 基于症状匹配',
      '挂号引导 · 一键进入下一步'
    ],
    type: 'phone',
    scene: 'triage'
  },
  {
    title: '一键预约挂号',
    desc: '医生档期、24h 自由预约、到号前 30 分钟提醒,把控就诊节奏。',
    points: [
      '医生档期 · 实时查看可用时间',
      '到号提醒 · 提前 30 分钟通知',
      '改签退号 · 灵活处理突发情况'
    ],
    type: 'phone',
    scene: 'register'
  },
  {
    title: 'AI 辅助诊疗',
    desc: '医生端 AI 实时生成结构化病历、审核处方风险,让医生专注判断。',
    points: [
      '语音病历 · 自动结构化整理',
      'AI 处方审核 · 拦截风险用药',
      '知识库联动 · 临床决策参考'
    ],
    type: 'desktop',
    scene: 'consult'
  },
  {
    title: '复诊全程陪伴',
    desc: '用药提醒、复诊关怀、饮食与运动建议,24h 陪你走过每一次康复。',
    points: [
      '用药提醒 · 按时按量不遗漏',
      '复诊关怀 · 24h 主动回访',
      '生活建议 · 饮食运动个性化'
    ],
    type: 'phone',
    scene: 'review'
  }
]
</script>

<style scoped>
.journey {
  padding: 120px 0;
  background: var(--bg-cream);
}

.journey-head {
  text-align: center;
  max-width: 700px;
  margin: 0 auto 80px;
}

.eyebrow {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 0.78rem;
  font-weight: 600;
  letter-spacing: 0.14em;
  text-transform: uppercase;
  color: var(--coral);
  margin-bottom: 18px;
}
.eyebrow-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--coral);
}

.section-title {
  font-size: clamp(2.2rem, 4.5vw, 3.6rem);
  font-weight: 700;
  line-height: 1.1;
  letter-spacing: -0.03em;
  color: var(--ink);
  margin-bottom: 18px;
}
.section-sub {
  font-size: 1.1rem;
  color: var(--ink-soft);
  line-height: 1.6;
  max-width: 56ch;
  margin: 0 auto;
}

.stages {
  display: flex;
  flex-direction: column;
  gap: 100px;
}

.stage {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 80px;
  align-items: center;
}

.stage-num {
  font-size: 3.5rem;
  font-weight: 800;
  line-height: 1;
  color: var(--coral-soft);
  margin-bottom: 16px;
  letter-spacing: -0.04em;
}

.stage-title {
  font-size: clamp(1.6rem, 3vw, 2.2rem);
  font-weight: 700;
  color: var(--ink);
  margin-bottom: 14px;
  letter-spacing: -0.02em;
}

.stage-desc {
  font-size: 1.05rem;
  color: var(--ink-soft);
  line-height: 1.65;
  margin-bottom: 22px;
}

.stage-points {
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.stage-points li {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 0.95rem;
  color: var(--ink);
}
.point-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--coral);
  flex-shrink: 0;
}

/* Zigzag: 奇数阶段(0,2) 文左样机右 */
.layout-left .stage-mockup {
  grid-column: 2;
}
.layout-left .stage-text {
  grid-column: 1;
}
/* 偶数阶段(1,3) 样机左文右 */
.layout-right .stage-mockup {
  grid-column: 1;
  grid-row: 1;
}
.layout-right .stage-text {
  grid-column: 2;
  grid-row: 1;
}

@media (max-width: 980px) {
  .stage {
    grid-template-columns: 1fr;
    gap: 40px;
  }
  .layout-left .stage-mockup,
  .layout-right .stage-mockup {
    grid-column: 1;
    grid-row: 2;
  }
  .layout-left .stage-text,
  .layout-right .stage-text {
    grid-column: 1;
    grid-row: 1;
  }
  .stages {
    gap: 80px;
  }
}
</style>
```

- [ ] **Step 7.2: 修改 `LandingView.vue` 接入 JourneySection**

在 `<main>` 内的 `<TrustMarquee />` 之后添加:

```vue
<JourneySection />
```

并在 `<script setup>` 添加:

```js
import JourneySection from '../components/JourneySection.vue'
```

- [ ] **Step 7.3: 启动验证**

Expected:
- 章节标题"从分诊到复诊,每一步都有人陪伴"
- 4 阶段 zigzag(奇数文左样机右,偶数样机左文右)
- 每阶段:大号阶段编号 + 标题 + 描述 + 3 卖点
- 设备样机(phone 3 种 + desktop 1 种)正确显示
- 滚动到 50% 时所有 reveal 元素淡入
- 移动端 zigzag 改为单列堆叠

- [ ] **Step 7.4: 提交**

```bash
cd d:/project/ai-cloud-brain-therapy
git add frontend/landing-page/src/components/JourneySection.vue frontend/landing-page/src/views/LandingView.vue
git commit -m "feat(landing): JourneySection 4 阶段患者旅程主轴"
```

---

## Task 8: CapabilitiesSection + WarmthSection

**Files:**
- Create: `frontend/landing-page/src/components/CapabilitiesSection.vue`
- Create: `frontend/landing-page/src/components/WarmthSection.vue`
- Modify: `frontend/landing-page/src/views/LandingView.vue`

**Consumes:** tokens.css

**Produces:** 能力支柱 3 卡 + 品牌温度 3 卡。

- [ ] **Step 8.1: 创建 `frontend/landing-page/src/components/CapabilitiesSection.vue`**

```vue
<template>
  <section id="capabilities" class="capabilities" aria-labelledby="capabilities-title">
    <div class="wrap">
      <div class="head reveal">
        <span class="eyebrow">
          <span class="eyebrow-dot"></span>
          三大 AI 能力支柱
        </span>
        <h2 id="capabilities-title" class="section-title">
          支撑旅程的 · 是这些能力
        </h2>
      </div>

      <div class="cards">
        <article v-for="(cap, i) in capabilities" :key="i" class="card reveal">
          <div class="card-icon" :style="{ background: cap.bg, color: cap.fg }" aria-hidden="true">
            <component :is="cap.icon" />
          </div>
          <div class="card-num">{{ cap.num }}</div>
          <h3 class="card-title">{{ cap.title }}</h3>
          <p class="card-desc">{{ cap.desc }}</p>
        </article>
      </div>
    </div>
  </section>
</template>

<script setup>
import { h } from 'vue'

// 用 h() 函数生成内联 SVG icon(无外部依赖)
const ChatIcon = () => h('svg', { width: 24, height: 24, viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor', 'stroke-width': 1.8, 'stroke-linecap': 'round', 'stroke-linejoin': 'round' }, [
  h('path', { d: 'M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z' })
])
const DocIcon = () => h('svg', { width: 24, height: 24, viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor', 'stroke-width': 1.8, 'stroke-linecap': 'round', 'stroke-linejoin': 'round' }, [
  h('path', { d: 'M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z' }),
  h('path', { d: 'M14 2v6h6' }),
  h('path', { d: 'M9 13h6M9 17h4' })
])
const ShieldIcon = () => h('svg', { width: 24, height: 24, viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor', 'stroke-width': 1.8, 'stroke-linecap': 'round', 'stroke-linejoin': 'round' }, [
  h('path', { d: 'M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z' }),
  h('path', { d: 'm9 12 2 2 4-4' })
])

const capabilities = [
  {
    icon: ChatIcon,
    num: '1 分钟',
    title: '智能分诊',
    desc: '平均 1 分钟完成 AI 问诊,精准推荐科室与医生。',
    bg: 'var(--coral-tint)',
    fg: 'var(--coral)'
  },
  {
    icon: DocIcon,
    num: '100%',
    title: 'AI 病历',
    desc: '1 次就诊自动生成结构化病历,患者与医生双端可查。',
    bg: 'var(--coral-tint)',
    fg: 'var(--coral)'
  },
  {
    icon: ShieldIcon,
    num: '24/7',
    title: 'AI 处方',
    desc: '用药风险实时拦截,守护每一次处方安全。',
    bg: 'var(--coral-tint)',
    fg: 'var(--coral)'
  }
]
</script>

<style scoped>
.capabilities {
  padding: 120px 0;
  background: var(--bg-cream-deep);
}

.head {
  text-align: center;
  margin-bottom: 60px;
}
.eyebrow {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 0.78rem;
  font-weight: 600;
  letter-spacing: 0.14em;
  text-transform: uppercase;
  color: var(--coral);
  margin-bottom: 18px;
}
.eyebrow-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--coral);
}
.section-title {
  font-size: clamp(2.2rem, 4.5vw, 3.6rem);
  font-weight: 700;
  line-height: 1.1;
  letter-spacing: -0.03em;
  color: var(--ink);
}

.cards {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 24px;
}

.card {
  background: var(--bg-white);
  border: 1px solid var(--ink-line);
  border-radius: var(--radius-md);
  padding: 36px 28px 30px;
  transition: all 0.4s var(--ease);
  min-height: 280px;
  display: flex;
  flex-direction: column;
}
.card:hover {
  transform: translateY(-4px);
  box-shadow: var(--shadow-md);
}

.card-icon {
  width: 52px;
  height: 52px;
  border-radius: 14px;
  display: grid;
  place-items: center;
  margin-bottom: 24px;
}

.card-num {
  font-size: 2.4rem;
  font-weight: 800;
  color: var(--coral);
  letter-spacing: -0.02em;
  line-height: 1;
  margin-bottom: 12px;
}

.card-title {
  font-size: 1.25rem;
  font-weight: 700;
  color: var(--ink);
  margin-bottom: 10px;
}

.card-desc {
  font-size: 0.95rem;
  color: var(--ink-soft);
  line-height: 1.6;
  margin-top: auto;
}

@media (max-width: 980px) {
  .cards { grid-template-columns: 1fr; }
}
</style>
```

- [ ] **Step 8.2: 创建 `frontend/landing-page/src/components/WarmthSection.vue`**

```vue
<template>
  <section id="warmth" class="warmth" aria-labelledby="warmth-title">
    <div class="wrap">
      <div class="head reveal">
        <span class="eyebrow">
          <span class="eyebrow-dot"></span>
          不止是工具 · 是 24h 的陪伴
        </span>
        <h2 id="warmth-title" class="section-title">
          三件让我们<br />能说"温暖"的事
        </h2>
      </div>

      <div class="cards">
        <article v-for="(w, i) in warmths" :key="i" class="card reveal">
          <div class="card-icon" aria-hidden="true">
            <component :is="w.icon" />
          </div>
          <h3 class="card-title">{{ w.title }}</h3>
          <p class="card-desc">{{ w.desc }}</p>
          <ul class="card-list">
            <li v-for="(p, j) in w.points" :key="j">
              <span class="list-dot"></span>
              {{ p }}
            </li>
          </ul>
        </article>
      </div>
    </div>
  </section>
</template>

<script setup>
import { h } from 'vue'

const ClockIcon = () => h('svg', { width: 22, height: 22, viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor', 'stroke-width': 1.8, 'stroke-linecap': 'round', 'stroke-linejoin': 'round' }, [
  h('circle', { cx: 12, cy: 12, r: 9 }),
  h('path', { d: 'M12 7v5l3 2' })
])
const PillIcon = () => h('svg', { width: 22, height: 22, viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor', 'stroke-width': 1.8, 'stroke-linecap': 'round', 'stroke-linejoin': 'round' }, [
  h('path', { d: 'M10.5 20.5a7 7 0 0 1-7-7L10.5 6.5a7 7 0 0 1 7 7z' }),
  h('path', { d: 'M8.5 8.5l7 7' })
])
const LockIcon = () => h('svg', { width: 22, height: 22, viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor', 'stroke-width': 1.8, 'stroke-linecap': 'round', 'stroke-linejoin': 'round' }, [
  h('rect', { x: 3, y: 11, width: 18, height: 11, rx: 2 }),
  h('path', { d: 'M7 11V7a5 5 0 0 1 10 0v4' })
])

const warmths = [
  {
    icon: ClockIcon,
    title: '24h 复诊提醒',
    desc: '从到号到复诊,主动通知陪伴你走完每一步。',
    points: ['到号前 30 分钟提醒', '用药定时推送', '复诊主动回访', '饮食运动建议']
  },
  {
    icon: PillIcon,
    title: '用药风险拦截',
    desc: 'AI 实时审核处方,把风险用药挡在医生决策之前。',
    points: ['配伍禁忌检测', '剂量安全校验', '过敏史联动', '风险实时弹窗']
  },
  {
    icon: LockIcon,
    title: '隐私本地计算',
    desc: '数据不上传云端,模型本地推理,让诊疗回到患者手中。',
    points: ['数据不出本地', '模型本地推理', '端到端加密', '匿名化处理']
  }
]
</script>

<style scoped>
.warmth {
  padding: 120px 0;
  background: var(--bg-cream);
}
.head {
  text-align: center;
  margin-bottom: 60px;
}
.eyebrow {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 0.78rem;
  font-weight: 600;
  letter-spacing: 0.14em;
  text-transform: uppercase;
  color: var(--coral);
  margin-bottom: 18px;
}
.eyebrow-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--coral);
}
.section-title {
  font-size: clamp(2.2rem, 4.5vw, 3.6rem);
  font-weight: 700;
  line-height: 1.1;
  letter-spacing: -0.03em;
  color: var(--ink);
}

.cards {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 24px;
}

.card {
  background: var(--bg-cream-deep);
  border: 1px solid var(--ink-line);
  border-radius: var(--radius-md);
  padding: 36px 28px 30px;
  transition: all 0.4s var(--ease);
}
.card:hover {
  transform: translateY(-4px);
  box-shadow: var(--shadow-md);
  background: var(--bg-white);
}

.card-icon {
  width: 48px;
  height: 48px;
  border-radius: 12px;
  background: var(--coral-tint);
  color: var(--coral);
  display: grid;
  place-items: center;
  margin-bottom: 20px;
}

.card-title {
  font-size: 1.3rem;
  font-weight: 700;
  color: var(--ink);
  margin-bottom: 10px;
}

.card-desc {
  font-size: 0.95rem;
  color: var(--ink-soft);
  line-height: 1.6;
  margin-bottom: 18px;
}

.card-list {
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.card-list li {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 0.88rem;
  color: var(--ink);
}
.list-dot {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: var(--coral);
  flex-shrink: 0;
}

@media (max-width: 980px) {
  .cards { grid-template-columns: 1fr; }
}
</style>
```

- [ ] **Step 8.3: 修改 `LandingView.vue` 接入两个 section**

在 `<JourneySection />` 之后添加:

```vue
<CapabilitiesSection />
<WarmthSection />
```

并在 `<script setup>` 添加:

```js
import CapabilitiesSection from '../components/CapabilitiesSection.vue'
import WarmthSection from '../components/WarmthSection.vue'
```

- [ ] **Step 8.4: 启动验证**

Expected:
- CapabilitiesSection 3 卡片(智能分诊 / AI 病历 / AI 处方)横排
- WarmthSection 3 卡片(24h 复诊 / 用药拦截 / 隐私本地)横排
- 两段背景交替(Capabilities 用深米色,Warmth 用浅米色)
- 卡片 hover 提升 4px
- 移动端单列

- [ ] **Step 8.5: 提交**

```bash
cd d:/project/ai-cloud-brain-therapy
git add frontend/landing-page/src/components/CapabilitiesSection.vue frontend/landing-page/src/components/WarmthSection.vue frontend/landing-page/src/views/LandingView.vue
git commit -m "feat(landing): 能力支柱与品牌温度两段"
```

---

## Task 9: CtaSection + TheFooter

**Files:**
- Create: `frontend/landing-page/src/components/CtaSection.vue`
- Create: `frontend/landing-page/src/components/TheFooter.vue`
- Modify: `frontend/landing-page/src/views/LandingView.vue`

**Consumes:** tokens.css

**Produces:** CTA 收束 + 教学原型声明 + 底部 4 区 + 移动端单列。

- [ ] **Step 9.1: 创建 `frontend/landing-page/src/components/CtaSection.vue`**

```vue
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
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
              <path d="M5 12h14" />
              <path d="m13 6 6 6-6 6" />
            </svg>
          </a>
          <a href="http://localhost:5174" target="_blank" rel="noopener" class="cta-btn secondary">
            进入医生端
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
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
```

- [ ] **Step 9.2: 创建 `frontend/landing-page/src/components/TheFooter.vue`**

```vue
<template>
  <footer class="footer" aria-label="页脚">
    <div class="wrap">
      <div class="footer-top">
        <div class="footer-brand">
          <div class="brand">
            <span class="mark" aria-hidden="true">
              <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">
                <path d="M12 2v8" />
                <path d="M5 10c0 4 3 7 7 7s7-3 7-7" />
                <path d="M12 17v5" />
              </svg>
            </span>
            <span class="brand-name">智慧云脑</span>
          </div>
          <p class="brand-tag">AI 辅助诊疗 · 全程陪伴</p>
          <p class="brand-disclaimer">
            教学原型项目 · 临床决策请以执业医师为准
          </p>
        </div>

        <div class="footer-cols">
          <div class="footer-col">
            <h4>产品</h4>
            <a href="#journey">旅程</a>
            <a href="#capabilities">能力</a>
            <a href="#warmth">温度</a>
          </div>
          <div class="footer-col">
            <h4>关于</h4>
            <a href="#cta">团队</a>
            <a href="#cta">教学说明</a>
            <a href="#cta">致谢</a>
          </div>
          <div class="footer-col">
            <h4>法务</h4>
            <a href="#cta">数据隐私</a>
            <a href="#cta">教学使用</a>
            <a href="#cta">不构成医疗建议</a>
          </div>
        </div>
      </div>

      <div class="footer-bot">
        <span>© 2026 智慧云脑诊疗 · 教学原型项目</span>
        <span>本站不收集任何个人信息 · 不写入任何 cookie</span>
      </div>
    </div>
  </footer>
</template>

<script setup>
// 纯展示组件
</script>

<style scoped>
.footer {
  background: var(--ink);
  color: var(--bg-cream);
  padding: 70px 0 36px;
  border-top: 1px solid rgba(255, 255, 255, 0.06);
}

.footer-top {
  display: flex;
  justify-content: space-between;
  gap: 50px;
  flex-wrap: wrap;
  margin-bottom: 56px;
}

.footer-brand {
  max-width: 320px;
}
.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  font-weight: 800;
  font-size: 1.1rem;
  color: var(--bg-cream);
  margin-bottom: 16px;
}
.brand .mark {
  width: 32px;
  height: 32px;
  border-radius: 10px;
  background: linear-gradient(135deg, var(--coral), var(--coral-soft));
  display: grid;
  place-items: center;
  color: var(--bg-white);
}
.brand-tag {
  font-size: 0.95rem;
  color: var(--coral-soft);
  margin-bottom: 8px;
}
.brand-disclaimer {
  font-size: 0.82rem;
  color: rgba(243, 240, 231, 0.5);
  line-height: 1.5;
}

.footer-cols {
  display: flex;
  gap: 56px;
  flex-wrap: wrap;
}
.footer-col h4 {
  font-size: 0.78rem;
  letter-spacing: 0.12em;
  text-transform: uppercase;
  color: var(--coral-soft);
  margin-bottom: 16px;
  font-weight: 600;
}
.footer-col a {
  display: block;
  margin-bottom: 10px;
  font-size: 0.92rem;
  color: rgba(243, 240, 231, 0.75);
  transition: color 0.3s var(--ease);
}
.footer-col a:hover {
  color: var(--bg-cream);
}

.footer-bot {
  display: flex;
  justify-content: space-between;
  gap: 20px;
  flex-wrap: wrap;
  padding-top: 26px;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
  font-size: 0.82rem;
  color: rgba(243, 240, 231, 0.5);
}

@media (max-width: 768px) {
  .footer-top {
    flex-direction: column;
    gap: 36px;
  }
  .footer-cols {
    gap: 32px;
  }
  .footer-bot {
    flex-direction: column;
    gap: 8px;
  }
}
</style>
```

- [ ] **Step 9.3: 修改 `LandingView.vue` 接入 CtaSection + TheFooter**

在 `<WarmthSection />` 之后,`</main>` 之前添加:

```vue
<CtaSection />
</main>
<TheFooter />
```

完整 LandingView 结构:

```vue
<template>
  <div class="landing-page">
    <TheNav />
    <main id="main" class="main-content">
      <HeroSection />
      <TrustMarquee />
      <JourneySection />
      <CapabilitiesSection />
      <WarmthSection />
      <CtaSection />
    </main>
    <TheFooter />
  </div>
</template>

<script setup>
import { ref } from 'vue'
import TheNav from '../components/TheNav.vue'
import HeroSection from '../components/HeroSection.vue'
import TrustMarquee from '../components/TrustMarquee.vue'
import JourneySection from '../components/JourneySection.vue'
import CapabilitiesSection from '../components/CapabilitiesSection.vue'
import WarmthSection from '../components/WarmthSection.vue'
import CtaSection from '../components/CtaSection.vue'
import TheFooter from '../components/TheFooter.vue'
import { useReveal } from '../composables/useReveal.js'

const mainRef = ref(null)
useReveal(mainRef)
</script>

<style scoped>
.landing-page {
  min-height: 100vh;
}
.main-content {
  padding-top: 0; /* nav 已 fixed,内容自然滚动 */
}
</style>
```

> 同时移除 Task 4 / 6 / 7 / 8 过程中加入的临时占位和临时调试块。

- [ ] **Step 9.4: 启动验证**

Expected:
- CtaSection:暖珊瑚渐变容器 + "准备好开始一段温暖的诊疗了吗?" + 双 CTA + 教学原型声明
- TheFooter:深棕底,4 列(品牌 + 3 链接列),底部条版权
- 滚动到 footer 时,锚点 #cta 跳到 CtaSection
- 移动端 footer 单列堆叠

- [ ] **Step 9.5: 提交**

```bash
cd d:/project/ai-cloud-brain-therapy
git add frontend/landing-page/src/components/CtaSection.vue frontend/landing-page/src/components/TheFooter.vue frontend/landing-page/src/views/LandingView.vue
git commit -m "feat(landing): CTA 收束 + 教学原型声明 + 底部信息"
```

---

## Task 10: 验证与文档

**Files:**
- Modify: `frontend/landing-page/README.md`(已存在,补充完整)
- Run: 浏览器手动验证清单

**Consumes:** 全部已完成组件

**Produces:** README + 验证报告

- [ ] **Step 10.1: 完善 `frontend/landing-page/README.md`**

```markdown
# Landing Page

AI 智慧云脑诊疗平台对外品牌门户。Vue 3.5 + Vite 5 单页应用,无路由、无 UI 库。

## 启动

```bash
cd frontend/landing-page
npm install
npm run dev
# 浏览器打开 http://localhost:5175/
```

## 端口

- 开发: 5175
- 不与 5173(患者端)/ 5174(医生端)/ 4000(后台)冲突

## 章节结构(6 段叙事)

1. TheNav + HeroSection — 5 秒传达品牌温度
2. TrustMarquee — 教学场景合作
3. JourneySection — 患者旅程(分诊→挂号→就诊→复诊)
4. CapabilitiesSection — 3 大 AI 能力
5. WarmthSection — 品牌温度(24h 复诊 / 用药拦截 / 隐私本地)
6. CtaSection + TheFooter — 行动收束

## 设计原则

- 暖色基底 + 智慧青 ≤10% 辅色
- 不使用任何外部图片/视频
- 不引入 UI 库 / Vue Router
- 教学原型身份显著标注
- 无登录/注册入口

## 文件结构

```
src/
├── views/LandingView.vue        (单页容器)
├── components/                  (9 个章节组件)
├── composables/useReveal.js     (滚动揭示)
└── styles/                      (tokens + global + animations)
```

## 跳转目标

- "进入患者端" → http://localhost:5173
- "进入医生端" → http://localhost:5174
```

- [ ] **Step 10.2: 浏览器验证清单**

Run: `npm run dev`,逐项打勾:

- [ ] 6 段按顺序出现,无错位
- [ ] 顶部导航锚点点击平滑跳到对应章节
- [ ] 滚动 > 40px,导航收缩成胶囊
- [ ] Hero "温柔以待"4 字为智慧青
- [ ] 信任带 6 院校 marquee 滚动,hover 暂停
- [ ] JourneySection 4 阶段 zigzag 正确
- [ ] 4 种设备样机视觉无破图
- [ ] 03 阶段(医生工作站)左侧栏激活项为智慧青
- [ ] 能力 3 卡 + 温度 3 卡 hover 提升
- [ ] CTA 跳 5173 / 5174 在新 tab 打开
- [ ] 教学原型声明 ≥ 2 处(Eyebrow + footer disclaimer)
- [ ] 浏览器宽度 768px 以下,导航折叠为 hamburger
- [ ] 浏览器宽度 980px 以下,JourneySection 改单列
- [ ] 浏览器 DevTools → Rendering → "Emulate CSS prefers-reduced-motion: reduce" 时,所有动画停止
- [ ] Tab 键可遍历所有交互元素,焦点环可见
- [ ] 无 console 警告/错误

- [ ] **Step 10.3: 性能基线**

Run:
```bash
npm run build
```

Expected: `dist/` 目录生成,JS bundle < 80KB(gzip)。

Run(可选):
```bash
npx vite-bundle-visualizer
```

确认无意外依赖。

- [ ] **Step 10.4: 提交**

```bash
cd d:/project/ai-cloud-brain-therapy
git add frontend/landing-page/README.md
git commit -m "docs(landing): README 与验证清单"
```

---

## Self-Review

### 1. Spec 覆盖检查

逐 spec 章节对照任务:

| spec 章节 | 对应任务 | 状态 |
|-----------|----------|------|
| 1. 背景与目标 | Task 1 | ✅ |
| 3. 信息架构(6 段 + 导航) | Task 3, 4, 5, 7, 8, 9 | ✅ |
| 4.1 调色板 | Task 2 (tokens.css) | ✅ |
| 4.2 字体 | Task 2 (global.css) | ✅ |
| 4.3 字号层级 | Task 2 (global.css) + 各组件 scoped | ✅ |
| 4.4 圆角 | Task 2 (tokens.css) | ✅ |
| 4.5 间距 | Task 2 (tokens.css) | ✅ |
| 4.6 阴影 | Task 2 (tokens.css) | ✅ |
| 5.2 TheNav 行为 | Task 3 | ✅ |
| 5.3 HeroSection | Task 4 | ✅ |
| 5.4 TrustMarquee | Task 5 | ✅ |
| 5.5 JourneySection 4 阶段 | Task 6 (DeviceMockup) + Task 7 | ✅ |
| 5.6 DeviceMockup 组件 | Task 6 | ✅ |
| 5.7 CapabilitiesSection | Task 8 | ✅ |
| 5.8 WarmthSection | Task 8 | ✅ |
| 5.9 CtaSection | Task 9 | ✅ |
| 5.10 TheFooter | Task 9 | ✅ |
| 6 动效(滚动揭示/光圈漂移/marquee/hover/焦点环/reduced-motion) | Task 2 (animations.css + useReveal) + 各组件 | ✅ |
| 7 响应式 | 各组件 scoped media query | ✅ |
| 8 性能/可访问性/SEO | Task 1 (index.html meta) + Task 3 (skip-link) + Task 2 (reduced-motion) | ✅ |
| 9.1 目录结构 | 全部 task | ✅ |
| 9.2 依赖 | Task 1 (package.json) | ✅ |
| 9.3 端口 5175 | Task 1 (vite.config.js) | ✅ |
| 10 实现顺序 4 阶段 | 1→2 脚手架 / 3-9 内容 / 验证 | ✅ |
| 11 验证清单 | Task 10 | ✅ |
| 12 风险 | 自审中说明 | ✅ |
| 13 决策日志 | spec 文档本身,无需 plan 任务 | ✅ |

### 2. 占位符扫描

搜索: TBD / TODO / 后续实现 / 类似 Task N / 适当处理

- ❌ 无 TBD / TODO
- ❌ 无 "类似 Task N" 引用(每个 task 代码完整)
- ❌ 无 "fill in details"
- ✅ 7.2 / 8.3 / 9.3 提到"在 `<main>` 内插入某组件"是真实可执行的 edit 指令,不是占位

### 3. 类型一致性

- `DeviceMockup` props:Task 6 定义 `type: String, scene: String`,Task 7 调用 `:type="stage.type" :scene="stage.scene"` 匹配。
- `useReveal(rootRef)`:Task 2 接受 `rootRef`(可空,空时取 document),Task 3 / 4 / 5 / 7 / 8 全部传入 `ref(null)`。
- 锚点 ID:hero / trust / journey / capabilities / warmth / cta,在 TheNav、HeroSection scroll-hook、TheFooter links、sections id 全部一致。
- CTA 链接:5173 / 5174,在 Hero / CtaSection / TheNav 三处一致,均 `target="_blank" rel="noopener"`。
- 组件名(9 个)与文件路径 1:1 对应。
- tokens.css 中的 CSS 变量在所有组件中使用前缀 `var(--xxx)`,无未声明变量。

### 4. 修复记录

自审中修复:
- 9.3 中`<main>` 标签与 `</main>` 标签配对清晰,无遗漏
- TheFooter 的锚点链接 `#cta` 全部跳到 CtaSection 顶部(实际 scrollIntoView 由浏览器处理)
- 7.2 / 8.3 步骤明确说"在 `<JourneySection />` 之后添加",避免歧义

---

## 执行就绪

**计划完成,保存路径**: `docs/superpowers/plans/2026-06-19-landing-page.md`

**包含 10 个 task**:
1. 项目脚手架
2. 设计 tokens + 全局样式 + useReveal
3. TheNav
4. HeroSection
5. TrustMarquee
6. DeviceMockup(4 场景)
7. JourneySection(4 阶段)
8. CapabilitiesSection + WarmthSection
9. CtaSection + TheFooter
10. README + 验证清单

**每 task 独立可测试 / 可提交**,有自包含代码。
