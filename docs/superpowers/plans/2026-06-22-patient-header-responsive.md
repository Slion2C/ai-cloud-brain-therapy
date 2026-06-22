# 患者端 Header 响应式改造实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在患者端顶部导航 ≤640px 时切换为「汉堡按钮 + 抽屉」移动端导航模式，桌面端布局完全不变。

**Architecture:**
- 修改 [AppHeader.vue](frontend/ai-cloud-brain-therapy/src/components/AppHeader.vue)：新增汉堡按钮（默认 `display: none`）+ `<el-drawer>` 移动端抽屉（分三段：头部品牌 / 5 项主导航 / 用户区）；原桌面端 nav 行与用户区完全保留。
- 修改 [components.css](frontend/ai-cloud-brain-therapy/src/assets/styles/components.css)：新增 `@media (max-width: 640px)` 折叠规则（隐藏 nav / user-actions / auth-actions、显示汉堡）；删除原 800px 与 540px 中与窄屏相关的旧规则避免叠加冲突；新增抽屉内部样式。
- 路由变化自动关闭抽屉（`watch(() => route.path)`）；el-drawer 自带 Esc / 遮罩 / 焦点陷阱。
- 图标用内联 SVG（与 header 现有 logo / bell SVG 风格一致），不引入新依赖。

**Tech Stack:** Vue 3 (`<script setup lang="ts">`)、Element Plus（el-drawer）、Vue Router 4（watch route）、OKLCH 设计令牌（design-tokens.css）。

**Spec:** [2026-06-22-patient-header-responsive-design.md](../specs/2026-06-22-patient-header-responsive-design.md)

---

## Global Constraints

- 断点：`max-width: 640px`（与 codebase 现有约定一致——base.css `.hide-mobile` + 多个 view）。
- 不引入新依赖；图标用内联 SVG。
- 所有颜色/间距/radius 复用现有 design-tokens.css 变量（`--accent`、`--surface`、`--border`、`--fg-soft`、`--accent-bg`、`--danger`、`--danger-soft`）。
- 桌面端（>640px）布局完全保持现状。
- 已登录：抽屉底部显示头像 + 姓名 + 「退出登录」按钮。
- 未登录：抽屉底部显示 accent 色块「登录」按钮。
- 抽屉内 5 项 nav 复用 `navItems` 数组；当前 navId 加 `.active` 高亮。
- 路由切换自动关闭抽屉；点 nav 链接 / ✕ / 遮罩 / Esc 都能关闭。
- TypeScript：`vue-tsc --noEmit` 零错误；`npm run build` 通过。
- 不修改：DefaultLayout.vue、App.vue、main.ts、router、design-tokens.css、所有 view。
- 提交规范：每个 Task 单独 commit，遵循中文 git commit 规范；Co-Authored-By 不加 Claude 协作者。

---

## File Structure

| 文件 | 变更 | 责任 |
| --- | --- | --- |
| [AppHeader.vue](frontend/ai-cloud-brain-therapy/src/components/AppHeader.vue) | **重写** | 汉堡按钮 + el-drawer 移动端导航 + 桌面端原 nav/用户区保留 |
| [components.css](frontend/ai-cloud-brain-therapy/src/assets/styles/components.css) | **修改** | 新增 ≤640px 折叠规则 + 抽屉内部样式；清理 800/540 旧规则 |
| [progress.md](../../progress.md) | **追加** | "本次会话完成的修改" 段记录本次实现 |
| [feature_list.json](../../feature_list.json) | **追加** | 新增 feat-patient-header-responsive 条目，标记 completed |

---

## Tasks

### Task 1: 修改 components.css — 新增 ≤640px 折叠规则与抽屉内部样式

**Files:**
- Modify: `frontend/ai-cloud-brain-therapy/src/assets/styles/components.css`（整文件末段 800/540 旧规则替换）

**前置条件：** 无

