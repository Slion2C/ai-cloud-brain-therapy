# Plan 1: 管理端核心缺失页面实现计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 补齐管理端核心 API 对应的 7 个缺失前端页面（管理员账号、检查项目、检验项目、通知模板、通知审计、Prompt 模板、规则库）

**Architecture:** 遵循现有管理端模式——`types/index.ts` 定义接口，`data/mockData.ts` 提供 mock 数据，`views/` 创建视图组件（Element Plus 表格+弹窗），`router/` 注册路由，`AdminShell.vue` 添加导航项。每个页面独立 CRUD，视图直接引用 mock 数据。

**Tech Stack:** Vue 3 + Composition API + `<script setup>`、Element Plus (el-table/el-form/el-dialog/el-tag/el-button)、TypeScript、Vite 5

## Global Constraints

- 所有新页面使用 Element Plus 组件（el-table, el-form, el-dialog, el-tag, el-button, el-input, el-select, el-switch）
- 遵循现有设计令牌系统（design-tokens.css），不引入自定义颜色
- mock 数据放在 `src/data/mockData.ts`，类型声明放在 `src/data/mockData.d.ts`
- 路由 meta 使用 `navId` + `title` 字段，`navId` 必须与 AdminShell 中的 id 匹配
- 视图统一加载在 AdminShell 内（不设置 `layout: 'blank'`）
- 标签使用中文：启用/禁用（status），操作按钮文字全文显示

---

### Task 1: 管理员账号管理页面

**Files:**
- Modify: `frontend/admin-management/src/types/index.ts` (添加 AdminAccount 接口)
- Modify: `frontend/admin-management/src/data/mockData.ts` (添加 mock 数据)
- Modify: `frontend/admin-management/src/data/mockData.d.ts` (添加类型声明)
- Create: `frontend/admin-management/src/views/AdminAccountsView.vue`
- Modify: `frontend/admin-management/src/router/index.ts` (添加路由)
- Modify: `frontend/admin-management/src/components/AdminShell.vue` (添加导航项)

**Interfaces:**
- Consumes: 现有 `AdminShell` 导航模式、`router/index.ts` 路由注册模式
- Produces: `AdminAccount` 类型、`mockAdminAccounts` 数据、`AdminAccountsView` 视图组件、`/admin-accounts` 路由、`admin-accounts` nav 项

- [ ] **Step 1: 在 types/index.ts 添加 AdminAccount 接口**

在文件末尾添加：
```typescript
// 管理员账号（管理端登录账号）
export interface AdminAccount {
  id: number
  name: string
  account: string
  role: string
  phone: string
  email: string
  lastLoginAt: string
  status: 'active' | 'inactive'
  createdAt: string
}
```

- [ ] **Step 2: 在 mockData.ts 添加管理员账号 mock 数据**

在文件末尾 `// ─── 系统配置数据 ───` 块之前添加：
```typescript
// ─── 管理员账号数据 ───
export const mockAdminAccounts = [
  { id: 1, name: '张伟', account: 'zhangwei', role: '超级管理员', phone: '138****0001', email: 'zhangwei@cloudbrain.com', lastLoginAt: '2026-06-25 08:30', status: 'active', createdAt: '2026-01-15' },
  { id: 2, name: '李娜', account: 'lina', role: '系统管理员', phone: '138****0002', email: 'lina@cloudbrain.com', lastLoginAt: '2026-06-24 16:20', status: 'active', createdAt: '2026-01-15' },
  { id: 3, name: '王强', account: 'wangqiang', role: '运营管理员', phone: '138****0003', email: 'wangqiang@cloudbrain.com', lastLoginAt: '2026-06-25 09:10', status: 'active', createdAt: '2026-02-20' },
  { id: 4, name: '赵敏', account: 'zhaomin', role: '运营管理员', phone: '138****0004', email: 'zhaomin@cloudbrain.com', lastLoginAt: '2026-06-20 11:00', status: 'inactive', createdAt: '2026-03-10' },
  { id: 5, name: '陈波', account: 'chenbo', role: '审计管理员', phone: '138****0005', email: 'chenbo@cloudbrain.com', lastLoginAt: '2026-06-23 14:30', status: 'active', createdAt: '2026-03-15' },
  { id: 6, name: '刘芳', account: 'liufang', role: '系统管理员', phone: '138****0006', email: 'liufang@cloudbrain.com', lastLoginAt: '2026-06-25 07:50', status: 'active', createdAt: '2026-04-01' },
]
```

