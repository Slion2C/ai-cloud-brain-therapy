# Pinia 轻量展示层 — 实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在 3 个前端应用中引入 Pinia，创建轻量状态管理层，仅管理跨组件共享的展示状态

**Architecture:** 每应用 1～2 个 Pinia Store（Setup Store 语法），接管现有 composable 中的模块级 ref（仅 2 处迁移）。Store = 共享状态 + 全局 UI；Composable = 数据获取逻辑保持不变

**Tech Stack:** Vue 3 Composition API, Pinia, TypeScript strict mode, Vite 5

## Global Constraints

- Pinia 版本：^2.1（最新稳定版）
- Store 语法：仅使用 Setup Store（Composition API 风格），不使用 Options Store
- Store 文件命名：`use<Domain>Store.ts`（PascalCase），Pinia factory 名称与文件名一致
- Store ID：kebab-case 简写（`'app'`、`'context'`）
- 持久化：手动 localStorage（不引入 pinia-plugin-persistedstate）
- 单向依赖：View → Store（读取），Store 不依赖 View
- 禁止 View 层直接修改 store state（必须通过 action）
- TypeScript strict 模式：所有 Store 必须带完整类型标注
- 验证：每个 task 结束时必须 `npx vue-tsc --noEmit` + `npm run build` 通过

---

## 文件结构总览

### 新建文件（4 个）

```
frontend/ai-cloud-brain-therapy/src/stores/useAppStore.ts        # 患者端全局状态
frontend/doctor-workstation/src/stores/useAppStore.ts            # 医生站全局状态
frontend/doctor-workstation/src/stores/useContextStore.ts        # 医生站上下文（currentRole）
frontend/admin-management/src/stores/useAppStore.ts              # 管理端预留
```

### 修改文件（5 个）

```
frontend/ai-cloud-brain-therapy/src/main.ts                     # + 注册 Pinia
frontend/doctor-workstation/src/main.ts                          # + 注册 Pinia
frontend/admin-management/src/main.ts                            # + 注册 Pinia
frontend/ai-cloud-brain-therapy/src/composables/useAuth.ts       # 模块级 ref → Pinia
frontend/doctor-workstation/src/composables/useRole.ts           # currentRole → Pinia
```

### 无需修改

```
前端其他 28+ composable（全部页面级数据获取，保持不动）
```

---

### Task 1: 基础设施 — 安装 Pinia 并注册到 3 个应用

**Files:**
- Modify: `frontend/ai-cloud-brain-therapy/src/main.ts:1-17`
- Modify: `frontend/doctor-workstation/src/main.ts:1-12`
- Modify: `frontend/admin-management/src/main.ts:1-12`

**Interfaces:**
- Consumes: (none — this is the foundation task)
- Produces: Pinia is globally available via `app.use(createPinia())` in all 3 apps

- [ ] **Step 1: 3 个应用分别安装 pinia**

Run:

```bash
cd frontend/ai-cloud-brain-therapy && npm install pinia@^2
cd frontend/doctor-workstation && npm install pinia@^2
cd frontend/admin-management && npm install pinia@^2
```

Expected: Each install adds `"pinia": "^2.x.y"` to `dependencies` in package.json

- [ ] **Step 2: 患者端 main.ts 注册 Pinia**

Edit `frontend/ai-cloud-brain-therapy/src/main.ts`:

```typescript
import { createApp } from 'vue'
import { createPinia } from 'pinia'     // ← 新增
import App from './App.vue'
import router from './router'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import animate from './directives/animate'
import './assets/styles/design-tokens.css'
import './assets/styles/base.css'
import './assets/styles/components.css'
import './assets/styles/transitions.css'
import './assets/styles/element-overrides.scss'

const app = createApp(App)
app.use(createPinia())                  // ← 新增（必须在 app.mount 之前）
app.directive('animate', animate)
app.use(router)
app.use(ElementPlus)
app.mount('#app')
```

- [ ] **Step 3: 医生站 main.ts 注册 Pinia**

Edit `frontend/doctor-workstation/src/main.ts`:

```typescript
import { createApp } from 'vue'
import { createPinia } from 'pinia'     // ← 新增
import App from './App.vue'
import router from './router'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import './assets/styles/design-tokens.css'
import './assets/styles/element-overrides.scss'

const app = createApp(App)
app.use(createPinia())                  // ← 新增
app.use(router)
app.use(ElementPlus)
app.mount('#app')
```

- [ ] **Step 4: 管理端 main.ts 注册 Pinia**

Edit `frontend/admin-management/src/main.ts`:

```typescript
import { createApp } from 'vue'
import { createPinia } from 'pinia'     // ← 新增
import App from './App.vue'
import router from './router'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import './assets/styles/design-tokens.css'
import './assets/styles/element-overrides.scss'

const app = createApp(App)
app.use(createPinia())                  // ← 新增
app.use(router)
app.use(ElementPlus)
app.mount('#app')
```

- [ ] **Step 5: 3 个应用创建 stores/ 目录**

Run:

```bash
mkdir -p frontend/ai-cloud-brain-therapy/src/stores
mkdir -p frontend/doctor-workstation/src/stores
mkdir -p frontend/admin-management/src/stores
```

- [ ] **Step 6: 运行验证 — 确认 Pinia 安装正确、类型和构建通过**

Run:

```bash
cd frontend/ai-cloud-brain-therapy && npx vue-tsc --noEmit && npm run build
cd frontend/doctor-workstation && npx vue-tsc --noEmit && npm run build
cd frontend/admin-management && npx vue-tsc --noEmit && npm run build
```

Expected: All 3 apps pass type-check and build with zero errors.

- [ ] **Step 7: Commit**

```bash
git add frontend/*/src/main.ts frontend/*/src/stores/ frontend/*/package.json frontend/*/package-lock.json
git commit -m "feat: install pinia and register in all 3 frontend apps"
```

---

### Task 2: 患者端 — 创建 useAppStore

**Files:**
- Create: `frontend/ai-cloud-brain-therapy/src/stores/useAppStore.ts`

**Interfaces:**
- Consumes: `PatientInfo` type from `@/types`
- Produces: `useAppStore()` with `{ isLoggedIn, currentUser, sidebarCollapsed, globalLoading, unreadCount, userName, isAuthenticated, setUser, toggleSidebar, logout, hydrate }`

- [ ] **Step 1: 创建患者端 useAppStore.ts**

Write `frontend/ai-cloud-brain-therapy/src/stores/useAppStore.ts`:

```typescript
import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { useRouter } from 'vue-router'
import { clearSession } from '@/api/client'
import type { PatientInfo } from '@/types'

export const useAppStore = defineStore('app', () => {
  // ─── State ───
  const isLoggedIn = ref(false)
  const currentUser = ref<PatientInfo | null>(null)
  const sidebarCollapsed = ref(false)
  const globalLoading = ref(false)
  const unreadCount = ref(0)

  // ─── Getters ───
  const userName = computed(() => currentUser.value?.name ?? '')
  const isAuthenticated = computed(() => isLoggedIn.value && currentUser.value !== null)

  // ─── Actions ───
  function setUser(user: PatientInfo | null) {
    currentUser.value = user
    isLoggedIn.value = user !== null
    if (user) {
      localStorage.setItem('patientInfo', JSON.stringify(user))
    } else {
      localStorage.removeItem('patientInfo')
    }
  }

  function toggleSidebar() {
    sidebarCollapsed.value = !sidebarCollapsed.value
  }

  function logout() {
    setUser(null)
    clearSession()
    localStorage.removeItem('patientInfo')
    const router = useRouter()
    router.push('/login')
  }

  function hydrate() {
    const raw = localStorage.getItem('patientInfo')
    if (raw) {
      try {
        const patient = JSON.parse(raw) as PatientInfo
        setUser(patient)
      } catch {
        // ignore corrupt localStorage data
      }
    }
  }

  function setUnreadCount(count: number) {
    unreadCount.value = count
  }

  return {
    isLoggedIn,
    currentUser,
    sidebarCollapsed,
    globalLoading,
    unreadCount,
    userName,
    isAuthenticated,
    setUser,
    toggleSidebar,
    logout,
    hydrate,
    setUnreadCount,
  }
})
```

