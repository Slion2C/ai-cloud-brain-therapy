# 前端代码组织与架构规范

> 本文档定义 AI 智慧云脑诊疗平台的前端代码组织方式、架构分层和开发规范。
> 适用于所有 4 个子应用，各应用遵循统一模式。

---

## 一、项目全景

```
frontend/
├── ai-cloud-brain-therapy/     # 患者端
│   ├── .env                    # 环境变量
│   ├── vite.config.ts
│   ├── tsconfig.json
│   └── src/
├── doctor-workstation/         # 医生工作站
│   ├── .env
│   ├── vite.config.ts
│   ├── tsconfig.json
│   └── src/
├── admin-management/           # 后台管理
│   ├── .env
│   ├── vite.config.ts
│   ├── tsconfig.json
│   └── src/
└── landing-page/               # 落地页（独立设计）
    ├── vite.config.js
    └── src/
```

每个子应用是**独立的 Vue 3 项目**，无 monorepo 工具，各自维护 `node_modules` 和 `package.json`。

---

## 二、目录结构与职责

### 标准目录（3个主力应用通用）

```
src/
├── api/                    # HTTP 请求层
│   ├── client.ts           # 请求核心（含 mock 拦截器）
│   ├── mockHandlers.ts     # Mock 数据处理器注册表
│   └── notificationSocket.ts  # WebSocket 通知
│
├── assets/styles/          # 样式资源
│   ├── design-tokens.css   # OKLCH 设计令牌
│   └── element-overrides.scss  # Element Plus 主题覆盖
│
├── components/             # 通用组件
│   └── AppShell.vue        # 应用壳（侧边栏/顶栏布局）
│
├── composables/            # 组合式函数（API 封装层）
│   ├── useXxx.ts           # 按业务领域拆分
│   └── useDoctorYyy.ts     # 医生端专用
│
├── config/                 # 应用配置
│   └── index.ts            # VITE_USE_MOCK 等环境配置
│
├── mock/                   # Mock 数据文件（纯数据）
│   ├── triage.ts           # 仅被 mockHandlers 引用
│   └── appointment.ts
│
├── router/                 # 路由定义
│   └── index.ts
│
├── types/                  # TypeScript 类型定义
│   ├── index.ts            # 领域模型类型
│   └── router.ts           # RouteMeta 增强
│
├── views/                  # 页面组件
│   ├── XxxView.vue         # 按功能组织
│   └── feature/            # 子目录（患者端用）
│
├── data/                   # Mock 数据（医生端/管理端）
│   └── mockData.js/ts
│
├── App.vue                 # 根组件
├── main.ts                 # 入口文件
└── env.d.ts                # Vite 环境变量类型声明
```

### 核心原则：**单向依赖**

```
View ──────→ composables ──────→ api/client.ts ──────→ mockHandlers.ts（Mock 模式）
  │               │                                       或
  │               │                                 真实 HTTP API（生产模式）
  │               │
  └──────── → types（类型引用）
```

**禁止**：
- View 直接调用 `api/client.ts`
- View 直接引用 `mock/` 或 `data/` 下的数据
- Composable 直接引用 mock 数据（应通过 api/client 获取）

---

## 三、API 调用层

### 架构

```
api/client.ts                    统一的请求入口
  ├── config.useMock = true      → 查找 mockHandlers.ts
  └── config.useMock = false     → 真实 HTTP fetch
```

### client.ts 职责

- 统一的 `apiRequest()` 核心函数
- Token 管理（`getToken` / `saveSession` / `clearSession`）
- Mock 拦截器（`config.useMock` 时查找 handler）
- 401 自动跳转登录

### mockHandlers.ts 注册表

以 `METHOD /path` 为 key 注册处理器：

```typescript
const handlers: Record<string, MockHandler> = {
  'POST /api/patient/login': async (body) => {
    await delay(800)
    return { data: { token: 'mock-token', patient: { id: 1, name: '测试' } } }
  },
  'GET /api/triage/steps': async () => {
    await delay(200)
    return { data: triageSteps }
  },
  'GET /api/exam-result/detail/*': async (params) => {
    // 通配符匹配动态路径
    return { data: { id: '1', result: '正常' } }
  },
}
```

**规则**：
- 精确匹配优先，未命中时走通配符匹配
- 无匹配 handler 时返回 `null` + 控制台警告（不崩溃）
- 添加新 API 端点时，同时注册 mock handler

---

## 四、Composable 层（核心 API 封装）

### 命名规范

```
useAuth.ts             用户认证（登录/登出/Token）
usePatient.ts          患者数据（列表/详情/上下文）
useConsultation.ts     问诊/病历
useOrder.ts            检查/检验订单
usePrescription.ts     处方
usePharmacy.ts         药房
useRecords.ts          病历/处方/检查结果查询
useRegistration.ts     挂号
useHealth.ts           健康建议
useTriage.ts           智能分诊
```

### 代码模式

每个 composable 遵循一致的导出模式：

```typescript
// composables/useXxx.ts
import { ref } from 'vue'
import { getJson, postJson } from '@/api/client'

export function useXxx() {
  // 1. 响应式状态
  const items = ref([])
  const loading = ref(false)

  // 2. 语义化方法（内部调用 api/client）
  async function fetchItems() {
    loading.value = true
    try {
      items.value = await getJson('/api/items')
    } finally {
      loading.value = false
    }
  }

  async function createItem(data: any) {
    return postJson('/api/items', data)
  }

  // 3. 只暴露语义化方法，不暴露 getJson/postJson
  return { items, loading, fetchItems, createItem }
}
```