- [ ] **Step 3: 在 mockData.d.ts 添加类型声明**

在 `mockDashboardStats` 行前添加：
```typescript
export const mockAdminAccounts: AdminAccount[]
```

- [ ] **Step 4: 创建 AdminAccountsView.vue**

创建 `frontend/admin-management/src/views/AdminAccountsView.vue`，完整代码：

```vue
<template>
  <div>
    <div class="content-header fade-in">
      <h2>管理员账号</h2>
      <p>管理系统管理员与运营人员账号</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <el-input v-model="searchQuery" placeholder="搜索姓名或账号…" clearable style="width:200px" />
        <el-select v-model="roleFilter" style="width:140px">
          <el-option value="all" label="全部角色" />
          <el-option value="超级管理员" label="超级管理员" />
          <el-option value="系统管理员" label="系统管理员" />
          <el-option value="运营管理员" label="运营管理员" />
          <el-option value="审计管理员" label="审计管理员" />
        </el-select>
        <el-select v-model="statusFilter" style="width:120px">
          <el-option value="all" label="全部状态" />
          <el-option value="active" label="启用" />
          <el-option value="inactive" label="禁用" />
        </el-select>
        <span class="record-count">共 {{ filteredAccounts.length }} 条记录</span>
        <el-button type="primary" size="small" @click="openAddModal">+ 新增管理员</el-button>
      </div>

      <div class="table-wrapper">
        <el-table :data="filteredAccounts" stripe style="width:100%">
          <el-table-column prop="id" label="ID" width="60" />
          <el-table-column prop="name" label="姓名" width="100">
            <template #default="{ row }"><strong>{{ row.name }}</strong></template>
          </el-table-column>
          <el-table-column prop="account" label="账号" width="120" />
          <el-table-column label="角色" width="120">
            <template #default="{ row }"><el-tag type="primary" size="small">{{ row.role }}</el-tag></template>
          </el-table-column>
          <el-table-column prop="phone" label="手机号" width="130" />
          <el-table-column prop="email" label="邮箱" width="180" />
          <el-table-column prop="lastLoginAt" label="最后登录" width="150" />
          <el-table-column label="状态" width="80">
            <template #default="{ row }">
              <el-tag :type="row.status === 'active' ? 'success' : 'info'" size="small">{{ row.status === 'active' ? '启用' : '禁用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="160" fixed="right">
            <template #default="{ row }">
              <el-button size="small" @click="openEditModal(row)">编辑</el-button>
              <el-button v-if="row.status === 'active'" size="small" type="warning" plain @click="toggleStatus(row)">禁用</el-button>
              <el-button v-else size="small" type="success" plain @click="toggleStatus(row)">启用</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="modalOpen" :title="editingItem ? '编辑管理员' : '新增管理员'" width="500px">
      <el-form label-position="top">
        <el-form-item label="姓名" required>
          <el-input v-model="form.name" placeholder="请输入姓名" />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="账号" required>
              <el-input v-model="form.account" placeholder="登录账号" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="手机号">
              <el-input v-model="form.phone" placeholder="手机号码" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="邮箱">
          <el-input v-model="form.email" placeholder="电子邮箱" />
        </el-form-item>
        <el-form-item label="角色" required>
          <el-select v-model="form.role" style="width:100%">
            <el-option value="超级管理员" label="超级管理员" />
            <el-option value="系统管理员" label="系统管理员" />
            <el-option value="运营管理员" label="运营管理员" />
            <el-option value="审计管理员" label="审计管理员" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="modalOpen = false">取消</el-button>
        <el-button type="primary" @click="saveItem">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed } from 'vue'
import { mockAdminAccounts } from '@/data/mockData'
import type { AdminAccount } from '@/types'

const searchQuery = ref('')
const roleFilter = ref('all')
const statusFilter = ref('all')
const accounts = ref<AdminAccount[]>(JSON.parse(JSON.stringify(mockAdminAccounts)))
const modalOpen = ref(false)
const editingItem = ref<AdminAccount | null>(null)
const form = ref<Partial<AdminAccount>>({})

const filteredAccounts = computed(() => {
  return accounts.value.filter(a => {
    const matchSearch = !searchQuery.value || a.name.includes(searchQuery.value) || a.account.includes(searchQuery.value)
    const matchRole = roleFilter.value === 'all' || a.role === roleFilter.value
    const matchStatus = statusFilter.value === 'all' || a.status === statusFilter.value
    return matchSearch && matchRole && matchStatus
  })
})

function openAddModal() {
  editingItem.value = null
  form.value = { name: '', account: '', role: '系统管理员', phone: '', email: '' }
  modalOpen.value = true
}

function openEditModal(item: AdminAccount) {
  editingItem.value = item
  form.value = { ...item }
  modalOpen.value = true
}

function saveItem() {
  if (editingItem.value) {
    Object.assign(editingItem.value, form.value)
  } else {
    const maxId = Math.max(...accounts.value.map(a => a.id), 0)
    accounts.value.push({ ...form.value as AdminAccount, id: maxId + 1, status: 'active', lastLoginAt: '', createdAt: new Date().toISOString().slice(0, 10) })
  }
  modalOpen.value = false
}

function toggleStatus(item: AdminAccount) {
  item.status = item.status === 'active' ? 'inactive' : 'active'
}
</script>
```

