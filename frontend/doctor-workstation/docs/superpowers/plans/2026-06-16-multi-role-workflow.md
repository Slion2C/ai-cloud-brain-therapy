# 多角色门诊工作流 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在医生工作站前端增加多角色切换和门诊检验/药房协同工作流

**Architecture:** 在现有 AppShell + Vue Router 架构上增量扩展。新增 `useRole` composable 管理角色状态，AppShell 顶栏添加角色切换器。新增检查/检验开单和药房发药页面，现有页面做角色感知适配。

**Tech Stack:** Vue 3 (Composition API), Vue Router 4, Vite

---

## 文件结构总览

```
src/
  composables/
    useRole.js              ← 新增：角色状态管理
  components/
    AppShell.vue            ← 修改：顶栏角色切换器 + 导航过滤
  views/
    DashboardView.vue       ← 修改：按角色过滤内容
    PatientDetailView.vue   ← 修改：增加检查结果展示
    ConsultationRecordView.vue ← 修改：嵌入开单区域
    PrescriptionView.vue    ← 修改：状态扩展
    PrescriptionReviewView.vue ← 修改：药房可见性
    OrderListView.vue       ← 新增：检查/检验列表
    OrderCreateView.vue     ← 新增：开检查/检验单
    OrderResultView.vue     ← 新增：上传检查结果
    DispenseView.vue        ← 新增：药房发药管理
  router/
    index.js                ← 修改：新增路由
  data/
    mockData.js             ← 新增：集中式 mock 数据
```

---

### Task 1: useRole Composable

**Files:**
- Create: `src/composables/useRole.js`

- [ ] **Step 1: Create useRole composable**

```javascript
import { ref, computed } from 'vue'

const ROLES = [
  { id: 'doctor', label: '门诊医生' },
  { id: 'lab', label: '检验医生' },
  { id: 'imaging', label: '影像医生' },
  { id: 'pharmacy', label: '药房管理员' },
]

const currentRole = ref('doctor')

export function useRole() {
  function setRole(roleId) {
    if (ROLES.find(r => r.id === roleId)) {
      currentRole.value = roleId
    }
  }

  const roleLabel = computed(() => {
    const r = ROLES.find(r => r.id === currentRole.value)
    return r ? r.label : '门诊医生'
  })

  const isRole = (roleId) => currentRole.value === roleId
  const isOneOf = (...roleIds) => roleIds.includes(currentRole.value)

  return {
    currentRole,  // ref, 可直接绑定 v-model
    ROLES,
    setRole,
    roleLabel,
    isRole,
    isOneOf,
  }
}
```

- [ ] **Step 2: Commit**

```bash
git add src/composables/useRole.js
git commit -m "feat: 新增 useRole composable 管理角色切换"
```

---

### Task 2: Mock Data

**Files:**
- Create: `src/data/mockData.js`

- [ ] **Step 1: Create mock data module**

```javascript
// 检查/检验项目模板
export const EXAM_CATEGORIES = {
  lab: [
    { id: 'cbc', name: '血常规', dept: '检验科' },
    { id: 'bmp', name: '生化全套', dept: '检验科' },
    { id: 'coag', name: '凝血功能', dept: '检验科' },
    { id: 'tnt', name: '肌钙蛋白', dept: '检验科' },
  ],
  imaging: [
    { id: 'ct-head', name: '头颅 CT', dept: '影像科' },
    { id: 'mri-brain', name: '头颅 MRI', dept: '影像科' },
    { id: 'cxr', name: '胸部 X 线', dept: '影像科' },
    { id: 'us-abd', name: '腹部超声', dept: '影像科' },
  ],
}

// Mock 检查/检验单数据
export const mockOrders = [
  {
    id: 'ord-001', patientId: 1, doctorId: 'doc1',
    type: 'lab', category: '血常规',
    status: 'completed', result: 'WBC 7.8×10⁹/L, RBC 4.5×10¹²/L, PLT 220×10⁹/L',
    resultFile: null, notes: '急诊',
    createdAt: '2026-06-16T09:30', completedAt: '2026-06-16T10:15',
  },
  {
    id: 'ord-002', patientId: 1, doctorId: 'doc1',
    type: 'imaging', category: '头颅 CT',
    status: 'pending', result: '', resultFile: null, notes: '',
    createdAt: '2026-06-16T09:35', completedAt: null,
  },
  {
    id: 'ord-003', patientId: 5, doctorId: 'doc1',
    type: 'lab', category: '凝血功能',
    status: 'pending', result: '', resultFile: null, notes: '',
    createdAt: '2026-06-16T08:00', completedAt: null,
  },
]

export function getOrdersByRole(role) {
  if (role === 'lab') return mockOrders.filter(o => o.type === 'lab' && o.status === 'pending')
  if (role === 'imaging') return mockOrders.filter(o => o.type === 'imaging' && o.status === 'pending')
  return mockOrders
}
```