Note: The store stores `patientInfo` under the same localStorage key (`patientInfo`) as the original `useAuth` to maintain backward compatibility during the transition.

- [ ] **Step 2: 验证 — 类型检查通过**

Run:

```bash
cd frontend/ai-cloud-brain-therapy && npx vue-tsc --noEmit
```

Expected: No type errors. (Store has no consumers yet, so build may warn about tree-shaking but should pass.)

- [ ] **Step 3: Commit**

```bash
git add frontend/ai-cloud-brain-therapy/src/stores/useAppStore.ts
git commit -m "feat(patient): create useAppStore for global auth and UI state"
```

---

### Task 3: 医生工作站 — 创建 useAppStore + useContextStore

**Files:**
- Create: `frontend/doctor-workstation/src/stores/useAppStore.ts`
- Create: `frontend/doctor-workstation/src/stores/useContextStore.ts`

**Interfaces:**
- Consumes: `DoctorInfo`, `RoleId` types from `@/types`
- Produces: `useAppStore()` (same shape as patient side but with DoctorInfo), `useContextStore()` with `{ currentRole, setRole }`

- [ ] **Step 1: 创建医生站 useAppStore.ts**

Write `frontend/doctor-workstation/src/stores/useAppStore.ts`:

```typescript
import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { useRouter } from 'vue-router'
import { clearSession } from '@/api/client'
import type { DoctorInfo } from '@/types'

export const useAppStore = defineStore('app', () => {
  // ─── State ───
  const isLoggedIn = ref(false)
  const currentUser = ref<DoctorInfo | null>(null)
  const sidebarCollapsed = ref(false)
  const globalLoading = ref(false)

  // ─── Getters ───
  const userName = computed(() => currentUser.value?.name ?? '')
  const isAuthenticated = computed(() => isLoggedIn.value && currentUser.value !== null)

  // ─── Actions ───
  function setUser(user: DoctorInfo | null) {
    currentUser.value = user
    isLoggedIn.value = user !== null
    if (user) {
      localStorage.setItem('doctorInfo', JSON.stringify(user))
    } else {
      localStorage.removeItem('doctorInfo')
    }
  }

  function toggleSidebar() {
    sidebarCollapsed.value = !sidebarCollapsed.value
  }

  function logout() {
    setUser(null)
    clearSession()
    localStorage.removeItem('doctorInfo')
    localStorage.removeItem('doctorRoleId')
    const router = useRouter()
    router.push('/login')
  }

  function hydrate() {
    const raw = localStorage.getItem('doctorInfo')
    if (raw) {
      try {
        const doctor = JSON.parse(raw) as DoctorInfo
        setUser(doctor)
      } catch {
        // ignore corrupt localStorage data
      }
    }
  }

  return {
    isLoggedIn,
    currentUser,
    sidebarCollapsed,
    globalLoading,
    userName,
    isAuthenticated,
    setUser,
    toggleSidebar,
    logout,
    hydrate,
  }
})
```

- [ ] **Step 2: 创建医生站 useContextStore.ts**

Write `frontend/doctor-workstation/src/stores/useContextStore.ts`:

```typescript
import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import type { RoleId, RoleDefinition } from '@/types'

export const ROLES: RoleDefinition[] = [
  { id: 'doctor', label: '门诊医生' },
  { id: 'exam', label: '检查医生' },
  { id: 'lab', label: '检验医生' },
  { id: 'pharmacy', label: '药房管理员' },
]

export const ROLE_LABEL_MAP: Record<RoleId, string> = {
  doctor: '门诊医生',
  exam: '检查医生',
  lab: '检验医生',
  pharmacy: '药房管理员',
}

export const ROLE_SHORT_LABEL: Record<string, string> = {
  doctor: '门诊',
  exam: '检查',
  lab: '检验',
  pharmacy: '药房',
}

export const useContextStore = defineStore('context', () => {
  // ─── State ───
  const currentRole = ref<RoleId>(
    (localStorage.getItem('doctorRoleId') as RoleId) || 'doctor'
  )

  // ─── Getters ───
  const roleLabel = computed(() => {
    const role = ROLES.find(item => item.id === currentRole.value)
    return role ? role.label : '门诊医生'
  })

  // ─── Actions ───
  function setRole(roleId: RoleId) {
    if (ROLES.find(role => role.id === roleId)) {
      currentRole.value = roleId
      localStorage.setItem('doctorRoleId', roleId)
    }
  }

  function isRole(roleId: RoleId): boolean {
    return currentRole.value === roleId
  }

  function isOneOf(...roleIds: RoleId[]): boolean {
    return roleIds.includes(currentRole.value)
  }

  return {
    currentRole,
    roleLabel,
    setRole,
    isRole,
    isOneOf,
  }
})
```