- [ ] **Step 5: 在 router/index.ts 添加管理员账号路由**

在第 16 行 `{ path: '/system-config', ... }` 之前添加：
```typescript
  { path: '/admin-accounts', name: 'AdminAccounts', component: () => import('@/views/AdminAccountsView.vue'), meta: { navId: 'admin-accounts', title: '管理员账号' } },
```

- [ ] **Step 6: 在 AdminShell.vue 添加导航项**

在 `navItems` 数组的 `{ id: 'users', ... }` 之前添加：
```typescript
  { id: 'admin-accounts', label: '管理员账号', to: '/admin-accounts', badge: 0,
    icon: '<rect x="3" y="3" width="14" height="14" rx="2"/><path d="M12 8v4M10 10h4"/><path d="M3 10h2M3 6h2M3 14h2"/>' },
```

- [ ] **Step 7: 验证构建**

```bash
cd frontend/admin-management && npm run build
```
Expected: Build succeeds, no TypeScript errors.


### Task 2: 检查项目管理页面

**Files:**
- Modify: `frontend/admin-management/src/types/index.ts` (添加 ExamItem 接口)
- Modify: `frontend/admin-management/src/data/mockData.ts` (添加 mock 数据)
- Modify: `frontend/admin-management/src/data/mockData.d.ts` (添加类型声明)
- Create: `frontend/admin-management/src/views/ExamItemsView.vue`
- Modify: `frontend/admin-management/src/router/index.ts` (添加路由)
- Modify: `frontend/admin-management/src/components/AdminShell.vue` (添加导航项)

**Interfaces:**
- Produces: `ExamItem` 类型、`mockExamItems` 数据、`ExamItemsView` 视图、`/exam-items` 路由、`exam-items` nav 项

- [ ] **Step 1: 在 types/index.ts 添加 ExamItem 接口**

```typescript
// 检查项目
export interface ExamItem {
  id: number
  name: string
  departmentId: string
  departmentName: string
  category: string
  duration: number
  price: number
  status: 'active' | 'inactive'
  createdAt: string
}
```

- [ ] **Step 2: 在 mockData.ts 添加检查项目 mock 数据**