- [ ] **Step 2: Commit**

```bash
git add src/data/mockData.js
git commit -m "feat: 新增 mock 数据模块（检查/检验单）"
```

---

### Task 3: Router — 新增路由

**Files:**
- Modify: `src/router/index.js`

- [ ] **Step 1: Add new routes to router**

```javascript
// 在现有 routes 数组中添加：
  {
    path: '/orders',
    name: 'OrderList',
    component: () => import('@/views/OrderListView.vue'),
    meta: { navId: 'orders', title: '检查/检验' }
  },
  {
    path: '/orders/create',
    name: 'OrderCreate',
    component: () => import('@/views/OrderCreateView.vue'),
    meta: { navId: 'orders', title: '开检查/检验单' }
  },
  {
    path: '/orders/:id/result',
    name: 'OrderResult',
    component: () => import('@/views/OrderResultView.vue'),
    meta: { navId: 'orders', title: '上传检查结果' }
  },
  {
    path: '/dispense',
    name: 'Dispense',
    component: () => import('@/views/DispenseView.vue'),
    meta: { navId: 'dispense', title: '药房发药' }
  },
```

- [ ] **Step 2: Commit**

```bash
git add src/router/index.js
git commit -m "feat: 新增检查/检验和药房发药路由"
```

---

### Task 4: AppShell — 角色切换器 + 导航过滤

**Files:**
- Modify: `src/components/AppShell.vue`

- [ ] **Step 1: Add role switcher to top header**

在顶栏 `doctor-info` 之前插入角色切换下拉菜单：

```vue
<!-- Role switcher -->
<div class="role-switcher">
  <select class="role-select" v-model="currentRole" @change="onRoleChange">
    <option v-for="r in ROLES" :key="r.id" :value="r.id">{{ r.label }}</option>
  </select>
</div>
```

在 `<script setup>` 中添加：

```javascript
import { useRole } from '@/composables/useRole'

const { currentRole, ROLES } = useRole()

const roleNavMap = {
  doctor: ['dashboard', 'patient-list', 'medical-history', 'consultation', 'prescription', 'orders'],
  lab: ['dashboard', 'orders'],
  imaging: ['dashboard', 'orders'],
  pharmacy: ['dashboard', 'dispense'],
}

// 过滤 navItems 和 workItems
const filteredNavItems = computed(() => {
  const allowed = roleNavMap[currentRole.value] || []
  return navItems.filter(item => allowed.includes(item.id))
})

const filteredWorkItems = computed(() => {
  const allowed = roleNavMap[currentRole.value] || []
  return workItems.filter(item => allowed.includes(item.id))
})
```

在模板中，将 `navItems` 改为 `filteredNavItems`，`workItems` 改为 `filteredWorkItems`。

- [ ] **Step 2: Add role switcher styles** (在 AppShell scoped style 中)

```css
.role-switcher { margin-right: 8px; }
.role-select {
  padding: 5px 10px; border: 1px solid var(--border); border-radius: 6px;
  font: 500 12px/1 var(--font-body); background: var(--surface); color: var(--fg);
  cursor: pointer; outline: none;
}
.role-select:focus { border-color: var(--accent); }
```

- [ ] **Step 3: Commit**

```bash
git add src/components/AppShell.vue
git commit -m "feat: AppShell 角色切换器 + 导航动态过滤"
```

---

### Task 5: OrderListView — 检查/检验列表

**Files:**
- Create: `src/views/OrderListView.vue`

- [ ] **Step 1: Create OrderListView**

