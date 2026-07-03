# Pinia 轻量展示层状态管理方案

> 日期：2026-07-03
> 状态：设计稿
> 关联：docs/FRONTEND-ARCHITECTURE.md, feature_list.json

---

## 1. 背景与目标

AI 智慧云脑诊疗平台现有 3 个主力前端应用（患者端、医生工作站、后台管理），共约 30 个 composable 用于状态管理。当前项目已引入 Pinia 作为状态管理库，需要制定一套与技术架构一致、与现有 composable 模式兼容的 Pinia 应用方案。

**核心定位**：Pinia 作为**轻量展示层**，仅管理跨组件共享的交付/展示状态；数据获取逻辑继续由 composable 负责。

### 1.1 现状分析

| 维度 | 当前状况 |
|------|---------|
| Pinia 使用 | 尚未在任何应用中使用 |
| 跨组件共享状态 | 仅 2 处真正需要：患者端 `useAuth.isLoggedIn/currentUser`（模块级 ref）、医生站 `useRole.currentRole`（模块级 ref） |
| 其他 composable | 28+ 个均为页面级数据获取或无状态 API 包装器 |
| provide/inject | 未使用 |

### 1.2 设计原则

- **最少侵入**：Pinia 仅补充 composable 做不到的跨组件共享能力
- **渐进采用**：视图代码可逐个文件、逐步切换到 Pinia
- **职责清晰**：Store = 共享状态 + 全局 UI；Composable = 数据获取 + 业务逻辑
- **按应用隔离**：3 个应用各自独立维护 store，互不共享

---

## 2. 架构设计

### 2.1 整体分层

```
View 层 ────→ Composable 层（数据获取）────→ api/client（HTTP/Mock）
   │
   └────→ Pinia Store（共享展示状态）
              ├─ useAppStore       # 用户会话 + 全局 UI 状态
              └─ useContextStore   # 选中上下文（按需）
```

### 2.2 职责边界

| 状态类别 | 归属 | 原因 |
|---------|------|------|
| 当前用户会话（token / userInfo） | Pinia useAppStore | 跨页面/跨组件共享 |
| 当前角色切换（医生站） | Pinia useContextStore | 影响全局 UI 布局 |
| 应用级 UI（sidebar、主题） | Pinia useAppStore | 全局性展示状态 |
| 全局通知/待办数量 | Pinia useAppStore | 头部导航需跨页面展示 |
| 当前选中的患者/科室 | Pinia useContextStore | 跨页面保持上下文 |
| 页面列表数据（items + loading） | Composable | 页面级，无需共享 |
| 表单提交/API 调用 | Composable | 一次性操作，无需状态管理 |
| 纯计算/格式化逻辑 | Composable | 无状态工具函数 |

### 2.3 目录结构

```
frontend/<app>/src/
├── stores/                  # ← 新增
│   ├── useAppStore.ts       # 全局状态（必须）
│   └── useContextStore.ts   # 上下文状态（按需）
├── composables/             # 保持不动
├── api/
├── views/
└── ...
```

---

## 3. Store 定义规范

### 3.1 useAppStore（3 应用通用模式）

使用 Pinia 的 Setup Store 语法（Composition API 风格），与项目现有代码风格一致：

```typescript
// frontend/<app>/src/stores/useAppStore.ts
import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { useRouter } from 'vue-router'
import { clearSession } from '@/api/client'
import type { UserType } from '@/types'

export const useAppStore = defineStore('app', () => {
  // ─── State ───
  const isLoggedIn = ref(false)
  const currentUser = ref<UserType | null>(null)
  const sidebarCollapsed = ref(false)
  const globalLoading = ref(false)
  const unreadCount = ref(0)

  // ─── Getters ───
  const userName = computed(() => currentUser.value?.name ?? '')
  const isAuthenticated = computed(() => isLoggedIn.value && !!currentUser.value)

  // ─── Actions ───
  function setUser(user: UserType | null) {
    currentUser.value = user
    isLoggedIn.value = user !== null
    if (user) localStorage.setItem('userInfo', JSON.stringify(user))
    else localStorage.removeItem('userInfo')
  }

  function toggleSidebar() {
    sidebarCollapsed.value = !sidebarCollapsed.value
  }

  function logout() {
    setUser(null)
    clearSession()
    const router = useRouter()
    router.push('/login')
  }

  function hydrate() {
    const raw = localStorage.getItem('userInfo')
    if (raw) {
      try { setUser(JSON.parse(raw)) } catch { /* ignore corrupt data */ }
    }
  }

  return {
    isLoggedIn, currentUser, sidebarCollapsed, globalLoading, unreadCount,
    userName, isAuthenticated,
    setUser, toggleSidebar, logout, hydrate,
  }
})
```

**命名规则**：
- Store 文件：`use<Domain>Store.ts`（PascalCase + `Store` 后缀）
- Pinia factory：`use<Domain>Store` 与文件名一致
- Store ID：kebab-case 简写（`'app'`、`'context'`）

### 3.2 各应用 Store 清单

| 应用 | Store 文件 | 对标替换 |
|------|-----------|---------|
| ai-cloud-brain-therapy | `stores/useAppStore.ts` | 接管 `useAuth.ts` 的 `isLoggedIn/currentUser` |
| doctor-workstation | `stores/useAppStore.ts` + `stores/useContextStore.ts` | 接管 `useRole.ts` 的 `currentRole` |
| admin-management | `stores/useAppStore.ts` | 预留，当前无全局状态需迁移 |

---

## 4. Composable 改造指南

### 4.1 患者端 useAuth.ts → 混合模式

保持原文件作为 API 包装层，模块级 ref 改为调用 Pinia store：