```typescript
// ─── 检查项目数据 ───
export const mockExamItems = [
  { id: 1, name: '胸部 CT 平扫', departmentId: 'dept-006', departmentName: '影像科', category: 'CT', duration: 15, price: 280, status: 'active', createdAt: '2026-01-10' },
  { id: 2, name: '头颅 MRI 平扫', departmentId: 'dept-006', departmentName: '影像科', category: 'MRI', duration: 30, price: 560, status: 'active', createdAt: '2026-01-10' },
  { id: 3, name: '腹部超声', departmentId: 'dept-006', departmentName: '影像科', category: '超声', duration: 20, price: 180, status: 'active', createdAt: '2026-01-15' },
  { id: 4, name: '心脏彩超', departmentId: 'dept-006', departmentName: '影像科', category: '超声', duration: 30, price: 320, status: 'active', createdAt: '2026-02-01' },
  { id: 5, name: '颈椎 X 线正侧位', departmentId: 'dept-006', departmentName: '影像科', category: 'X 线', duration: 10, price: 120, status: 'inactive', createdAt: '2026-02-20' },
  { id: 6, name: '冠脉 CTA', departmentId: 'dept-006', departmentName: '影像科', category: 'CT', duration: 40, price: 980, status: 'active', createdAt: '2026-03-01' },
]
```

- [ ] **Step 3: 在 mockData.d.ts 添加类型声明**

在 `mockDashboardStats` 行前添加：
```typescript
export const mockExamItems: ExamItem[]
```

- [ ] **Step 4: 创建 ExamItemsView.vue**

遵循与 Task 1 相同的模式，创建 `frontend/admin-management/src/views/ExamItemsView.vue`。
要素：搜索框（名称）、科室筛选、分类筛选、状态筛选、新增/编辑弹窗（名称、科室、分类、时长、价格）、启用/禁用操作。
表格列：ID、名称、科室、分类、时长(min)、价格(元)、状态、操作。

- [ ] **Step 5: 在 router/index.ts 添加路由**

```typescript
  { path: '/exam-items', name: 'ExamItems', component: () => import('@/views/ExamItemsView.vue'), meta: { navId: 'exam-items', title: '检查项目管理' } },
```

- [ ] **Step 6: 在 AdminShell.vue 添加导航项**

```typescript
  { id: 'exam-items', label: '检查项目管理', to: '/exam-items', badge: 0,
    icon: '<circle cx="10" cy="10" r="7"/><path d="M10 7v6M7 10h6"/>' },
```

- [ ] **Step 7: 验证构建**

```bash
cd frontend/admin-management && npm run build
```
Expected: Build succeeds.


### Task 3: 检验项目管理页面

**Files:**
- Modify: `frontend/admin-management/src/types/index.ts` (添加 LabItem 接口)
- Modify: `frontend/admin-management/src/data/mockData.ts` (添加 mock 数据)
- Modify: `frontend/admin-management/src/data/mockData.d.ts` (添加类型声明)
- Create: `frontend/admin-management/src/views/LabItemsView.vue`
- Modify: `frontend/admin-management/src/router/index.ts` (添加路由)
- Modify: `frontend/admin-management/src/components/AdminShell.vue` (添加导航项)

**Interfaces:**
- Produces: `LabItem` 类型、`mockLabItems` 数据、`LabItemsView` 视图、`/lab-items` 路由、`lab-items` nav 项

- [ ] **Step 1: 在 types/index.ts 添加 LabItem 接口**

```typescript
// 检验项目
export interface LabItem {
  id: number
  name: string
  departmentId: string
  departmentName: string
  category: string
  sampleType: string
  turnaroundTime: number
  price: number
  status: 'active' | 'inactive'
  createdAt: string
}
```

- [ ] **Step 2: 在 mockData.ts 添加检验项目 mock 数据**

```typescript
// ─── 检验项目数据 ───
export const mockLabItems = [
  { id: 1, name: '血常规', departmentId: 'dept-007', departmentName: '检验科', category: '血液学', sampleType: '全血', turnaroundTime: 60, price: 25, status: 'active', createdAt: '2026-01-10' },
  { id: 2, name: '肝功能全套', departmentId: 'dept-007', departmentName: '检验科', category: '生化', sampleType: '血清', turnaroundTime: 120, price: 120, status: 'active', createdAt: '2026-01-10' },
  { id: 3, name: '肾功能三项', departmentId: 'dept-007', departmentName: '检验科', category: '生化', sampleType: '血清', turnaroundTime: 120, price: 60, status: 'active', createdAt: '2026-01-15' },
  { id: 4, name: '甲状腺功能五项', departmentId: 'dept-007', departmentName: '检验科', category: '免疫', sampleType: '血清', turnaroundTime: 240, price: 200, status: 'active', createdAt: '2026-02-01' },
  { id: 5, name: '尿常规', departmentId: 'dept-007', departmentName: '检验科', category: '尿液学', sampleType: '尿液', turnaroundTime: 60, price: 15, status: 'active', createdAt: '2026-02-01' },
  { id: 6, name: '凝血四项', departmentId: 'dept-007', departmentName: '检验科', category: '血液学', sampleType: '血浆', turnaroundTime: 90, price: 80, status: 'inactive', createdAt: '2026-03-01' },
]
```