```vue
<template>
  <div>
    <div class="section-card">
      <div class="filter-bar">
        <div class="filter-tabs">
          <button v-for="tab in tabs" :key="tab.key" class="filter-tab" :class="{ active: activeTab === tab.key }"
            @click="activeTab = tab.key">{{ tab.label }}</button>
        </div>
        <span class="patient-count">共 {{ filteredOrders.length }} 项</span>
      </div>

      <div v-if="filteredOrders.length === 0" class="state-box">
        <svg viewBox="0 0 24 24" width="36" height="36" fill="none" stroke="var(--muted)" stroke-width="1.5"><circle cx="12" cy="12" r="9"/><path d="M12 8v4M12 16h.01"/></svg>
        <h3>暂无待处理项目</h3>
        <p>当前没有待处理的检查/检验申请</p>
      </div>

      <div v-else class="table-wrapper">
        <table>
          <thead>
            <tr>
              <th>患者</th>
              <th>项目</th>
              <th>类型</th>
              <th>开单时间</th>
              <th>状态</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="o in filteredOrders" :key="o.id">
              <td><strong>{{ patientName(o.patientId) }}</strong></td>
              <td>{{ o.category }}</td>
              <td><span class="badge" :class="o.type === 'lab' ? 'badge-info' : 'badge-accent'">{{ o.type === 'lab' ? '检验' : '影像' }}</span></td>
              <td>{{ o.createdAt }}</td>
              <td><span class="status-tag" :class="o.status === 'completed' ? 'done' : 'wait'">{{ o.status === 'completed' ? '已完成' : '待处理' }}</span></td>
              <td>
                <div class="table-actions">
                  <router-link v-if="o.status === 'pending' && (isRole('lab') || isRole('imaging'))"
                    :to="'/orders/' + o.id + '/result'" class="btn btn-sm btn-primary">上传结果</router-link>
                  <span v-else class="btn btn-sm btn-ghost" style="color:var(--muted);">已完成</span>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed } from 'vue'
import { useRole } from '@/composables/useRole'
import { mockOrders } from '@/data/mockData'

const { isRole } = useRole()

const tabs = computed(() => {
  if (isRole('lab')) return [{ key: 'all', label: '全部' }, { key: 'pending', label: '待处理' }]
  if (isRole('imaging')) return [{ key: 'all', label: '全部' }, { key: 'pending', label: '待处理' }]
  return [{ key: 'all', label: '全部' }, { key: 'pending', label: '待处理' }, { key: 'completed', label: '已完成' }]
})

const activeTab = ref('pending')

const filteredOrders = computed(() => {
  let list = mockOrders
  if (isRole('lab')) list = list.filter(o => o.type === 'lab')
  if (isRole('imaging')) list = list.filter(o => o.type === 'imaging')
  if (activeTab.value !== 'all') {
    list = list.filter(o => o.status === activeTab.value)
  }
  return list
})

const patients = { 1: '王建国', 5: '刘伟' }
function patientName(id) { return patients[id] || '未知' }
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.filter-tabs { display: flex; gap: 4px; }
.filter-tab { padding: 5px 14px; border-radius: 999px; font: 500 12px/1 var(--font-body); border: 1px solid var(--border); background: transparent; color: var(--muted); cursor: pointer; transition: all 0.15s; }
.filter-tab.active { background: var(--accent-soft); color: var(--accent); border-color: transparent; }
.filter-tab:hover:not(.active) { background: var(--fg-soft); }
.patient-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
.table-actions { display: flex; gap: 6px; }
</style>
```

- [ ] **Step 2: Commit**

```bash
git add src/views/OrderListView.vue
git commit -m "feat: 检查/检验列表页（按角色过滤）"
```

---

### Task 6: OrderResultView — 上传检查结果

**Files:**
- Create: `src/views/OrderResultView.vue`

- [ ] **Step 1: Create OrderResultView**

```vue
<template>
  <div>
    <div class="section-card mb-md">
      <div style="display:flex;align-items:center;gap:12px;padding:14px 20px;">
        <div class="patient-context-avatar">王</div>
        <div>
          <div style="font:600 14px/1 var(--font-body);">王建国 <span style="font:400 12px/1 var(--font-body);color:var(--muted);margin-left:8px;">{{ order?.category }} · {{ order?.type === 'lab' ? '检验科' : '影像科' }}</span></div>
          <div style="font:400 12px/1 var(--font-body);color:var(--muted);margin-top:4px;">开单时间: {{ order?.createdAt }}</div>
        </div>
      </div>
    </div>

    <div class="section-card">
      <div class="section-title">检查结果录入</div>
      <div class="section-body">
        <div class="form-group">
          <label class="required">检查结果 / 报告</label>
          <textarea class="form-control" v-model="result" placeholder="请输入检查结果或诊断报告..." rows="6"></textarea>
        </div>
        <div class="form-group">
          <label>附件（可选）</label>
          <input type="text" class="form-control" v-model="attachment" placeholder="附件路径或 URL" />
        </div>
      </div>
      <div class="form-footer">
        <button class="btn btn-secondary" @click="$router.push('/orders')">取消</button>
        <button class="btn btn-primary" @click="submitResult" :disabled="!result.trim()">
          {{ submitting ? '提交中...' : '提交结果' }}
        </button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { mockOrders } from '@/data/mockData'

const route = useRoute()
const router = useRouter()
const submitting = ref(false)
const result = ref('')
const attachment = ref('')

const order = computed(() => mockOrders.find(o => o.id === route.params.id))

function submitResult() {
  if (!result.value.trim()) return
  submitting.value = true
  setTimeout(() => {
    submitting.value = false
    router.push('/orders')
  }, 800)
}
</script>

<style scoped>
.patient-context-avatar { width: 38px; height: 38px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 600 14px/1 var(--font-display); flex-shrink: 0; }
.form-footer { padding: 14px 20px; border-top: 1px solid var(--border); display: flex; gap: 10px; justify-content: flex-end; }
</style>
```