- [ ] **Step 3: 验证 — 类型检查通过**

Run:

```bash
cd frontend/doctor-workstation && npx vue-tsc --noEmit
```

Expected: No type errors.

- [ ] **Step 4: Commit**

```bash
git add frontend/doctor-workstation/src/stores/useAppStore.ts frontend/doctor-workstation/src/stores/useContextStore.ts
git commit -m "feat(doctor): create useAppStore and useContextStore for global state"
```

---

### Task 4: 后台管理 — 创建 useAppStore 骨架

**Files:**
- Create: `frontend/admin-management/src/stores/useAppStore.ts`

**Interfaces:**
- Consumes: (none — skeleton for future admin auth)
- Produces: `useAppStore()` with minimal `{ globalLoading, sidebarCollapsed, toggleSidebar }`

- [ ] **Step 1: 创建管理端 useAppStore.ts**

Write `frontend/admin-management/src/stores/useAppStore.ts`:

```typescript
import { defineStore } from 'pinia'
import { ref } from 'vue'

export const useAppStore = defineStore('app', () => {
  // ─── State ───
  const sidebarCollapsed = ref(false)
  const globalLoading = ref(false)

  // ─── Actions ───
  function toggleSidebar() {
    sidebarCollapsed.value = !sidebarCollapsed.value
  }

  function setGlobalLoading(loading: boolean) {
    globalLoading.value = loading
  }

  return {
    sidebarCollapsed,
    globalLoading,
    toggleSidebar,
    setGlobalLoading,
  }
})
```

- [ ] **Step 2: 验证 — 类型检查通过**

Run:

```bash
cd frontend/admin-management && npx vue-tsc --noEmit
```

Expected: No type errors.

- [ ] **Step 3: Commit**

```bash
git add frontend/admin-management/src/stores/useAppStore.ts
git commit -m "feat(admin): create useAppStore skeleton for global UI state"
```

---

### Task 5: 患者端 — useAuth.ts 迁移到 Pinia

**Files:**
- Modify: `frontend/ai-cloud-brain-therapy/src/composables/useAuth.ts` (remove module-level refs, keep API methods)

**Interfaces:**
- Consumes: `useAppStore()` from Task 2 — calls `appStore.setUser()` on login/logout
- Produces: Updated `useAuth()` — no longer exports `isLoggedIn`/`currentUser` (those come from store now)

- [ ] **Step 1: 改造 useAuth.ts**

Edit `frontend/ai-cloud-brain-therapy/src/composables/useAuth.ts`:

Remove the 3 module-level ref declarations and the event listener:

```diff
- import { ref } from 'vue'
  import type { PatientInfo, LoginResponse, NotificationListResponse, MarkNotificationReadResponse } from '@/types'
  import { getPatientToken, savePatientSession, clearPatientSession, postJson, getJson, apiRequest } from '@/api/client'
+ import { useAppStore } from '@/stores/useAppStore'

- const isLoggedIn = ref(Boolean(getPatientToken()))
- const currentUser = ref<PatientInfo | null>(loadUser())
-
- function loadUser(): PatientInfo | null {
-   const raw = localStorage.getItem('patientInfo')
-   if (!raw) return null
-   try {
-     const patient = JSON.parse(raw) as PatientInfo
-     return patient
-   } catch { return null }
- }
-
- function refreshAuthState() {
-   isLoggedIn.value = Boolean(getPatientToken())
-   currentUser.value = loadUser()
- }
-
- if (typeof window !== 'undefined') {
-   window.addEventListener('patient-session-changed', refreshAuthState)
- }
```

