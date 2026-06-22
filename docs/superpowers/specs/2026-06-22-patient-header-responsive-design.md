# 患者端 Header 响应式改造 — 设计文档

**日期**: 2026-06-22
**作者**: Claude (brainstorming session)
**状态**: 待用户审核
**作用域**: `frontend/ai-cloud-brain-therapy`（患者端）

---

## Context（背景）

患者端 (`frontend/ai-cloud-brain-therapy`) 的顶部导航 [AppHeader.vue](../../frontend/ai-cloud-brain-therapy/src/components/AppHeader.vue) 在窄屏（≤640px）下表现不友好。

**当前实现** ([components.css](../../frontend/ai-cloud-brain-therapy/src/assets/styles/components.css))：
- 仅在 800px 缩小 nav 链接字号（13px / `4px 8px`）
- 在 540px 进一步缩小到 12px / `4px 6px` 并隐藏用户徽章中的用户名 `<span>`
- 没有汉堡按钮 / 移动端抽屉
- nav 链接容器 `flex-wrap: wrap`，理论上可换行，但视觉混乱
- 通知面板固定 300px 宽，在窄屏下会溢出屏幕右边界
- 退出按钮和用户徽章与 nav 链接挤在同一行，间距不足

**用户反馈**：缺少移动端导航模式（"没有移动端导航模式"）。

**目标**：在 ≤640px 提供清晰的移动端导航入口，将全部操作聚拢到右侧抽屉，桌面端布局不变。

---

## 设计方案

### 触发断点

**`max-width: 640px`** —— 与 codebase 中现存断点一致：
- [base.css](../../frontend/ai-cloud-brain-therapy/src/assets/styles/base.css) 中 `.hide-mobile` 类使用 640px
- 多个 view（ProfileView、HealthTrendsView、TriageView、HomeView、RegistrationView、RecommendationsView、MedicalRecordsView 等）使用 640px 作为响应式临界点

### Header 三态

| 状态 | 宽度 | 渲染 |
| --- | --- | --- |
| 桌面 / 平板 | `> 640px` | `[logo] [nav × 5] ····· [🔔] [👤 姓名 退出]` 保持现状 |
| 窄屏折叠 | `≤ 640px` | `[☰ 汉堡] [logo]` —— nav / 用户区 / 登录链接全部 `display: none` |
| 窄屏展开 | 抽屉打开 | 右侧滑出 100% 宽抽屉，分三段：头部品牌 / 主导航 / 用户区 |

### 抽屉布局

```
┌──────────────────────────────┐
│ ⊕ 智慧云脑诊疗           ✕   │ ← 区段 ① 头部
├──────────────────────────────┤
│ 🏠 首页                       │
│ 🧠 智能分诊         (active)  │ ← 区段 ② 主导航（5 项）
│ 📅 在线挂号                   │    每项：18px SVG 图标 + 文字
│ 📋 挂号记录                   │    active 加 .active 高亮
│ 👤 个人中心                   │
├──────────────────────────────┤
│ 👤 张三     [退出登录]         │ ← 区段 ③ 用户区（已登录）
├──────────────────────────────┤
│ [登录]                        │ ← 区段 ③（未登录时仅链接）
└──────────────────────────────┘
```

---

## 实施范围

### 修改 / 新建文件

| 文件 | 操作 | 说明 |
| --- | --- | --- |
| [AppHeader.vue](../../frontend/ai-cloud-brain-therapy/src/components/AppHeader.vue) | **重写** | 加入汉堡按钮 + `<el-drawer>` + 抽屉内容三段；删除原 nav 行（窄屏用）、原用户区（窄屏用） |
| [components.css](../../frontend/ai-cloud-brain-therapy/src/assets/styles/components.css) | **修改** | 新增 `@media (max-width: 640px)` 折叠规则；删除/调整 800px 与 540px 的旧规则避免叠加冲突 |

### 不改动（避免范围蔓延）

- [DefaultLayout.vue](../../frontend/ai-cloud-brain-therapy/src/components/DefaultLayout.vue)：布局壳不动
- [App.vue](../../frontend/ai-cloud-brain-therapy/src/App.vue)、[main.ts](../../frontend/ai-cloud-brain-therapy/src/main.ts)、router：不动
- [design-tokens.css](../../frontend/ai-cloud-brain-therapy/src/assets/styles/design-tokens.css)：所有颜色/间距/radius 已有 token 复用，不新增变量
- 所有 view 与子组件：不动
- **不引入** icons-vue 库：抽屉内图标用内联 SVG（与 header 现有 logo / bell SVG 风格一致）
- **不引入** 新组件库：el-drawer 已在 patient-side 使用过（间接通过 ElementPlus 全局注册）
- **不修改**通知徽章逻辑：桌面端保留，移动端走抽屉 → 个人中心路径查看