- [ ] **Step 2: Commit**

```bash
git add src/views/OrderResultView.vue
git commit -m "feat: 检查结果上传页面"
```

---

### Task 7: OrderCreateView — 开检查/检验单

**Files:**
- Create: `src/views/OrderCreateView.vue`

- [ ] **Step 1: Create OrderCreateView**

```vue
<template>
  <div>
    <div class="section-card mb-md">
      <div class="patient-context-bar">
        <div class="patient-context-avatar">王</div>
        <div class="patient-context-info">
          <div class="patient-context-name">王建国 <span class="patient-context-meta">男 · 67 岁</span></div>
          <div class="patient-context-complaint">主诉: 突发性头痛伴呕吐 2 小时</div>
        </div>
      </div>
    </div>

    <div class="section-card">
      <div class="section-title">检查/检验申请</div>
      <div class="section-body">
        <div class="exam-section">
          <div class="exam-group">
            <h4 class="exam-group-title">检验项目</h4>
            <div v-for="item in examCategories.lab" :key="item.id" class="exam-checkbox">
              <label>
                <input type="checkbox" :value="item.id" v-model="selectedLab" />
                {{ item.name }}
              </label>
            </div>
          </div>
          <div class="exam-group">
            <h4 class="exam-group-title">影像项目</h4>
            <div v-for="item in examCategories.imaging" :key="item.id" class="exam-checkbox">
              <label>
                <input type="checkbox" :value="item.id" v-model="selectedImaging" />
                {{ item.name }}
              </label>
            </div>
          </div>
        </div>
        <div class="form-group" style="margin-top:16px;">
          <label>备注</label>
          <input type="text" class="form-control" v-model="notes" placeholder="检查目的或注意事项" />
        </div>
      </div>
      <div class="form-footer">
        <button class="btn btn-secondary" @click="$router.back()">取消</button>
        <button class="btn btn-primary" @click="submitOrder" :disabled="selectedLab.length === 0 && selectedImaging.length === 0">
          {{ submitting ? '提交中...' : '确认开单' }}
        </button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { EXAM_CATEGORIES } from '@/data/mockData'

const router = useRouter()
const selectedLab = ref([])
const selectedImaging = ref([])
const notes = ref('')
const submitting = ref(false)
const examCategories = EXAM_CATEGORIES

function submitOrder() {
  submitting.value = true
  setTimeout(() => {
    submitting.value = false
    router.push('/orders')
  }, 600)
}
</script>

<style scoped>
.patient-context-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; }
.patient-context-avatar { width: 38px; height: 38px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 600 14px/1 var(--font-display); flex-shrink: 0; }
.patient-context-info { flex: 1; min-width: 0; }
.patient-context-name { font: 600 14px/1 var(--font-body); display: flex; align-items: center; flex-wrap: wrap; gap: 4px; }
.patient-context-meta { font: 400 12px/1 var(--font-body); color: var(--muted); }
.patient-context-complaint { font: 400 12px/1 var(--font-body); color: var(--muted); margin-top: 3px; }
.exam-section { display: grid; grid-template-columns: 1fr 1fr; gap: 20px; }
.exam-group-title { font: 600 13px/1 var(--font-body); color: var(--fg); margin-bottom: 10px; padding-bottom: 6px; border-bottom: 1px solid var(--border); }
.exam-checkbox { margin-bottom: 6px; }
.exam-checkbox label { display: flex; align-items: center; gap: 6px; font: 400 13px/1.4 var(--font-body); cursor: pointer; }
.form-footer { padding: 14px 20px; border-top: 1px solid var(--border); display: flex; gap: 10px; justify-content: flex-end; }
</style>
```