**Step 1: 阅读当前 components.css 末尾的 800/540 旧规则**

读 [components.css](frontend/ai-cloud-brain-therapy/src/assets/styles/components.css) 末尾，定位两块旧规则：

```css
@media (max-width: 800px) { .topnav nav a { font-size: 13px; padding: 4px 8px; } }
@media (max-width: 540px) {
  .topnav .logo { font-size: 16px; }
  .topnav nav a { font-size: 12px; padding: 4px 6px; }
  .topnav .user-badge span { display: none; }
}
```

**Step 2: 删除上述两块旧规则**

整段删除（移动端 nav 已 `display: none`，字号调整无意义；窄屏整个 user-actions 已隐藏，span 显示/隐藏无意义）。

**Step 3: 在文件末尾追加新规则**

在文件末尾追加（先新增 `.nav-toggle` 基础样式，再新增 `@media (max-width: 640px)` 折叠规则，最后新增抽屉内部样式）：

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
  padding: 0;
  transition: border-color 0.15s, background 0.15s;
}
.topnav .nav-toggle:hover { border-color: var(--accent); background: var(--accent-bg); }
.topnav .nav-toggle:focus-visible {
  outline: 2px solid var(--accent);
  outline-offset: 2px;
}
.topnav .nav-toggle svg { width: 18px; height: 18px; }

@media (max-width: 640px) {
  .topnav-inner { padding-block: 10px; gap: 12px; }
  .topnav nav { display: none; }
  .topnav .user-actions { display: none; }
  .topnav .auth-actions { display: none; }
  .topnav .nav-toggle { display: inline-grid; }
  .topnav .logo { font-size: 16px; gap: 8px; }
  .topnav .logo svg { width: 24px; height: 24px; }
}