---

## 详细设计

### AppHeader.vue 改动

**Template 结构**（伪代码）：

```vue
<template>
  <header class="topnav" role="banner">
    <div class="container topnav-inner">
      <!-- 汉堡按钮：≤640px 显示 -->
      <button
        class="nav-toggle"
        type="button"
        :aria-label="drawerOpen ? '关闭导航菜单' : '打开导航菜单'"
        :aria-expanded="drawerOpen"
        aria-controls="patient-mobile-nav"
        @click="drawerOpen = !drawerOpen"
      >
        <!-- ☰ / ✕ 内联 SVG 二选一 -->
      </button>

      <!-- logo（不变） -->
      <router-link to="/" class="logo" aria-label="智慧云脑诊疗首页">
        <svg viewBox="0 0 28 28" ...>...</svg>
        智慧云脑诊疗
      </router-link>

      <!-- 桌面端 nav：>640px 显示 -->
      <nav aria-label="主导航">
        <router-link v-for="item in navItems" :key="item.id" :to="item.to" :class="{ active: isActive(item.id) }">
          {{ item.label }}
        </router-link>
      </nav>

      <!-- 桌面端用户区：>640px 显示（原逻辑保留） -->
      <div v-if="isLoggedIn" class="user-actions"> ... </div>
      <div v-else class="auth-actions"> ... </div>
    </div>

    <!-- 抽屉：≤640px 体验 -->
    <el-drawer
      v-model="drawerOpen"
      direction="rtl"
      :size="drawerSize"
      :with-header="false"
      :close-on-click-modal="true"
      destroy-on-close
    >
      <div id="patient-mobile-nav" class="mobile-nav">
        <!-- 区段 ① 头部品牌 -->
        <div class="mobile-nav-head">
          <router-link to="/" class="mobile-nav-brand" @click="closeDrawer">
            <svg viewBox="0 0 28 28" ...>...</svg>
            智慧云脑诊疗
          </router-link>
          <button class="mobile-nav-close" type="button" aria-label="关闭" @click="closeDrawer">✕</button>
        </div>

        <!-- 区段 ② 主导航 -->
        <nav class="mobile-nav-list" aria-label="移动端主导航">
          <router-link
            v-for="item in navItems"
            :key="item.id"
            :to="item.to"
            class="mobile-nav-item"
            :class="{ active: isActive(item.id) }"
            @click="closeDrawer"
          >
            <span class="mobile-nav-icon" v-html="item.icon"></span>
            <span>{{ item.label }}</span>
          </router-link>
        </nav>

        <!-- 区段 ③ 用户区 -->
        <div class="mobile-nav-foot">
          <template v-if="isLoggedIn">
            <button class="mobile-nav-user" type="button" @click="goProfile">
              <div class="avatar">{{ currentUser?.avatar || '我' }}</div>
              <span>{{ currentUser?.name || '用户' }}</span>
            </button>
            <button class="mobile-nav-logout" type="button" @click="handleLogout">退出登录</button>
          </template>
          <router-link v-else to="/login" class="mobile-nav-login" @click="closeDrawer">
            登录
          </router-link>
        </div>
      </div>
    </el-drawer>
  </header>
</template>
```

**Script 改动**：

```ts
// 新增状态
const drawerOpen = ref(false)
const drawerSize = ref('100%')  // 移动端全宽

// 抽屉尺寸：移动端全宽，桌面端不打开
function getDrawerSize() {
  if (typeof window === 'undefined') return '100%'
  return window.innerWidth <= 640 ? '100%' : '0px'  // 桌面端不展示（防御性）
}

// 路由变化自动关闭抽屉
watch(
  () => route.path,
  () => { drawerOpen.value = false }
)

// navItems 增加 icon 字段（内联 SVG 字符串）
const navItems = [
  { id: 'home', label: '首页', to: '/', icon: '<svg ...>...</svg>' },
  { id: 'triage', label: '智能分诊', to: '/triage', icon: '<svg ...>...</svg>' },
  { id: 'registration', label: '在线挂号', to: '/registration', icon: '<svg ...>...</svg>' },
  { id: 'records', label: '挂号记录', to: '/records', icon: '<svg ...>...</svg>' },
  { id: 'profile', label: '个人中心', to: '/profile', icon: '<svg ...>...</svg>' },
]

function closeDrawer() { drawerOpen.value = false }
function goProfile() { router.push('/profile'); closeDrawer() }
```