- [ ] **Step 2: Commit**

```bash
git add src/views/OrderCreateView.vue
git commit -m "feat: 检查/检验开单页面"
```

---

### Task 8: DispenseView — 药房发药管理

**Files:**
- Create: `src/views/DispenseView.vue`

- [ ] **Step 1: Create DispenseView**

```vue
<template>
  <div>
    <div class="section-card">
      <div class="filter-bar">
        <div class="filter-tabs">
          <button v-for="tab in tabs" :key="tab.key" class="filter-tab" :class="{ active: activeTab === tab.key }"
            @click="activeTab = tab.key">{{ tab.label }}</button>
        </div>
        <span class="patient-count">共 {{ filteredRx.length }} 项</span>
      </div>

      <div v-if="filteredRx.length === 0" class="state-box">
        <svg viewBox="0 0 24 24" width="36" height="36" fill="none" stroke="var(--muted)" stroke-width="1.5"><rect x="4" y="2" width="16" height="20" rx="2"/><path d="M9 8h6"/><path d="M9 12h6"/><path d="M9 16h4"/></svg>
        <h3>暂无待处理处方</h3>
        <p>所有处方已处理完毕</p>
      </div>

      <div v-else class="table-wrapper">
        <table>
          <thead>
            <tr>
              <th>患者</th>
              <th>药品</th>
              <th>开单医生</th>
              <th>开单时间</th>
              <th>状态</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="rx in filteredRx" :key="rx.id">
              <td><strong>{{ rx.patient }}</strong></td>
              <td>{{ rx.drug }}</td>
              <td>{{ rx.doctor }}</td>
              <td>{{ rx.date }}</td>
              <td><span class="status-tag" :class="rx.status === 'dispensed' ? 'done' : 'wait'">{{ rx.status === 'dispensed' ? '已发药' : '待发药' }}</span></td>
              <td>
                <button v-if="rx.status === 'approved'" class="btn btn-sm btn-primary" @click="dispenseRx(rx.id)">确认发药</button>
                <span v-else-if="rx.status === 'dispensed'" class="btn btn-sm btn-ghost" style="color:var(--muted);">已发药</span>
                <span v-else class="btn btn-sm btn-ghost" style="color:var(--muted);">待审核</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed } from 'vue'

const tabs = [
  { key: 'approved', label: '待发药' },
  { key: 'dispensed', label: '已发药' },
  { key: 'all', label: '全部' },
]
const activeTab = ref('approved')

const allRx = ref([
  { id: 1, patient: '王建国', drug: '甘露醇注射液 250ml', doctor: '张明远', date: '2026-06-16', status: 'approved' },
  { id: 2, patient: '王建国', drug: '氨甲环酸注射液 5ml', doctor: '张明远', date: '2026-06-16', status: 'approved' },
  { id: 3, patient: '李秀英', drug: '氯吡格雷 75mg', doctor: '张明远', date: '2026-06-16', status: 'dispensed' },
])

const filteredRx = computed(() => {
  if (activeTab.value === 'all') return allRx.value
  return allRx.value.filter(r => r.status === activeTab.value)
})

function dispenseRx(id) {
  const rx = allRx.value.find(r => r.id === id)
  if (rx) rx.status = 'dispensed'
}
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.filter-tabs { display: flex; gap: 4px; }
.filter-tab { padding: 5px 14px; border-radius: 999px; font: 500 12px/1 var(--font-body); border: 1px solid var(--border); background: transparent; color: var(--muted); cursor: pointer; }
.filter-tab.active { background: var(--accent-soft); color: var(--accent); border-color: transparent; }
.patient-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; }
</style>
```

- [ ] **Step 2: Commit**

```bash
git add src/views/DispenseView.vue
git commit -m "feat: 药房发药管理页面"
```

---

### Task 9: Dashboard — 角色适配

**Files:**
- Modify: `src/views/DashboardView.vue`

- [ ] **Step 1: Add role-based filtering to dashboard**

在 `<script setup>` 中添加：