### 关键约束

- ✅ 只导出语义化方法（`fetchItems`、`submitOrder`）
- ❌ 不导出 `getJson` / `postJson` 等原始 HTTP 方法
- ✅ 内部调用 `api/client.ts`
- ❌ 不直接引用 `mock/` 下的数据
- ✅ 统一使用 `@/api/client` 路径（非相对路径）

---

## 五、View 层规范

### 导入规则

```vue
<script setup lang="ts">
// ✅ 正确：通过 composable 获取数据
import { useAuth } from '@/composables/useAuth'
import { usePatient } from '@/composables/usePatient'
const { user, login } = useAuth()
const { patients, fetchPatients } = usePatient()

// ❌ 禁止：直接调用 HTTP
import { getJson } from '@/api/client'
const data = await getJson('/api/xxx')

// ❌ 禁止：直接引用 mock 数据
import { mockAnalysis } from '@/mock/triage'
</script>
```

### 模板规则

- 使用 Element Plus 组件（`el-table`、`el-button`、`el-dialog` 等）
- 语义化标签 + ARIA 属性
- 统一文案风格

---

## 六、Mock 数据策略

### 切换方式

| 场景 | `.env` 设置 | 效果 |
|------|-------------|------|
| 本地开发 | `VITE_USE_MOCK=true` | 走 mockHandlers，不依赖后端 |
| 联调测试 | `VITE_USE_MOCK=false` | 请求发到 `VITE_API_BASE_URL` |
| 生产构建 | `.env.production` | 真实 API |

### Mock 数据存放

- **`src/mock/`** — 结构化 Mock 数据（仅被 mockHandlers 引用）
- **`src/data/`** — 医生端/管理端的内联 Mock 数据（含业务逻辑）
- **`api/mockHandlers.ts`** — 路径 → Mock 数据映射注册

---

## 七、样式规范

### 设计令牌

使用 OKLCH 色彩空间，定义在 `design-tokens.css`：

```css
:root {
  --bg:      oklch(97.5% 0.006 160);
  --surface: oklch(99% 0.004 160);
  --fg:      oklch(18% 0.015 160);
  --accent:  oklch(54% 0.12 160);
  --border:  oklch(89% 0.007 160);
}
```

### Element Plus 主题覆盖

`element-overrides.scss` 将 OKLCH 令牌映射到 EP CSS 变量：

```scss
:root {
  --el-color-primary: oklch(54% 0.12 160);
  --el-bg-color: oklch(97.5% 0.006 160);
  --el-text-color-primary: oklch(18% 0.015 160);
  --el-border-color: oklch(89% 0.007 160);
}
```

---

## 八、路由规范

### 路由元信息

```typescript
// types/router.ts
declare module 'vue-router' {
  interface RouteMeta {
    layout?: 'blank'       // 无侧边栏布局（登录页等）
    navId?: string         // 侧边栏高亮匹配
    title?: string         // 页面标题
  }
}
```

### 路由注册

```typescript
const routes: RouteRecordRaw[] = [
  { path: '/login', meta: { layout: 'blank' } },
  { path: '/dashboard', meta: { navId: 'dashboard', title: '仪表盘' } },
]
```

---

## 九、TypeScript 规范

### 类型定义

```typescript
// types/index.ts
export interface Patient {
  id: number
  name: string
  age: number
  gender: string
  // ...
}
```

### 已有类型覆盖

| 子应用 | 类型文件 |
|--------|---------|
| ai-cloud-brain-therapy | `src/types/index.ts` + `router.ts` |
| doctor-workstation | `src/types/index.ts` + `router.ts` |
| admin-management | `src/types/index.ts` + `router.ts` |
| landing-page | 无（极简项目，暂不迁移） |

---

## 十、开发工作流

### 启动

```bash
./init.sh                    # 全体验证
cd frontend/xxx && npm run dev  # 单独启动
```

### 新增功能的步骤

1. 确认 `feature_list.json` 中选择的功能
2. 阅读 `docs/PRODUCT.md` 获取设计约束
3. **新增 API 端点 → 先注册 mock handler** → 再写 composable → 最后写 view
4. 运行 `vue-tsc --noEmit` + `npm run build` 验证
5. 更新 `progress.md` 和 `feature_list.json`

### 验证命令

```bash
./init.sh                                         # 完整验证
cd frontend/doctor-workstation && npx vue-tsc --noEmit  # TS 类型检查
cd frontend/doctor-workstation && npm run build   # 构建
```

---

## 十一、文件命名约定

| 类型 | 命名 | 示例 |
|------|------|------|
| View 组件 | PascalCase + `View` 后缀 | `PatientListView.vue` |
| 通用组件 | PascalCase | `AppShell.vue`、`ChatPanel.vue` |
| Composable | camelCase + `use` 前缀 | `useAuth.ts`、`useTriage.ts` |
| Mock 数据 | camelCase | `mockHandlers.ts` |
| 类型文件 | camelCase | `index.ts`、`router.ts` |
| 配置文件 | camelCase | `client.ts`、`config/index.ts` |