- [ ] **Step 3: 在 mockData.d.ts 添加类型声明**

```typescript
export const mockLabItems: LabItem[]
```

- [ ] **Step 4: 创建 LabItemsView.vue**

遵循相同模式。表格列：ID、名称、科室、分类、样本类型、出报告时间(min)、价格(元)、状态、操作。

- [ ] **Step 5: 在 router/index.ts 添加路由**

```typescript
  { path: '/lab-items', name: 'LabItems', component: () => import('@/views/LabItemsView.vue'), meta: { navId: 'lab-items', title: '检验项目管理' } },
```

- [ ] **Step 6: 在 AdminShell.vue 添加导航项**

```typescript
  { id: 'lab-items', label: '检验项目管理', to: '/lab-items', badge: 0,
    icon: '<path d="M4 4h16v16H4z"/><path d="M8 4v16M16 4v16M4 8h16M4 16h16"/><circle cx="12" cy="12" r="2"/>' },
```

- [ ] **Step 7: 验证构建**

```bash
cd frontend/admin-management && npm run build
```
Expected: Build succeeds.


### Task 4: 通知模板管理页面

**Files:**
- Modify: `frontend/admin-management/src/types/index.ts` (添加 NotificationTemplate 接口)
- Modify: `frontend/admin-management/src/data/mockData.ts` (添加 mock 数据)
- Modify: `frontend/admin-management/src/data/mockData.d.ts` (添加类型声明)
- Create: `frontend/admin-management/src/views/NotificationTemplatesView.vue`
- Modify: `frontend/admin-management/src/router/index.ts` (添加路由)
- Modify: `frontend/admin-management/src/components/AdminShell.vue` (添加导航项)

**Interfaces:**
- Produces: `NotificationTemplate` 类型、`mockNotificationTemplates` 数据、`NotificationTemplatesView` 视图、`/notification-templates` 路由、`notification-templates` nav 项

- [ ] **Step 1: 在 types/index.ts 添加接口**

```typescript
// 通知模板
export interface NotificationTemplate {
  id: number
  name: string
  type: string
  channel: string
  title: string
  content: string
  enabled: boolean
  updatedAt: string
}
```

- [ ] **Step 2: 在 mockData.ts 添加 mock 数据**

```typescript
// ─── 通知模板数据 ───
export const mockNotificationTemplates = [
  { id: 1, name: '挂号成功通知', type: 'registration', channel: 'sms', title: '挂号成功', content: '您已成功挂号【{department}】{doctor}医生，就诊时间：{time}，请提前15分钟到达。', enabled: true, updatedAt: '2026-06-20 10:00' },
  { id: 2, name: '检查报告完成通知', type: 'exam_result', channel: 'sms', title: '检查报告已出', content: '您的{examName}检查报告已完成，请登录查看。', enabled: true, updatedAt: '2026-06-20 10:00' },
  { id: 3, name: '处方审核提醒', type: 'prescription_review', channel: 'app', title: '处方待审核', content: '您有一张新处方待审核，患者：{patientName}，请及时处理。', enabled: true, updatedAt: '2026-06-21 14:00' },
  { id: 4, name: 'AI 诊断完成通知', type: 'ai_diagnosis', channel: 'app', title: 'AI 辅助诊断完成', content: '患者{patientName}的AI辅助诊断已完成，请查看。', enabled: true, updatedAt: '2026-06-22 09:00' },
  { id: 5, name: '药品库存预警', type: 'inventory_warning', channel: 'app', title: '药品库存不足', content: '{drugName}当前库存仅剩{stock}，低于预警线，请及时补货。', enabled: false, updatedAt: '2026-06-23 16:00' },
]
```