**保留原逻辑**：`onMounted` / `watch(isLoggedIn)` / 通知 WebSocket / `handleLogout` / `toggleNotifications` 等完全保留；只在抽屉里复用 `currentUser`、`isLoggedIn`、`isActive`、`handleLogout`、`router`、`route`。

### components.css 改动

**新增**（追加在文件末尾）：

```css
/* ─── 移动端导航折叠 ─── */
.topnav .nav-toggle {
  display: none;
  width: 34px;
  height: 34px;
  border: 1px solid var(--border);
  border-radius: 8px;
  background: var(--surface);
  color: var(--fg);
  cursor: pointer;
  place-items: center;
  flex-shrink: 0;
  transition: border-color 0.15s, background 0.15s;
}
.topnav .nav-toggle:hover { border-color: var(--accent); background: var(--accent-bg); }
.topnav .nav-toggle:focus-visible {
  outline: 2px solid var(--accent);
  outline-offset: 2px;
}

@media (max-width: 640px) {
  .topnav-inner { padding-block: 10px; gap: 12px; }
  .topnav nav { display: none; }
  .topnav .user-actions { display: none; }
  .topnav .auth-actions { display: none; }
  .topnav .nav-toggle { display: inline-grid; }
  .topnav .logo { font-size: 16px; gap: 8px; }
}

/* 抽屉内部样式（scoped 进 AppHeader.vue 也可；这里全局化以便利用现有 token） */
.mobile-nav {
  display: flex;
  flex-direction: column;
  height: 100%;
  background: var(--surface);
}
.mobile-nav-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 20px;
  border-bottom: 1px solid var(--border);
}
.mobile-nav-brand {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  font: 700 16px/1 var(--font-display);
  color: var(--fg);
}
.mobile-nav-brand svg { width: 24px; height: 24px; color: var(--accent); }
.mobile-nav-close {
  width: 34px; height: 34px;
  border: 1px solid var(--border);
  border-radius: 8px;
  background: transparent;
  color: var(--muted);
  cursor: pointer;
  font-size: 18px;
  line-height: 1;
}
.mobile-nav-close:hover { color: var(--fg); border-color: var(--accent); }

.mobile-nav-list {
  flex: 1;
  display: flex;
  flex-direction: column;
  padding: 12px 8px;
  gap: 2px;
  overflow-y: auto;
}
.mobile-nav-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 16px;
  font: 500 15px/1.3 var(--font-body);
  color: var(--muted);
  border-radius: 8px;
  transition: background 0.15s, color 0.15s;
}
.mobile-nav-item:hover { background: var(--fg-soft); color: var(--fg); }
.mobile-nav-item.active {
  color: var(--accent);
  background: var(--accent-bg);
  font-weight: 600;
}
.mobile-nav-item:focus-visible {
  outline: 2px solid var(--accent);
  outline-offset: 2px;
}
.mobile-nav-icon {
  width: 18px;
  height: 18px;
  display: inline-grid;
  place-items: center;
  flex-shrink: 0;
  color: currentColor;
}
.mobile-nav-icon :deep(svg) { width: 100%; height: 100%; }

.mobile-nav-foot {
  padding: 16px 20px 24px;
  border-top: 1px solid var(--border);
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.mobile-nav-user {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  background: var(--fg-soft);
  border: 0;
  border-radius: 8px;
  cursor: pointer;
  font: 500 14px/1 var(--font-body);
  color: var(--fg);
  text-align: left;
}
.mobile-nav-user .avatar {
  width: 32px; height: 32px; border-radius: 50%;
  background: var(--surface); color: var(--muted);
  display: grid; place-items: center;
  font-size: 13px; font-weight: 600;
}
.mobile-nav-logout {
  padding: 10px 12px;
  background: transparent;
  border: 1px solid var(--border);
  border-radius: 8px;
  color: var(--danger);
  font: 500 14px/1 var(--font-body);
  cursor: pointer;
}
.mobile-nav-logout:hover { background: var(--danger-soft); border-color: var(--danger); }
.mobile-nav-login {
  display: block;
  padding: 12px 16px;
  text-align: center;
  background: var(--accent);
  color: #fff;
  font: 600 15px/1 var(--font-body);
  border-radius: 8px;
}
.mobile-nav-login:hover { background: color-mix(in oklch, var(--accent) 90%, var(--fg)); }
```

**删除/调整旧规则**：

- 现有 `@media (max-width: 800px)` 块（缩 nav 字号）：保留也可（窄屏不再渲染 nav，无作用），但**为清晰起见删除**。
- 现有 `@media (max-width: 540px)` 块中：
  - `.topnav .logo { font-size: 16px }` —— **删除**（已在 640px 规则中处理）
  - `.topnav nav a { font-size: 12px; padding: 4px 6px }` —— **删除**（窄屏 nav 已 display: none）
  - `.topnav .user-badge span { display: none }` —— **删除**（窄屏整个 user-actions 已 display: none）