```typescript
// composables/useAuth.ts 改造后
import { useAppStore } from '@/stores/useAppStore'

export function useAuth() {
  const appStore = useAppStore()

  async function login(data: Record<string, any>) {
    const loginData = await postJson('/api/patient/login', data)
    savePatientSession(loginData)
    appStore.setUser(loginData.patient)   // ← 写入 Pinia store
    return loginData
  }

  async function logout() {
    clearPatientSession()
    appStore.setUser(null)               // ← 写入 Pinia store
  }

  // 纯 API 方法保持不动
  async function sendCaptcha(phone: string) { ... }
  async function register(data: any) { ... }

  return { login, logout, sendCaptcha, register,
           getPatientInfo, updatePatientInfo,
           fetchNotifications, markNotificationRead }
}
```

### 4.2 医生站 useRole.ts → 缩减为工具模块

```typescript
// composables/useRole.ts 改造后
import { useContextStore } from '@/stores/useContextStore'

export const ROLES = [
  { value: '门诊医生', color: 'var(--accent)' },
  { value: '检查医生', color: 'var(--orange)' },
  { value: '检验医生', color: 'var(--purple)' },
  { value: '药房医生', color: 'var(--green)' },
] as const

export const roleLabel: Record<string, string> = {
  '门诊医生': '门诊',
  '检查医生': '检查',
  '检验医生': '检验',
  '药房医生': '药房',
}

export function useRole() {
  const contextStore = useContextStore()
  // currentRole 已迁移到 useContextStore
  return {
    currentRole: computed(() => contextStore.currentRole),
    setRole: contextStore.setRole,
    ROLES, roleLabel,
  }
}
```

### 4.3 后台管理 → 保持不动

全部 14 个 composable 均为页面级实例 ref，无需任何迁移。

---

## 5. View 层使用规范

### 5.1 标准使用模式

```vue
<script setup lang="ts">
import { useAppStore } from '@/stores/useAppStore'
import { usePatient } from '@/composables/usePatient'   // 数据获取照常

const appStore = useAppStore()
const { patients, fetchPatients } = usePatient()

// 读取共享状态
const isLoggedIn = computed(() => appStore.isLoggedIn)

// 调用 store action
function handleLogout() { appStore.logout() }
</script>
```

### 5.2 导入规则

- **Pinia store**：通过 `@/stores/useXxxStore` 路径引用
- **Composable**：通过 `@/composables/useXxx` 路径引用
- ❌ 禁止 View 层直接修改 store state（必须通过 action）
- ❌ 禁止 store 内引用 view 组件

---

## 6. 安装与配置

### 6.1 安装 Pinia

```bash
# 3 个主力应用分别安装
cd frontend/ai-cloud-brain-therapy && npm install pinia
cd frontend/doctor-workstation && npm install pinia
cd frontend/admin-management && npm install pinia
```

### 6.2 注册 Pinia

```typescript
// frontend/<app>/src/main.ts
import { createPinia } from 'pinia'

const app = createApp(App)
app.use(createPinia())    // ← 注册
app.mount('#app')
```

---

## 7. 迁移计划

### Phase 1：基础设施（1 天）
- [ ] 3 个应用分别安装 pinia
- [ ] 3 个应用的 main.ts 注册 createPinia()
- [ ] 创建目录 `stores/` + `.gitkeep`

### Phase 2：核心 Store 创建（1 天）
- [ ] 患者端：创建 `useAppStore.ts`（isLoggedIn / currentUser / sidebarCollapsed / hydrate）
- [ ] 医生站：创建 `useAppStore.ts` + `useContextStore.ts`（currentRole）
- [ ] 管理端：创建 `useAppStore.ts`（预留骨架）
- [ ] 验证：`npx vue-tsc --noEmit` 通过 + `npm run build` 通过

### Phase 3：Composable 改造（1 天）
- [ ] 患者端 `useAuth.ts`：移除模块级 ref，改为调用 `appStore.setUser()`
- [ ] 医生站 `useRole.ts`：将 `currentRole` 迁移到 `useContextStore`

### Phase 4：视图验证（0.5 天）
- [ ] 逐一检查引用 `isLoggedIn/currentUser/currentRole` 的 View，确认正常工作
- [ ] 验证 mock 模式下登录/登出流程

---

## 8. 与现有架构的兼容性

| 现有规范 | Pinia 方案 | 兼容性 |
|---------|-----------|--------|
| 单向依赖（View → composable → api/client） | View → store + composable | ✅ View 读取 store 不违反单向原则 |
| Composable 封装 API 调用 | 不变 | ✅ |
| Mock 模式切换（VITE_USE_MOCK） | 不变 | ✅ |
| Element Plus UI 组件 | 不变 | ✅ |
| TypeScript strict 模式 | `defineStore` 天然类型安全 | ✅ |
| 设计令牌系统 | 不变 | ✅ |

---

## 9. 设计决策记录

| 决策 | 选择 | 理由 |
|------|------|------|
| Store 语法 | Setup Store（Composition API） | 与项目现有 `<script setup>` 风格一致，更好的 TS 推断 |
| Store 粒度 | 大 Store 聚合（每应用 1～2 个） | 用户偏好，当前仅 2 处共享状态需要迁移 |
| 替代 composable 范围 | 仅迁移模块级 ref | 页面级数据获取保持 composable 模式 |
| 持久化策略 | 手动 localStorage（无 pinia-plugin-persistedstate） | 减少依赖，Store 自行管理 hydrate/logout |
| 目录位置 | 每个应用独立 `stores/` | 保持应用间隔离，不建共享 store 包 |