Update the `login` method to write to Pinia store:

```diff
  async function login(data: Record<string, any>): Promise<LoginResponse> {
    const loginData = await postJson('/api/patient/login', data)
    savePatientSession(loginData)
+   const appStore = useAppStore()
+   appStore.setUser(loginData.patient)
    return loginData
  }
```

Update the `logout` function to clear Pinia store state:

```diff
  function logout() {
    clearPatientSession()
-   refreshAuthState()
+   const appStore = useAppStore()
+   appStore.setUser(null)
  }
```

Make `useAppStore()` call available to all functions by adding it at the top of the `useAuth()` function scope:

The final file should look like:

```typescript
import type { PatientInfo, LoginResponse, NotificationListResponse, MarkNotificationReadResponse } from '@/types'
import { getPatientToken, savePatientSession, clearPatientSession, postJson, getJson, apiRequest } from '@/api/client'
import { useAppStore } from '@/stores/useAppStore'

export function useAuth() {
  const appStore = useAppStore()

  function logout() {
    clearPatientSession()
    appStore.setUser(null)
  }

  async function sendCaptcha(phone: string) {
    const res = await postJson('/api/auth/captcha/send', { phone })
    return res.captchaToken as string
  }

  async function login(data: Record<string, any>): Promise<LoginResponse> {
    const loginData = await postJson('/api/patient/login', data)
    savePatientSession(loginData)
    appStore.setUser(loginData.patient)
    return loginData
  }

  async function register(data: Record<string, any>) {
    return postJson('/api/patient/register', data)
  }

  async function getPatientInfo(): Promise<PatientInfo> {
    return getJson('/api/patient/info')
  }

  async function updatePatientInfo(data: Partial<PatientInfo>) {
    return apiRequest('/api/patient/info', { method: 'PUT', body: JSON.stringify(data) })
  }

  async function fetchNotifications(): Promise<NotificationListResponse> {
    return getJson('/api/notifications')
  }

  async function markNotificationRead(notificationId: string | number): Promise<MarkNotificationReadResponse> {
    return apiRequest(`/api/notifications/${encodeURIComponent(notificationId)}/read`, { method: 'POST' })
  }

  return {
    logout,
    sendCaptcha, login, register,
    getPatientInfo, updatePatientInfo,
    fetchNotifications, markNotificationRead,
    getPatientToken,
  }
}
```

Note: The module-level `isLoggedIn`/`currentUser` refs are removed. Views that previously imported them should now use `useAppStore().isLoggedIn` / `useAppStore().currentUser`.

- [ ] **Step 2: 验证 — 类型检查通过**

Run:

```bash
cd frontend/ai-cloud-brain-therapy && npx vue-tsc --noEmit
```

Expected: No type errors.

- [ ] **Step 3: 排查哪些 View 引用了 useAuth 的 isLoggedIn/currentUser**

Run:

```bash
cd frontend/ai-cloud-brain-therapy && grep -rn "isLoggedIn\|currentUser" src/views/ src/components/ --include="*.vue"
```

For each hit, the view needs to be updated from:
```typescript
const { isLoggedIn, currentUser } = useAuth()
```
to:
```typescript
const appStore = useAppStore()
// then use: appStore.isLoggedIn, appStore.currentUser
```

Apply these changes to each affected view file. Common candidates include:

- `AppHeader.vue` (navigation bar — shows login/logout state)
- `App.vue` (root — may check auth state)
- Any view that guards rendering based on login status

- [ ] **Step 4: 验证 — 完整构建通过**

Run:

```bash
cd frontend/ai-cloud-brain-therapy && npx vue-tsc --noEmit && npm run build
```

Expected: Build passes with zero errors.

- [ ] **Step 5: Commit**

```bash
git add frontend/ai-cloud-brain-therapy/src/composables/useAuth.ts
# plus any view files modified in Step 3
git commit -m "refactor(patient): migrate useAuth module-level refs to Pinia store"
```

---