- [ ] **Step 3: 在 mockData.d.ts 添加类型声明**

```typescript
export const mockNotificationTemplates: NotificationTemplate[]
```

- [ ] **Step 4: 创建 NotificationTemplatesView.vue**

特点：表格包含 ID、名称、类型、渠道（短信/App 推送）、标题、启用状态、更新时间、操作。
编辑弹窗包含：名称、类型选择、渠道选择、标题、内容（textarea）、启用开关。
类型选项：`registration|exam_result|lab_result|prescription_review|ai_diagnosis|inventory_warning`
渠道选项：`sms|app|email`

- [ ] **Step 5: 在 router/index.ts 添加路由**

```typescript
  { path: '/notification-templates', name: 'NotificationTemplates', component: () => import('@/views/NotificationTemplatesView.vue'), meta: { navId: 'notification-templates', title: '通知模板' } },
```

- [ ] **Step 6: 在 AdminShell.vue 添加导航项**

```typescript
  { id: 'notification-templates', label: '通知模板', to: '/notification-templates', badge: 0,
    icon: '<path d="M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9"/><path d="M13.73 21a2 2 0 0 1-3.46 0"/>' },
```

- [ ] **Step 7: 验证构建**

```bash
cd frontend/admin-management && npm run build
```


### Task 5: 通知审计页面

**Files:**
- Modify: `frontend/admin-management/src/types/index.ts` (添加 NotificationAuditLog 接口)
- Modify: `frontend/admin-management/src/data/mockData.ts` (添加 mock 数据)
- Modify: `frontend/admin-management/src/data/mockData.d.ts` (添加类型声明)
- Create: `frontend/admin-management/src/views/NotificationAuditView.vue`
- Modify: `frontend/admin-management/src/router/index.ts` (添加路由)
- Modify: `frontend/admin-management/src/components/AdminShell.vue` (添加导航项)

**Interfaces:**
- Produces: `NotificationAuditLog` 类型、`mockNotificationAudit` 数据、`NotificationAuditView` 视图、`/notification-audit` 路由、`notification-audit` nav 项

- [ ] **Step 1: 在 types/index.ts 添加接口**

```typescript
// 通知审计日志
export interface NotificationAuditLog {
  id: number
  templateId: number
  templateName: string
  recipient: string
  channel: string
  status: 'sent' | 'failed' | 'pending'
  sentAt: string
  error?: string
}
```

- [ ] **Step 2: 在 mockData.ts 添加 mock 数据**

```typescript
// ─── 通知审计数据 ───
export const mockNotificationAudit = [
  { id: 1, templateId: 1, templateName: '挂号成功通知', recipient: '138****1234', channel: 'sms', status: 'sent', sentAt: '2026-06-25 08:30' },
  { id: 2, templateId: 1, templateName: '挂号成功通知', recipient: '139****5678', channel: 'sms', status: 'sent', sentAt: '2026-06-25 08:35' },
  { id: 3, templateId: 3, templateName: '处方审核提醒', recipient: 'doctor-001', channel: 'app', status: 'sent', sentAt: '2026-06-25 09:00' },
  { id: 4, templateId: 4, templateName: 'AI 诊断完成通知', recipient: 'doctor-002', channel: 'app', status: 'failed', sentAt: '2026-06-25 09:15', error: '推送服务超时' },
  { id: 5, templateId: 2, templateName: '检查报告完成通知', recipient: '137****9012', channel: 'sms', status: 'pending', sentAt: '2026-06-25 09:20' },
]
```

- [ ] **Step 3: 在 mockData.d.ts 添加类型声明**

```typescript
export const mockNotificationAudit: NotificationAuditLog[]
```

- [ ] **Step 4: 创建 NotificationAuditView.vue**

审计页为只读列表，不需要新增/编辑功能。
要素：搜索（收件人）、状态筛选（已发送/失败/待发送）、渠道筛选。
表格列：ID、模板名称、收件人、渠道、状态（Sent → el-tag success "已发送" / failed → danger "失败" / pending → warning "待发送"）、发送时间、错误信息（仅失败时显示）。