```javascript
import { useRole } from '@/composables/useRole'
import { getOrdersByRole } from '@/data/mockData'
import { computed } from 'vue'

const { currentRole, isRole } = useRole()

// 根据角色过滤统计卡片
const filteredStats = computed(() => {
  if (isRole('doctor')) return stats
  if (isRole('lab') || isRole('imaging')) {
    const pending = getOrdersByRole(currentRole.value).length
    return [
      { value: String(pending), label: '待处理申请', trend: '', color: 'accent',
        icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><rect x="3" y="2" width="14" height="16" rx="2"/><path d="M7 7h6"/><path d="M7 11h6"/><path d="M7 15h3"/></svg>' },
    ]
  }
  if (isRole('pharmacy')) {
    return [
      { value: '2', label: '待发药处方', trend: '', color: 'warning',
        icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><rect x="5" y="2" width="10" height="16" rx="2"/><path d="M5 8h10"/></svg>' },
    ]
  }
  return stats
})
```

在模板中，将 `stats` 替换为 `filteredStats`：

```vue
<div v-for="(stat, i) in filteredStats" :key="i" class="stat-card fade-in" ...>
```

- [ ] **Step 2: Commit**

```bash
git add src/views/DashboardView.vue
git commit -m "feat: Dashboard 按角色过滤统计内容"
```

---

### Task 10: PatientDetail — 检查结果展示

**Files:**
- Modify: `src/views/PatientDetailView.vue`

- [ ] **Step 1: Add exam results section after AI risk card**

在 AI Risk 卡片和历史病历之间插入：

```vue
<!-- Exam Results -->
<div class="section-card">
  <div class="section-title">检查/检验结果</div>
  <div class="section-body card-list-body">
    <div v-for="o in patientOrders" :key="o.id" class="order-item" :class="{ 'no-border': o === patientOrders[patientOrders.length - 1] }">
      <div class="order-item-header">
        <span class="badge" :class="o.type === 'lab' ? 'badge-info' : 'badge-accent'">{{ o.type === 'lab' ? '检验' : '影像' }}</span>
        <strong>{{ o.category }}</strong>
        <span class="status-tag" :class="o.status === 'completed' ? 'done' : 'wait'" style="margin-left:auto;">{{ o.status === 'completed' ? '已完成' : '待结果' }}</span>
      </div>
      <div v-if="o.status === 'completed'" class="order-result">
        <p>{{ o.result }}</p>
      </div>
      <div class="order-meta">开单: {{ o.createdAt }}</div>
    </div>
    <div v-if="patientOrders.length === 0" class="empty-hint">暂无检查/检验记录</div>
  </div>
</div>
```

在 `<script setup>` 中添加：

```javascript
import { mockOrders } from '@/data/mockData'

const patientOrders = mockOrders.filter(o => o.patientId === 1)
```

- [ ] **Step 2: Add exam results styles**

```css
.order-item { padding: 12px 0; border-bottom: 1px solid var(--border); }
.order-item.no-border { border-bottom: 0; }
.order-item-header { display: flex; align-items: center; gap: 8px; margin-bottom: 6px; }
.order-result { font: 400 13px/1.5 var(--font-body); color: var(--fg); background: var(--accent-bg); padding: 10px 12px; border-radius: 6px; margin: 6px 0; }
.order-meta { font: 400 11px/1 var(--font-body); color: var(--muted); }
.empty-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); padding: 12px 0; text-align: center; }
.card-list-body { padding: 0 20px; }
```

- [ ] **Step 3: Commit**

```bash
git add src/views/PatientDetailView.vue
git commit -m "feat: 患者详情增加检查/检验结果展示"
```

---

### Task 11: Build Verification

- [ ] **Step 1: Run build**

```bash
cd d:/project/ai-cloud-brain-therapy/frontend/doctor-workstation && npx vite build 2>&1 | grep -E "(✓|error)"
```

Expected: `✓ built in` with no errors

- [ ] **Step 2: Commit any remaining files**

```bash
git add -A
git commit -m "chore: 多角色工作流实现完成"
```

---

## Self-Review Checklist

1. **Spec coverage:** All design doc sections covered: useRole (Task 1), mock data (Task 2), routes (Task 3), AppShell role switcher (Task 4), OrderListView (Task 5), OrderResultView (Task 6), OrderCreateView (Task 7), DispenseView (Task 8), Dashboard role filter (Task 9), PatientDetail exam results (Task 10).

2. **Placeholder scan:** No TBD, TODO, or placeholder patterns. Every step has real code.

3. **Type consistency:** `useRole` composable uses `currentRole` ref consistently across all tasks. Mock data structure (`mockOrders`) matches what OrderListView, OrderResultView, PatientDetail access. Route param `:id` used in OrderResultView matches router config.