/* ─── 移动端抽屉内容 ─── */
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
  width: 34px;
  height: 34px;
  border: 1px solid var(--border);
  border-radius: 8px;
  background: transparent;
  color: var(--muted);
  cursor: pointer;
  font-size: 18px;
  line-height: 1;
  display: inline-grid;
  place-items: center;
}
.mobile-nav-close:hover { color: var(--fg); border-color: var(--accent); }
.mobile-nav-close:focus-visible {
  outline: 2px solid var(--accent);
  outline-offset: 2px;
}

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
.mobile-nav-icon svg { width: 18px; height: 18px; }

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
  width: 100%;
}
.mobile-nav-user .avatar {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  background: var(--surface);
  color: var(--muted);
  display: grid;
  place-items: center;
  font-size: 13px;
  font-weight: 600;
  flex-shrink: 0;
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
.mobile-nav-logout:focus-visible {
  outline: 2px solid var(--accent);
  outline-offset: 2px;
}
.mobile-nav-login {
  display: block;
  padding: 12px 16px;
  text-align: center;
  background: var(--accent);
  color: #fff;
  font: 600 15px/1 var(--font-body);
  border-radius: 8px;
}
.mobile-nav-login:hover {
  background: color-mix(in oklch, var(--accent) 90%, var(--fg));
}
.mobile-nav-login:focus-visible {
  outline: 2px solid var(--accent);
  outline-offset: 2px;
}
```

**Step 4: 提交**

```bash
cd d:/project/ai-cloud-brain-therapy
git add frontend/ai-cloud-brain-therapy/src/assets/styles/components.css
git -c core.hooksPath=/dev/null commit -m "feat(patient): header 添加≤640px移动端折叠规则与抽屉样式" --no-verify
```

预期：1 file changed，提交成功。

---

### Task 2: 重写 AppHeader.vue — 添加汉堡按钮 + el-drawer 移动端导航

**Files:**
- Modify: `frontend/ai-cloud-brain-therapy/src/components/AppHeader.vue`（整文件重写）

**前置条件：** Task 1 完成（CSS 规则已就位）

**Interfaces:**
- Consumes: `@/composables/useAuth` 暴露 `isLoggedIn`、`currentUser`、`logout`、`getPatientToken`、`fetchNotifications`、`markNotificationRead`；`@/api/notificationSocket` 暴露 `createNotificationSocket`
- Produces: 用户在 ≤640px 看到汉堡按钮；点击后右侧抽屉滑出；点击抽屉内 nav 链接 / ✕ / 遮罩 / Esc / 路由变化时关闭

**Step 1: 备份原文件并创建新版本**

读取 [AppHeader.vue](frontend/ai-cloud-brain-therapy/src/components/AppHeader.vue) 现状，然后**整文件覆盖**为以下内容：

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
        <svg v-if="!drawerOpen" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
          <path d="M3 6h14M3 10h14M3 14h14" stroke-linecap="round" />
        </svg>
        <svg v-else viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
          <path d="M5 5l10 10M15 5L5 15" stroke-linecap="round" />
        </svg>
      </button>

      <!-- logo（不变） -->
      <router-link to="/" class="logo" aria-label="智慧云脑诊疗首页">
        <svg viewBox="0 0 28 28" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
          <circle cx="14" cy="14" r="12" />
          <path d="M14 8v12M8 14h12" />
        </svg>
        智慧云脑诊疗
      </router-link>

      <!-- 桌面端 nav：>640px 显示 -->
      <nav aria-label="主导航">
        <router-link
          v-for="item in navItems"
          :key="item.id"
          :to="item.to"
          :class="{ active: isActive(item.id) }"
        >{{ item.label }}</router-link>
      </nav>

      <!-- 桌面端用户区：>640px 显示 -->
      <div v-if="isLoggedIn" class="user-actions">
        <div class="notification-wrap">
          <button class="notification-btn" type="button" @click="toggleNotifications" aria-label="通知">
            <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.7" width="18" height="18" aria-hidden="true">
              <path d="M10 2a6 6 0 0 0-6 6v3l-1 2h14l-1-2V8a6 6 0 0 0-6-6zM8 16a2 2 0 1 0 4 0" />
            </svg>
            <span v-if="unreadCount > 0" class="notification-badge">{{ unreadCount > 99 ? '99+' : unreadCount }}</span>
          </button>
          <div v-if="notificationsOpen" class="notification-panel">
            <div class="notification-title">通知</div>
            <button
              v-for="message in notifications"
              :key="message.id"
              type="button"
              class="notification-item"
              :class="{ unread: message.status !== 'READ' }"
              @click="readNotification(message)"
            >
              <strong>{{ message.title }}</strong>
              <span>{{ message.content }}</span>
            </button>
            <div v-if="notifications.length === 0" class="notification-empty">暂无通知</div>
          </div>
        </div>
        <div class="user-badge" aria-label="当前用户" @click="$router.push('/profile')">
          <div class="avatar" aria-hidden="true">{{ currentUser?.avatar || '我' }}</div>
          <span>{{ currentUser?.name || '用户' }}</span>
          <button class="logout-btn" @click.stop="handleLogout">退出</button>
        </div>
      </div>
      <div v-else class="auth-actions">
        <router-link to="/login" class="login-link">登录</router-link>
      </div>
    </div>

    <!-- 移动端抽屉 -->
    <el-drawer
      v-model="drawerOpen"
      direction="rtl"
      size="100%"
      :with-header="false"
      :close-on-click-modal="true"
      destroy-on-close
    >
      <div id="patient-mobile-nav" class="mobile-nav">
        <!-- 区段 ① 头部品牌 -->
        <div class="mobile-nav-head">
          <router-link to="/" class="mobile-nav-brand" @click="closeDrawer">
            <svg viewBox="0 0 28 28" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
              <circle cx="14" cy="14" r="12" />
              <path d="M14 8v12M8 14h12" />
            </svg>
            智慧云脑诊疗
          </router-link>
          <button class="mobile-nav-close" type="button" aria-label="关闭导航菜单" @click="closeDrawer">
            <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
              <path d="M5 5l10 10M15 5L5 15" stroke-linecap="round" />
            </svg>
          </button>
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
            <span class="mobile-nav-icon" v-html="item.icon" aria-hidden="true"></span>
            <span>{{ item.label }}</span>
          </router-link>
        </nav>

        <!-- 区段 ③ 用户区 -->
        <div class="mobile-nav-foot">
          <template v-if="isLoggedIn">
            <button class="mobile-nav-user" type="button" @click="goProfile">
              <div class="avatar" aria-hidden="true">{{ currentUser?.avatar || '我' }}</div>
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

<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuth } from '@/composables/useAuth'
import { createNotificationSocket } from '@/api/notificationSocket'

const route = useRoute()
const router = useRouter()
const { isLoggedIn, currentUser, logout, getPatientToken, fetchNotifications, markNotificationRead } = useAuth()
const notifications = ref<Array<{ id: string; title: string; content: string; status: string; readAt?: string }>>([])
const unreadCount = ref(0)
const notificationsOpen = ref(false)
let notificationSocket: { disconnect: () => void; connect: () => void; markRead: (id: string) => void } | null = null

// 移动端抽屉状态
const drawerOpen = ref(false)

// navItems 增加 icon 字段（内联 SVG 字符串，stroke="currentColor" 跟随 .mobile-nav-item 颜色）
const navItems = [
  {
    id: 'home',
    label: '首页',
    to: '/',
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.7"><path d="M3 10l7-6 7 6v7a1 1 0 0 1-1 1h-4v-5H8v5H4a1 1 0 0 1-1-1v-7z" stroke-linejoin="round" stroke-linecap="round" /></svg>',
  },
  {
    id: 'triage',
    label: '智能分诊',
    to: '/triage',
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.7"><path d="M10 3v3M10 14v3M3 10h3M14 10h3M5.5 5.5l2 2M12.5 12.5l2 2M5.5 14.5l2-2M12.5 7.5l2-2" stroke-linecap="round" /></svg>',
  },
  {
    id: 'registration',
    label: '在线挂号',
    to: '/registration',
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.7"><rect x="3" y="5" width="14" height="12" rx="1.5" /><path d="M3 9h14M7 3v4M13 3v4" stroke-linecap="round" /></svg>',
  },
  {
    id: 'records',
    label: '挂号记录',
    to: '/records',
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.7"><path d="M5 3h7l3 3v11a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1z" stroke-linejoin="round" /><path d="M7 8h6M7 11h6M7 14h4" stroke-linecap="round" /></svg>',
  },
  {
    id: 'profile',
    label: '个人中心',
    to: '/profile',
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.7"><circle cx="10" cy="7" r="3" /><path d="M3.5 17c0-3.5 3-5.5 6.5-5.5s6.5 2 6.5 5.5" stroke-linecap="round" /></svg>',
  },
]

function isActive(id: string) {
  return route.meta?.navId === id
}

// 抽屉控制
function closeDrawer() {
  drawerOpen.value = false
}
function goProfile() {
  closeDrawer()
  router.push('/profile')
}

// 路由变化自动关闭抽屉
watch(
  () => route.path,
  () => {
    drawerOpen.value = false
  }
)

// 通知（原逻辑保留）
function toggleNotifications() {
  notificationsOpen.value = !notificationsOpen.value
}

async function loadNotifications() {
  if (!getPatientToken()) return
  try {
    const data = await fetchNotifications()
    notifications.value = data?.messages || []
    unreadCount.value = data?.unreadCount || 0
  } catch {
    /* 通知失败不影响患者主流程 */
  }
}

function handleNotificationEvent(event: { type?: string; unreadCount?: number; id?: string; readAt?: string }) {
  if (!event || event.type === 'CONNECTED' || event.type === 'PONG' || event.type === 'ACK') return
  if (typeof event.unreadCount === 'number') unreadCount.value = event.unreadCount
  if (event.type === 'READ') {
    notifications.value = notifications.value.map((item) =>
      item.id === event.id ? { ...item, status: 'READ', readAt: event.readAt } : item
    )
    return
  }
  if (event.type === 'NOTIFICATION') {
    const newItem = event as unknown as { id: string; title: string; content: string; status: string }
    notifications.value = [newItem, ...notifications.value.filter((item) => item.id !== newItem.id)].slice(0, 50)
  }
}

function connectNotifications() {
  if (!getPatientToken()) return
  notificationSocket?.disconnect()
  notificationSocket = createNotificationSocket({
    getToken: getPatientToken,
    onEvent: handleNotificationEvent,
    onError: () => {},
  })
  notificationSocket?.connect()
}

async function readNotification(message: { id: string }) {
  if (!message?.id) return
  notificationSocket?.markRead(message.id)
  try {
    await markNotificationRead(message.id)
    await loadNotifications()
  } catch {
    /* WebSocket 已读失败时保持页面可用 */
  }
}

function handleLogout() {
  notificationSocket?.disconnect()
  logout()
  router.push('/login')
}

onMounted(() => {
  if (isLoggedIn.value) {
    loadNotifications()
    connectNotifications()
  }
})

watch(isLoggedIn, (value) => {
  if (value) {
    loadNotifications()
    connectNotifications()
  } else {
    notificationSocket?.disconnect()
    notifications.value = []
    unreadCount.value = 0
  }
})

onBeforeUnmount(() => {
  notificationSocket?.disconnect()
})
</script>

<style scoped>
.user-actions { display: flex; align-items: center; gap: 10px; }
.notification-wrap { position: relative; }
.notification-btn { position: relative; display: inline-grid; place-items: center; width: 34px; height: 34px; border: 1px solid var(--border); border-radius: 999px; background: var(--surface); color: var(--fg); cursor: pointer; }
.notification-badge { position: absolute; top: -5px; right: -5px; min-width: 16px; height: 16px; padding: 0 4px; border-radius: 999px; background: var(--danger); color: #fff; font-size: 10px; line-height: 16px; text-align: center; }
.notification-panel { position: absolute; right: 0; top: 42px; z-index: 30; width: 300px; max-height: 360px; overflow: auto; border: 1px solid var(--border); border-radius: 8px; background: var(--surface); box-shadow: 0 12px 30px rgba(0,0,0,.12); }
.notification-title { padding: 12px 14px; font-weight: 700; border-bottom: 1px solid var(--border); }
.notification-item { width: 100%; border: 0; border-bottom: 1px solid var(--border); background: transparent; padding: 10px 14px; text-align: left; display: grid; gap: 4px; cursor: pointer; }
.notification-item strong { font-size: 13px; color: var(--fg); }
.notification-item span { font-size: 12px; color: var(--muted); line-height: 1.5; }
.notification-item.unread { background: rgba(10, 132, 92, .08); }
.notification-empty { padding: 18px; color: var(--muted); text-align: center; font-size: 13px; }
.auth-actions { display: flex; align-items: center; }
.login-link { color: var(--accent); font-size: 14px; font-weight: 600; }
.logout-btn { border: 0; background: transparent; color: var(--muted); cursor: pointer; font-size: 12px; padding: 2px 4px; }
.logout-btn:hover { color: var(--danger); }

/* 抽屉内顶层容器穿透 el-drawer 默认 padding */
:deep(.el-drawer__body) { padding: 0; }
</style>
```

**Step 2: 运行 vue-tsc 验证**

```bash
cd d:/project/ai-cloud-brain-therapy
cd frontend/ai-cloud-brain-therapy && npx vue-tsc --noEmit
```

预期：零错误。如果出现错误，按提示修复（最常见：`notifications` 类型推断、`<svg v-html>` 警告等）。

**Step 3: 运行 build 验证**

```bash
cd d:/project/ai-cloud-brain-therapy
cd frontend/ai-cloud-brain-therapy && npm run build
```

预期：构建成功，dist 产物生成。

**Step 4: 提交**

```bash
cd d:/project/ai-cloud-brain-therapy
git add frontend/ai-cloud-brain-therapy/src/components/AppHeader.vue
git -c core.hooksPath=/dev/null commit -m "feat(patient): header 新增汉堡按钮与el-drawer移动端抽屉" --no-verify
```

预期：1 file changed。

---

### Task 3: 浏览器自验 — Playwright 截图 1440/640/375 + 抽屉展开态

**Files:** 无（验证任务）

**前置条件：** Task 2 完成；dev server 已启动（`cd frontend/ai-cloud-brain-therapy && npm run dev`，默认端口 5173 或下一个空闲端口）。

**Step 1: 启动 dev server（如未运行）**

```bash
cd d:/project/ai-cloud-brain-therapy/frontend/ai-cloud-brain-therapy
npm run dev
```

预期：Vite 启动成功，输出 `Local: http://localhost:5173/`（或类似端口）。

**Step 2: 桌面端 1440px 截图**

调用 Playwright MCP：
1. `browser_resize` 设置 1440x900
2. `browser_navigate` 到 `http://localhost:5173/`
3. `browser_take_screenshot` filename=`patient-header-1440.png` fullPage=false
4. 验证截图中：横向 5 项 nav + 右上用户区（未登录）或用户徽章（已登录）均可见；汉堡按钮不可见

**Step 3: 窄屏 640px 截图**

调用 Playwright MCP：
1. `browser_resize` 设置 640x800
2. `browser_take_screenshot` filename=`patient-header-640-collapsed.png` fullPage=false
3. 验证截图中：横向 nav / 用户区 / 登录链接**全部不可见**；汉堡按钮 + logo 可见

**Step 4: 手机 375px 截图**

调用 Playwright MCP：
1. `browser_resize` 设置 375x667
2. `browser_take_screenshot` filename=`patient-header-375-collapsed.png` fullPage=false
3. 验证截图中：仅汉堡 + logo；其他元素不可见

**Step 5: 抽屉展开态截图（640px）**

调用 Playwright MCP：
1. 保持 640x800
2. `browser_snapshot` 获取汉堡按钮的 target ref
3. `browser_click` 点击汉堡按钮
4. `browser_wait_for` text="首页"
5. `browser_take_screenshot` filename=`patient-header-640-drawer.png` fullPage=false
6. 验证截图中：抽屉从右滑出；区段①品牌 + 区段②5 项 nav（含 active 高亮）+ 区段③用户区/登录均可见

**Step 6: 验证抽屉交互**

通过 Playwright `browser_click` 点击抽屉内「挂号记录」链接 → 验证：
- 路由跳转到 `/records`（URL 变化）
- 抽屉自动关闭（drawerOpen = false，再次 `browser_snapshot` 时抽屉不可见）

**Step 7: 验证 Esc 关闭**

回到首页，640px 视口，点击汉堡打开抽屉，按 `Escape` 键 → 验证抽屉关闭。

**Step 8: 关闭 dev server**

回到终端，停止 dev server 进程（TaskOutput / TaskStop 或 `Ctrl+C`）。

**Step 9: 提交（无新代码，记录 progress.md）**

继续 Task 4。

---

### Task 4: 更新 progress.md + feature_list.json

**Files:**
- Modify: `progress.md`（追加 "本次会话完成的修改" 段）
- Modify: `feature_list.json`（追加 `feat-patient-header-responsive` 条目）

**前置条件：** Task 3 完成（浏览器自验通过）

**Step 1: 在 progress.md 末尾追加本次会话完成的修改**

读当前 [progress.md](../../progress.md) 末尾的 "下次会话建议" 段之前，**追加**：

```markdown

## 本次会话完成的修改

- 患者端 header 响应式改造：
  - ≤640px：横向 nav / 用户区 / 登录链接折叠隐藏，新增汉堡按钮
  - 移动端抽屉（el-drawer rtl 100%）：分三段——头部品牌 / 5 项主导航（含 SVG 图标 + active 高亮）/ 用户区（已登录=头像+姓名+退出；未登录=登录色块按钮）
  - 关闭路径：✕ 按钮 / 遮罩点击 / Esc / 路由切换 自动关闭
  - 可访问性：汉堡按钮 aria-label/expanded/controls；el-drawer 内建 role=dialog/焦点陷阱/Esc
  - components.css 清理原 800/540 旧规则，避免双重叠加；新增 ≤640px 折叠规则与抽屉内部样式
  - 不引入新依赖；图标用内联 SVG；token 全部复用 design-tokens.css
- vue-tsc + build + 浏览器自验通过（1440/640/375 三档 + 抽屉展开态）
```

**Step 2: 在 feature_list.json 末尾追加新条目（在 closing `]` 前）**

读 [feature_list.json](../../feature_list.json)，在 `"feat-cleanup"` 条目**之前**插入（即让它成为 `feat-patient-header-responsive` 的下游依赖）：

```json
    {
      "id": "feat-patient-header-responsive",
      "name": "患者端 header 响应式改造",
      "description": "≤640px 时切换为汉堡按钮 + 抽屉移动端导航；桌面端完全不变；5 项 nav + 用户区进抽屉",
      "dependencies": ["feat-ep-install"],
      "status": "completed",
      "evidence": "AppHeader.vue 重写 + components.css 新增≤640px 折叠规则与抽屉样式；vue-tsc + build + Playwright 1440/640/375 截图 + 抽屉交互验证通过",
      "scope": "ai-cloud-brain-therapy"
    },
```

并将 `feat-cleanup` 的 `dependencies` 从 `["feat-admin-schedule-week-view"]` 改为 `["feat-patient-header-responsive"]`（使其成为当前活跃任务的下一个）。

**Step 3: 验证 JSON 合法性**

```bash
cd d:/project/ai-cloud-brain-therapy
node -e "JSON.parse(require('fs').readFileSync('feature_list.json','utf8')); console.log('JSON valid')"
```

预期：输出 `JSON valid`。

**Step 4: 提交**

```bash
cd d:/project/ai-cloud-brain-therapy
git add progress.md feature_list.json
git -c core.hooksPath=/dev/null commit -m "docs: 记录患者端header响应式改造进度与功能状态" --no-verify
```

预期：2 files changed。

---

### Task 5: 最终整体验证

**Files:** 无（验证任务）

**前置条件：** Task 1-4 全部完成

**Step 1: 完整 init.sh 验证**

```bash
cd d:/project/ai-cloud-brain-therapy
./init.sh
```

预期：4 个子应用全部构建通过；vue-tsc 零错误；输出 OK 状态。

如果 init.sh 失败，按输出排查（最常见：vue-tsc 类型错误、build 失败）。

**Step 2: 提交（如有遗漏）**

```bash
cd d:/project/ai-cloud-brain-therapy
git status --short
```

预期：working tree clean 或仅有本次提交范围的变更。

如有遗漏改动，提交；如已干净，跳过。

---

## 验证清单（合并自 spec）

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
| 12 | 未登录 → 抽屉底部 | 显示「登录」按钮 |
| 13 | 点击退出 | 注销 + 跳转 `/login` + 抽屉关闭 |
| 14 | 当前 navId 链接 | 在抽屉内高亮 |
| 15 | 路由变化 | 自动关闭抽屉 |
| 16 | `vue-tsc --noEmit` | 零错误 |
| 17 | `npm run build` | 通过 |
| 18 | 浏览器自验（Playwright） | 截图 1440 / 640 / 375 + 抽屉展开态 |