- [ ] **Step 5: 在 router/index.ts 添加路由**

```typescript
  { path: '/notification-audit', name: 'NotificationAudit', component: () => import('@/views/NotificationAuditView.vue'), meta: { navId: 'notification-audit', title: '通知审计' } },
```

- [ ] **Step 6: 在 AdminShell.vue 添加导航项**

```typescript
  { id: 'notification-audit', label: '通知审计', to: '/notification-audit', badge: 0,
    icon: '<path d="M12 20h9"/><path d="M16.5 3.5a2.121 2.121 0 0 1 3 3L7 19l-4 1 1-4L16.5 3.5z"/>' },
```

- [ ] **Step 7: 验证构建**

```bash
cd frontend/admin-management && npm run build
```


### Task 6: 扩展 SystemConfig（Prompt 模板 + 规则库 + AI 配置对接）

**Files:**
- Modify: `frontend/admin-management/src/types/index.ts` (添加 AiPrompt、DiseaseRule、IndicatorRule 接口)
- Modify: `frontend/admin-management/src/data/mockData.ts` (添加 mock 数据)
- Modify: `frontend/admin-management/src/data/mockData.d.ts` (添加类型声明)
- Modify: `frontend/admin-management/src/views/SystemConfigView.vue` (扩展系统配置页面)

**Interfaces:**
- Produces: `AiPrompt`、`DiseaseRule`、`IndicatorRule` 类型及对应 mock 数据
- Consumes: 现有 `SystemConfigView`、`SystemConfig` 类型

- [ ] **Step 1: 在 types/index.ts 添加三个接口**

```typescript
// Prompt 模板
export interface AiPrompt {
  id: number
  name: string
  module: string
  promptText: string
  enabled: boolean
  updatedAt: string
}

// 疾病规则
export interface DiseaseRule {
  id: number
  diseaseName: string
  departmentId: string
  departmentName: string
  keywords: string
  priority: number
  enabled: boolean
  updatedAt: string
}

// 检查/检验指标规则
export interface IndicatorRule {
  id: number
  indicatorName: string
  itemType: 'exam' | 'lab'
  normalRange: string
  unit: string
  criticalLow: string
  criticalHigh: string
  enabled: boolean
  updatedAt: string
}
```

- [ ] **Step 2: 在 mockData.ts 添加对应的 mock 数据**

```typescript
// ─── Prompt 模板数据 ───
export const mockAiPrompts = [
  { id: 1, name: '门诊病历生成', module: 'medical_record', promptText: '你是一位神经内科主任医师。请根据以下医患对话记录，生成一份标准门诊病历...', enabled: true, updatedAt: '2026-06-20' },
  { id: 2, name: '处方审核', module: 'prescription_review', promptText: '请审核以下处方是否存在药物相互作用、剂量异常或禁忌症...', enabled: true, updatedAt: '2026-06-20' },
  { id: 3, name: '检查结果解读', module: 'exam_interpret', promptText: '请根据以下检查结果和患者临床信息，给出诊断建议...', enabled: false, updatedAt: '2026-06-22' },
]

// ─── 疾病规则数据 ───
export const mockDiseaseRules = [
  { id: 1, diseaseName: '脑梗死', departmentId: 'dept-001', departmentName: '神经内科', keywords: '偏瘫,言语不清,CT,梗死灶', priority: 1, enabled: true, updatedAt: '2026-06-15' },
  { id: 2, diseaseName: '冠心病', departmentId: 'dept-002', departmentName: '心血管内科', keywords: '胸痛,心电图,ST段,肌钙蛋白', priority: 2, enabled: true, updatedAt: '2026-06-15' },
  { id: 3, diseaseName: '2型糖尿病', departmentId: 'dept-005', departmentName: '内分泌科', keywords: '血糖,糖化血红蛋白,多饮多尿', priority: 3, enabled: false, updatedAt: '2026-06-18' },
]

// ─── 指标规则数据 ───
export const mockIndicatorRules = [
  { id: 1, indicatorName: '白细胞计数', itemType: 'lab', normalRange: '3.5-9.5', unit: '×10⁹/L', criticalLow: '1.0', criticalHigh: '30.0', enabled: true, updatedAt: '2026-06-10' },
  { id: 2, indicatorName: '空腹血糖', itemType: 'lab', normalRange: '3.9-6.1', unit: 'mmol/L', criticalLow: '2.2', criticalHigh: '25.0', enabled: true, updatedAt: '2026-06-10' },
  { id: 3, indicatorName: 'CT 梗死灶直径', itemType: 'exam', normalRange: '0', unit: 'mm', criticalLow: '', criticalHigh: '50', enabled: true, updatedAt: '2026-06-12' },
]
```