清理后，文件只保留一个 `@media (max-width: 640px)` 移动端规则块，避免维护时的双重叠加歧义。

---

## 交互细节

| 行为 | 触发 | 结果 |
| --- | --- | --- |
| 打开抽屉 | 点击汉堡按钮 | 抽屉从右滑入，焦点自动落入第一个 nav 链接（el-drawer 默认行为） |
| 关闭抽屉 | 点击 ✕ 按钮 | `drawerOpen = false`，焦点返回汉堡按钮 |
| 关闭抽屉 | 点击抽屉外遮罩 | el-drawer `:close-on-click-modal="true"` |
| 关闭抽屉 | 按 Esc 键 | el-drawer 默认支持 |
| 关闭抽屉 | 路由变化 | `watch(() => route.path)` 自动关闭 |
| 关闭抽屉 | 点击抽屉内 nav 链接 | 链接 `@click="closeDrawer"` + 路由跳转 |
| 退出登录 | 点击「退出登录」 | `handleLogout()`（原逻辑）+ 跳转 `/login` + 自动关闭 |
| 跳转个人中心 | 点击抽屉底部用户区 | `goProfile()` 跳转 `/profile` + 关闭 |

---

## 可访问性

- 汉堡按钮 `aria-label`（根据 `drawerOpen` 切换文案）、`aria-expanded`、`aria-controls="patient-mobile-nav"`
- el-drawer 自带 `role="dialog"`、焦点陷阱、Esc 关闭、`aria-modal="true"`
- 抽屉内 nav 区域 `aria-label="移动端主导航"` 与桌面端 nav 区分
- 焦点可见：所有交互元素 `:focus-visible` 描边使用 `--accent`
- 关闭后焦点返回汉堡按钮（手动管理）

---

## 设计决策记录

| 维度 | 选择 | 理由 |
| --- | --- | --- |
| 抽屉方向 | rtl（右滑出） | 与 admin 排班编辑抽屉方向一致；右手拇指更易点 ✕ |
| 抽屉宽度 | `100%` | 移动端充分利用屏幕宽度 |
| 断点 | 640px | 与 codebase 已有约定一致（base.css `.hide-mobile`、多个 view） |
| 通知入口 | 仅桌面端 | 避免两处入口；移动端走抽屉 → 个人中心 |
| 图标实现 | 内联 SVG | 不引入 icons-vue 依赖；与 header 现有 SVG 风格一致 |
| 路由自动关闭 | watch route.path | SPA 抽屉挡内容；用户期望"切页面就看不到抽屉" |
| 删除 800/540 旧规则 | 是 | 避免双重叠加；窄屏 nav 已 `display: none` 不需要字号调整 |

---

## 验证清单

| # | 场景 | 期望 |
| --- | --- | --- |
| 1 | 1440px 宽 | 横向 nav + 右侧用户区（不变） |
| 2 | 800px 宽 | 同上 |
| 3 | 641px 宽 | 同上（边界） |
| 4 | 640px 宽 | nav / 用户区 / 登录链接全部隐藏；汉堡按钮显示 |
| 5 | 375px 宽（iPhone） | 同上；logo + 汉堡 |
| 6 | 点击汉堡 | 右侧抽屉滑出 |
| 7 | 点击抽屉内 nav 链接 | 路由跳转 + 抽屉关闭 |
| 8 | 点击 ✕ 按钮 | 抽屉关闭 |
| 9 | 按 Esc | 抽屉关闭 |
| 10 | 点击遮罩外部 | 抽屉关闭 |
| 11 | 已登录 → 抽屉底部 | 显示头像 + 姓名 + 退出按钮 |
| 12 | 未登录 → 抽屉底部 | 显示「登录」链接（accent 色块按钮） |
| 13 | 点击退出 | 注销 + 跳转 `/login` + 抽屉关闭 |
| 14 | 当前 navId 链接 | 在抽屉内高亮 |
| 15 | 路由变化 | 自动关闭抽屉 |
| 16 | 抽屉滑入/滑出动画 | 平滑 300ms |
| 17 | `vue-tsc --noEmit` | 零错误 |
| 18 | `npm run build` | 通过 |
| 19 | 浏览器自验（Playwright） | 截图 1440 / 640 / 375 三档 + 抽屉展开态 |

---

## 不在本次范围

- 通知中心的移动端入口（暂时不在抽屉内，未来可加）
- 抽屉内添加搜索框
- 抽屉内主题切换
- 汉堡按钮位置优化（logo 左 / logo 右 二选一）—— 默认 logo 右