### Task 6: 医生工作站 — useRole.ts 迁移到 Pinia

**Files:**
- Modify: `frontend/doctor-workstation/src/composables/useRole.ts`

**Interfaces:**
- Consumes: `useContextStore()` from Task 3 — `currentRole`, `setRole`, `isRole`, `isOneOf`
- Produces: Updated `useRole()` — delegates role state to Pinia store, keeps `ROLES`/`roleLabel` as utility exports

- [ ] **Step 1: 改造 useRole.ts**

Edit `frontend/doctor-workstation/src/composables/useRole.ts`:

Replace the entire file content with:

```typescript
import { computed } from 'vue'
import { useContextStore, ROLES } from '@/stores/useContextStore'
import type { RoleId } from '@/types'

// Re-export constants so existing import paths still work
export { ROLES }

export function useRole() {
  const contextStore = useContextStore()

  const currentRole = computed(() => contextStore.currentRole)
  const roleLabel = computed(() => contextStore.roleLabel)
  const isRole = (roleId: RoleId): boolean => contextStore.isRole(roleId)
  const isOneOf = (...roleIds: RoleId[]): boolean => contextStore.isOneOf(...roleIds)

  return {
    currentRole,
    ROLES,
    roleLabel,
    setRole: contextStore.setRole,
    isRole,
    isOneOf,
  }
}
```

- [ ] **Step 2: 验证 — 类型检查通过**

Run:

```bash
cd frontend/doctor-workstation && npx vue-tsc --noEmit
```

Expected: No type errors.

- [ ] **Step 3: 排查哪些 View 引用了 useRole 并确保兼容**

Run:

```bash
cd frontend/doctor-workstation && grep -rn "useRole" src/views/ src/components/ --include="*.vue"
```

Verify that all consumers destructure `currentRole` from `useRole()` — they should still work since `currentRole` is now a `computed()` ref (same interface as before).

- [ ] **Step 4: 验证 — 完整构建通过**

Run:

```bash
cd frontend/doctor-workstation && npx vue-tsc --noEmit && npm run build
```

Expected: Build passes with zero errors.

- [ ] **Step 5: Commit**

```bash
git add frontend/doctor-workstation/src/composables/useRole.ts
git commit -m "refactor(doctor): migrate useRole currentRole to Pinia useContextStore"
```

---

### Task 7: 最终验证 — 全端构建 + hydrate 初始化

**Files:**
- Modify: (check and fix any remaining view-level issues)

- [ ] **Step 1: 3 个应用全部类型检查和构建**

Run:

```bash
cd frontend/ai-cloud-brain-therapy && npx vue-tsc --noEmit
cd frontend/doctor-workstation && npx vue-tsc --noEmit
cd frontend/admin-management && npx vue-tsc --noEmit
cd frontend/ai-cloud-brain-therapy && npm run build
cd frontend/doctor-workstation && npm run build
cd frontend/admin-management && npm run build
```

Expected: All 3 apps pass type-check and build with zero errors.

- [ ] **Step 2: 确认 hydrate 初始化逻辑**

In `frontend/ai-cloud-brain-therapy/src/App.vue`, add a call to hydrate the store on app startup:

```typescript
<script setup lang="ts">
import { useAppStore } from '@/stores/useAppStore'

const appStore = useAppStore()
appStore.hydrate()  // ← restore session from localStorage
</script>
```

In `frontend/doctor-workstation/src/App.vue`:

```typescript
<script setup lang="ts">
import { useAppStore } from '@/stores/useAppStore'

const appStore = useAppStore()
appStore.hydrate()  // ← restore doctor session from localStorage
</script>
```

- [ ] **Step 3: 运行完整验证**

Run:

```bash
cd frontend/ai-cloud-brain-therapy && npx vue-tsc --noEmit && npm run build
cd frontend/doctor-workstation && npx vue-tsc --noEmit && npm run build
cd frontend/admin-management && npx vue-tsc --noEmit && npm run build
```

Expected: All 3 apps pass.

- [ ] **Step 4: 最终 Commit**

```bash
git add -A
git commit -m "feat: finalize Pinia integration — hydrate stores at app startup"
```