- [ ] **Step 3: 在 mockData.d.ts 添加类型声明**

```typescript
export const mockAiPrompts: AiPrompt[]
export const mockDiseaseRules: DiseaseRule[]
export const mockIndicatorRules: IndicatorRule[]
```

- [ ] **Step 4: 扩展 SystemConfigView.vue**

SystemConfigView 当前只有 AI 服务配置 + 系统公告。需要在其下方添加三个新卡片：

**卡片 4: Prompt 模板管理**
- 可展开/折叠的卡片
- 表格显示所有 prompt 模板（ID、名称、模块、启用状态、操作）
- 编辑弹窗：名称、模块选择（medical_record/prescription_review/exam_interpret/lab_interpret/triage）、提示词内容（el-input type="textarea" rows=6）、启用开关
- 模块选项用中文标签：门诊病历生成 / 处方审核 / 检查结果解读 / 检验结果解读 / AI 分诊

**卡片 5: 疾病规则管理**
- 表格：疾病名称、科室、关键词、优先级、状态、操作
- 编辑弹窗：疾病名称、科室（el-select 从 mockDepartments 加载）、关键词（逗号分隔）、优先级数字、启用开关

**卡片 6: 检验/检查指标规则**
- 表格：指标名称、类型（检查/检验）、正常范围、单位、危急值下限/上限、状态、操作
- 编辑弹窗：指标名称、类型选择（检查/检验）、正常范围、单位、危急值下限、危急值上限、启用开关

每个卡片内部维护独立的 `items` ref、`filteredItems` computed、CRUD 方法，互不干扰。

- [ ] **Step 5: 验证构建**

```bash
cd frontend/admin-management && npm run build
```
Expected: Build succeeds.


### Task 7: 统一更新导航侧边栏 + 验证完整构建

**Files:**
- Modify: `frontend/admin-management/src/components/AdminShell.vue`

- [ ] **Step 1: 查看 AdminShell.vue 当前 navItems 完整列表**

确保已添加以下 navId：
```
admin-accounts, exam-items, lab-items, notification-templates, notification-audit
```
注意：Prompt 模板、规则库、AI 配置不需要独立导航项——它们已作为卡片放入 SystemConfig。

如果导航项过多导致侧边栏过长，考虑添加分组标签（如"系统管理""业务管理"），但保持简洁优先，暂不添加分组。

- [ ] **Step 2: 完整构建验证**

```bash
cd frontend/admin-management && npm run build
```
Expected: Build succeeds with no errors or warnings.

- [ ] **Step 3: 验证所有新路由可访问**

```bash
cd frontend/admin-management && npm run dev
```
手动在浏览器中访问以下路径确认页面正常渲染：
- `/admin-accounts`
- `/exam-items`
- `/lab-items`
- `/notification-templates`
- `/notification-audit`
- `/system-config`（确认新增 Prompt/规则卡片正常显示）

Expected：所有页面正常渲染，无控制台错误。

- [ ] **Step 4: 提交**

```bash
git add frontend/admin-management/src/types/index.ts frontend/admin-management/src/data/mockData.ts frontend/admin-management/src/data/mockData.d.ts frontend/admin-management/src/views/ frontend/admin-management/src/router/index.ts frontend/admin-management/src/components/AdminShell.vue
git commit -m "feat(admin): add core missing pages - admin accounts, exam/lab items, notification templates/audit, prompt templates, rules

Co-Authored-By: Claude <noreply@anthropic.com>"
```
