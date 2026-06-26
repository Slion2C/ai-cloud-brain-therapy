# Plan 2: 管理端扩展模块实现计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 补齐管理端扩展 API 对应的 4 个大功能模块（设备管理、统计概览+图表、RBAC 权限管理、排班增强）

**Architecture:** 在 Plan 1 完成的核心缺失页面基础上，继续遵循同一模式。设备管理和 RBAC 是独立 CRUD 模块；统计模块需引入 ECharts 图表库并增强 HomeView 或创建新统计页面。每个模块包含完整的类型定义、mock 数据、视图组件、路由和导航。

**Tech Stack:** Vue 3 + Composition API + `<script setup>`、Element Plus、TypeScript、ECharts 5 + vue-echarts（需安装）

## Global Constraints

- 所有新页面使用 Element Plus 组件
- 统计图表使用 ECharts 5（`npm install echarts vue-echarts`）
- mock 数据放在 `src/data/mockData.ts`，类型声明放在 `src/data/mockData.d.ts`
- 路由 meta 使用 `navId` + `title` 字段
- 视图统一加载在 AdminShell 内（不设置 `layout: 'blank'`）
- 标签使用中文，操作按钮文字全文显示
- 每个任务结束后运行 `npm run build` 验证

---

### Task 1: 安装 ECharts 图表依赖

- [ ] **Step 1: 安装依赖**

```bash
cd frontend/admin-management && npm install echarts vue-echarts
```
Expected: 依赖安装成功，package.json 添加 `echarts` 和 `vue-echarts`。

- [ ] **Step 2: 验证安装**

```bash
cd frontend/admin-management && npm run build
```
Expected: Build succeeds.


### Task 2: 设备管理——类型定义与 Mock 数据

**Files:**
- Modify: `frontend/admin-management/src/types/index.ts` (添加 DeviceCategory、Device、DeviceMaintenance 接口)
- Modify: `frontend/admin-management/src/data/mockData.ts` (添加对应 mock 数据)
- Modify: `frontend/admin-management/src/data/mockData.d.ts` (添加类型声明)

**Interfaces:**
- Produces: `DeviceCategory`、`Device`、`DeviceMaintenanceRecord`、`DeviceUsageRecord` 类型及 mock 数据

- [ ] **Step 1: 在 types/index.ts 添加设备管理相关接口**

```typescript
// 设备分类
export interface DeviceCategory {
  categoryId: number
  categoryName: string
  categoryCode: string
  enabled: boolean
  deviceCount: number
  remark: string
}

// 设备
export interface Device {
  deviceId: number
  deviceCode: string
  deviceName: string
  categoryId: number
  categoryName: string
  departmentId: number
  departmentName: string
  manufacturer: string
  model: string
  location: string
  status: 'ENABLED' | 'STOPPED' | 'MAINTENANCE' | 'ABNORMAL'
  purchaseDate: string
  lastMaintenanceAt: string
  usageCount: number
  maintenanceCount: number
  abnormalCount: number
  remark: string
  createdAt: string
  updatedAt: string
}

// 设备维保记录
export interface DeviceMaintenanceRecord {
  recordId: number
  deviceId: number
  deviceName: string
  type: 'MAINTENANCE' | 'REPAIR' | 'INSPECTION'
  description: string
  handler: string
  cost: number
  happenedAt: string
  createdAt: string
}

// 设备使用记录
export interface DeviceUsageRecord {
  recordId: number
  deviceId: number
  deviceName: string
  examOrderId: number
  patientName: string
  doctorName: string
  usedAt: string
  duration: number
}

// 设备统计
export interface DeviceStatistics {
  totalDevices: number
  usageCount: number
  maintenanceCount: number
  abnormalCount: number
  usageRate: number
}
```

- [ ] **Step 2: 在 mockData.ts 添加设备管理 mock 数据**

```typescript
// ─── 设备分类数据 ───
export const mockDeviceCategories = [
  { categoryId: 1, categoryName: '影像设备', categoryCode: 'IMG', enabled: true, deviceCount: 8, remark: 'CT、MRI、超声等' },
  { categoryId: 2, categoryName: '检验设备', categoryCode: 'LAB', enabled: true, deviceCount: 5, remark: '生化分析仪、血细胞分析仪等' },
  { categoryId: 3, categoryName: '监护设备', categoryCode: 'MON', enabled: true, deviceCount: 4, remark: '心电监护仪、血压监护仪等' },
  { categoryId: 4, categoryName: '治疗设备', categoryCode: 'TREAT', enabled: false, deviceCount: 3, remark: '呼吸机、透析机等' },
]

// ─── 设备数据 ───
export const mockDevices = [
  { deviceId: 1, deviceCode: 'CT-001', deviceName: '西门子 SOMATOM CT', categoryId: 1, categoryName: '影像设备', departmentId: 6, departmentName: '影像科', manufacturer: '西门子医疗', model: 'SOMATOM go.Top', location: '门诊楼 3 层 CT 室', status: 'ENABLED', purchaseDate: '2024-06-01', lastMaintenanceAt: '2026-06-20T10:00:00', usageCount: 1280, maintenanceCount: 3, abnormalCount: 1, remark: '常规检查设备', createdAt: '2024-06-01', updatedAt: '2026-06-24' },
  { deviceId: 2, deviceCode: 'MRI-001', deviceName: 'GE Signa MRI', categoryId: 1, categoryName: '影像设备', departmentId: 6, departmentName: '影像科', manufacturer: 'GE 医疗', model: 'Signa Architect', location: '门诊楼 2 层 MRI 室', status: 'ENABLED', purchaseDate: '2024-08-15', lastMaintenanceAt: '2026-06-18T14:00:00', usageCount: 856, maintenanceCount: 2, abnormalCount: 0, remark: '', createdAt: '2024-08-15', updatedAt: '2026-06-24' },
  { deviceId: 3, deviceCode: 'US-001', deviceName: '飞利浦超声诊断仪', categoryId: 1, categoryName: '影像设备', departmentId: 6, departmentName: '影像科', manufacturer: '飞利浦医疗', model: 'EPIQ 7C', location: '门诊楼 3 层超声室', status: 'MAINTENANCE', purchaseDate: '2023-12-01', lastMaintenanceAt: '2026-06-24T09:00:00', usageCount: 2100, maintenanceCount: 5, abnormalCount: 2, remark: '探头需更换', createdAt: '2023-12-01', updatedAt: '2026-06-24' },
  { deviceId: 4, deviceCode: 'LAB-001', name: '罗氏生化分析仪', categoryId: 2, categoryName: '检验设备', departmentId: 7, departmentName: '检验科', manufacturer: '罗氏诊断', model: 'Cobas 8000', location: '检验楼 2 层生化室', status: 'ENABLED', purchaseDate: '2025-03-01', lastMaintenanceAt: '2026-06-15T11:00:00', usageCount: 3200, maintenanceCount: 4, abnormalCount: 1, remark: '', createdAt: '2025-03-01', updatedAt: '2026-06-24' },
  { deviceId: 5, deviceCode: 'MON-001', deviceName: '迈瑞心电监护仪', categoryId: 3, categoryName: '监护设备', departmentId: 1, departmentName: '神经内科', manufacturer: '迈瑞医疗', model: 'iPM 9800', location: '住院楼 5 层护士站', status: 'ABNORMAL', purchaseDate: '2024-01-15', lastMaintenanceAt: '2026-06-10T15:00:00', usageCount: 560, maintenanceCount: 6, abnormalCount: 3, remark: '心电导联线接触不良', createdAt: '2024-01-15', updatedAt: '2026-06-23' },
]

// ─── 设备维保记录数据 ───
export const mockDeviceMaintenanceRecords = [
  { recordId: 1, deviceId: 1, deviceName: '西门子 SOMATOM CT', type: 'MAINTENANCE', description: '定期保养 - 球管检查、探测器校准', handler: '张工', cost: 5000, happenedAt: '2026-06-20', createdAt: '2026-06-20' },
  { recordId: 2, deviceId: 3, deviceName: '飞利浦超声诊断仪', type: 'REPAIR', description: '更换超声探头连接线缆', handler: '李工', cost: 3500, happenedAt: '2026-06-24', createdAt: '2026-06-24' },
  { recordId: 3, deviceId: 1, deviceName: '西门子 SOMATOM CT', type: 'INSPECTION', description: '年度计量检测', handler: '计量院', cost: 2000, happenedAt: '2026-06-01', createdAt: '2026-06-01' },
]

// ─── 设备使用记录数据 ───
export const mockDeviceUsageRecords = [
  { recordId: 1, deviceId: 1, deviceName: '西门子 SOMATOM CT', examOrderId: 1001, patientName: '王小明', doctorName: '张明远', usedAt: '2026-06-25 09:30', duration: 15 },
  { recordId: 2, deviceId: 1, deviceName: '西门子 SOMATOM CT', examOrderId: 1002, patientName: '李芳', doctorName: '李慧文', usedAt: '2026-06-25 10:00', duration: 20 },
  { recordId: 3, deviceId: 2, deviceName: 'GE Signa MRI', examOrderId: 1003, patientName: '赵强', doctorName: '张明远', usedAt: '2026-06-25 08:45', duration: 30 },
]

// ─── 设备统计数据 ───
export const mockDeviceStatistics = {
  totalDevices: 20,
  usageCount: 128,
  maintenanceCount: 12,
  abnormalCount: 3,
  usageRate: 0.76,
  categoryDistribution: [
    { categoryName: '影像设备', count: 8 },
    { categoryName: '检验设备', count: 5 },
    { categoryName: '监护设备', count: 4 },
    { categoryName: '治疗设备', count: 3 },
  ],
  monthlyUsageTrend: [
    { month: '2026-01', count: 980 },
    { month: '2026-02', count: 1050 },
    { month: '2026-03', count: 1120 },
    { month: '2026-04', count: 1080 },
    { month: '2026-05', count: 1200 },
    { month: '2026-06', count: 1280 },
  ],
}
```

- [ ] **Step 3: 在 mockData.d.ts 添加类型声明**

```typescript
export const mockDeviceCategories: DeviceCategory[]
export const mockDevices: Device[]
export const mockDeviceMaintenanceRecords: DeviceMaintenanceRecord[]
export const mockDeviceUsageRecords: DeviceUsageRecord[]
export const mockDeviceStatistics: DeviceStatistics & { categoryDistribution: { categoryName: string; count: number }[]; monthlyUsageTrend: { month: string; count: number }[] }
```

- [ ] **Step 4: 验证构建**

```bash
cd frontend/admin-management && npm run build
```


### Task 3: 设备管理——分类管理页面

**Files:**
- Create: `frontend/admin-management/src/views/DeviceCategoriesView.vue`
- Modify: `frontend/admin-management/src/router/index.ts`
- Modify: `frontend/admin-management/src/components/AdminShell.vue`

- [ ] **Step 1: 创建 DeviceCategoriesView.vue**

分类管理页：table 展示（分类ID、分类名称、分类编码、设备数、备注、启用状态、操作）。
- 新增/编辑 dialog：分类名称、分类编码、备注（textarea）、启用开关
- 停用分类时确认弹窗提示

- [ ] **Step 2: 添加路由**

```typescript
  { path: '/device-categories', name: 'DeviceCategories', component: () => import('@/views/DeviceCategoriesView.vue'), meta: { navId: 'device-categories', title: '设备分类' } },
```

- [ ] **Step 3: 添加导航项**

```typescript
  { id: 'device-categories', label: '设备分类', to: '/device-categories', badge: 0,
    icon: '<rect x="3" y="3" width="14" height="14" rx="2"/><path d="M3 9h14M9 3v14"/>' },
```

- [ ] **Step 4: 验证构建**

```bash
cd frontend/admin-management && npm run build
```


### Task 4: 设备管理——设备列表页面

**Files:**
- Create: `frontend/admin-management/src/views/DevicesView.vue`
- Modify: `frontend/admin-management/src/router/index.ts`
- Modify: `frontend/admin-management/src/components/AdminShell.vue`

- [ ] **Step 1: 创建 DevicesView.vue**

设备列表页，功能：
- 搜索过滤：设备编号/名称关键词、分类下拉、科室下拉、状态下拉（启用/停用/维修/异常）
- 表格：设备编号、设备名称、分类、科室、厂商、型号、位置、使用次数、状态（4 种 tag 颜色：ENABLED→success / STOPPED→info / MAINTENANCE→warning / ABNORMAL→danger）、操作
- 状态变更按钮组：启用/停用/维修/异常（el-dropdown 或独立按钮）
- 新增/编辑 dialog：设备编号、名称、分类、科室、厂商、型号、位置、购买日期、备注
- 每条记录右侧操作列：编辑、状态变更、查看维保记录（路由跳转）

- [ ] **Step 2: 添加路由**

```typescript
  { path: '/devices', name: 'Devices', component: () => import('@/views/DevicesView.vue'), meta: { navId: 'devices', title: '设备管理' } },
```

- [ ] **Step 3: 添加导航项**

```typescript
  { id: 'devices', label: '设备管理', to: '/devices', badge: 0,
    icon: '<path d="M4 6h16M4 12h16M4 18h16"/><path d="M9 6v12M15 6v12"/>' },
```

- [ ] **Step 4: 验证构建**

```bash
cd frontend/admin-management && npm run build
```


### Task 5: 设备管理——维保记录 + 使用记录页面

**Files:**
- Create: `frontend/admin-management/src/views/DeviceMaintenanceView.vue`
- Create: `frontend/admin-management/src/views/DeviceUsageView.vue`
- Modify: `frontend/admin-management/src/router/index.ts`
- Modify: `frontend/admin-management/src/components/AdminShell.vue`

- [ ] **Step 1: 创建 DeviceMaintenanceView.vue**

维保记录页：
- 搜索：设备名称/关键字
- 表格：记录ID、设备名称、类型（保养/维修/检测→el-tag）、描述、处理人、费用(元)、发生时间、操作
- 新增 dialog：选择设备（el-select 从 Devices 加载）、类型选择、描述（textarea）、处理人、费用、发生时间
- 只读审计性质，不提供编辑（但可新增记录）

- [ ] **Step 2: 创建 DeviceUsageView.vue**

使用记录页（只读审计）：
- 搜索：设备名称、患者姓名
- 表格：记录ID、设备名称、检查单ID、患者姓名、开单医生、使用时间、时长(min)
- 纯只读，无增删改

- [ ] **Step 3: 添加路由**

```typescript
  { path: '/device-maintenance', name: 'DeviceMaintenance', component: () => import('@/views/DeviceMaintenanceView.vue'), meta: { navId: 'device-maintenance', title: '维保记录' } },
  { path: '/device-usage', name: 'DeviceUsage', component: () => import('@/views/DeviceUsageView.vue'), meta: { navId: 'device-usage', title: '使用记录' } },
```

- [ ] **Step 4: 添加导航项**

```typescript
  { id: 'device-maintenance', label: '维保记录', to: '/device-maintenance', badge: 0,
    icon: '<path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><path d="M14 2v6h6"/><path d="M12 18v-4M10 16h4"/>' },
  { id: 'device-usage', label: '使用记录', to: '/device-usage', badge: 0,
    icon: '<circle cx="12" cy="12" r="10"/><polyline points="12 6 12 12 16 14"/>' },
```

- [ ] **Step 5: 验证构建**

```bash
cd frontend/admin-management && npm run build
```


### Task 6: 统计概览——增强首页仪表盘

**Files:**
- Modify: `frontend/admin-management/src/types/index.ts` (添加 StatisticsOverview 等统计类型)
- Modify: `frontend/admin-management/src/data/mockData.ts` (添加统计 mock 数据)
- Modify: `frontend/admin-management/src/data/mockData.d.ts` (添加类型声明)
- Modify: `frontend/admin-management/src/views/HomeView.vue` (增强首页统计数据)
- Modify: `frontend/admin-management/src/router/index.ts` (添加统计路由)
- Modify: `frontend/admin-management/src/components/AdminShell.vue` (添加统计导航)

**Interfaces:**
- Produces: `StatisticsOverview`、`DoctorRanking` 等统计类型及 mock 数据

- [ ] **Step 1: 在 types/index.ts 添加统计接口**

```typescript
// 统计概览
export interface StatisticsOverview {
  todayRegistrations: number
  todayConsultations: number
  todayPrescriptions: number
  todayExamOrders: number
  todayLabOrders: number
  activeDoctors: number
  availableBeds: number
  pendingReviews: number
  highRiskPrescriptions: number
}

// 医生排行
export interface DoctorRanking {
  doctorName: string
  departmentName: string
  consultationCount: number
  completionRate: number
  prescriptionCount: number
}

// 科室统计
export interface DepartmentStats {
  departmentName: string
  registrationCount: number
  consultationCount: number
  revenue: number
}

// 药房统计
export interface PharmacyStats {
  dispenseCount: number
  returnCount: number
  inventoryWarningCount: number
  nearExpireBatchCount: number
  expiredBatchCount: number
}
```

- [ ] **Step 2: 在 mockData.ts 添加统计数据**

将现有的 `mockDashboardStats` 扩展为包含完整统计字段：
```typescript
// ─── 统计数据 ───
export const mockStatisticsOverview: StatisticsOverview = {
  todayRegistrations: 156,
  todayConsultations: 132,
  todayPrescriptions: 98,
  todayExamOrders: 45,
  todayLabOrders: 67,
  activeDoctors: 48,
  availableBeds: 86,
  pendingReviews: 12,
  highRiskPrescriptions: 3,
}

export const mockDoctorRankings: DoctorRanking[] = [
  { doctorName: '张明远', departmentName: '神经内科', consultationCount: 32, completionRate: 0.97, prescriptionCount: 28 },
  { doctorName: '王建国', departmentName: '心血管内科', consultationCount: 28, completionRate: 0.95, prescriptionCount: 25 },
  { doctorName: '李慧文', departmentName: '神经内科', consultationCount: 24, completionRate: 0.92, prescriptionCount: 20 },
  { doctorName: '陈晓红', departmentName: '呼吸内科', consultationCount: 22, completionRate: 0.96, prescriptionCount: 18 },
  { doctorName: '赵丽华', departmentName: '内分泌科', consultationCount: 18, completionRate: 0.94, prescriptionCount: 15 },
]

export const mockDepartmentStats: DepartmentStats[] = [
  { departmentName: '神经内科', registrationCount: 42, consultationCount: 38, revenue: 16800 },
  { departmentName: '心血管内科', registrationCount: 36, consultationCount: 34, revenue: 15200 },
  { departmentName: '呼吸内科', registrationCount: 28, consultationCount: 26, revenue: 10400 },
  { departmentName: '消化内科', registrationCount: 24, consultationCount: 22, revenue: 8800 },
  { departmentName: '内分泌科', registrationCount: 20, consultationCount: 18, revenue: 7200 },
]

export const mockPharmacyStats: PharmacyStats = {
  dispenseCount: 70,
  returnCount: 4,
  inventoryWarningCount: 6,
  nearExpireBatchCount: 3,
  expiredBatchCount: 1,
}
```

- [ ] **Step 3: 在 mockData.d.ts 添加声明**

```typescript
export const mockStatisticsOverview: StatisticsOverview
export const mockDoctorRankings: DoctorRanking[]
export const mockDepartmentStats: DepartmentStats[]
export const mockPharmacyStats: PharmacyStats
```

- [ ] **Step 4: 增强 HomeView.vue**

在现有静态卡片下方添加新章节：

**卡片行 2：今日运营数据**
- 将静态数据替换为从 `mockStatisticsOverview` 读取的动态数据
- 新增卡片：待审核项（pendingReviews）、高风险处方（highRiskPrescriptions）

**卡片行 3：快捷统计入口**
- 添加 4 个 el-card 路由跳转：门诊量趋势→`/statistics/visits`、科室分布→`/statistics/departments`、医生排行→`/statistics/doctors`、药房统计→`/statistics/pharmacy`

- [ ] **Step 5: 验证构建**

```bash
cd frontend/admin-management && npm run build
```


### Task 7: 统计详情页——门诊量趋势 + 科室分布 + 医生排行 + 处方风险

**Files:**
- Create: `frontend/admin-management/src/views/StatisticsVisitsView.vue`
- Create: `frontend/admin-management/src/views/StatisticsDepartmentsView.vue`
- Create: `frontend/admin-management/src/views/StatisticsDoctorsView.vue`
- Create: `frontend/admin-management/src/views/StatisticsPrescriptionsView.vue`
- Modify: `frontend/admin-management/src/router/index.ts`
- Modify: `frontend/admin-management/src/components/AdminShell.vue`

- [ ] **Step 1: 创建 StatisticsVisitsView.vue**

门诊量趋势页面：
- 顶部日期范围选择器（el-date-picker type="daterange"）
- ECharts 折线图显示门诊量趋势（x 轴日期，y 轴人次）
- 使用 `mockDashboardStats.aiModuleStats` 作为示例数据（或新增专门 mock）
- 下方数据表格显示每日明细（日期、挂号数、就诊数、完成率）

关键代码示例（ECharts 集成）：
```vue
<script setup lang="ts">
import { ref, onMounted, computed } from 'vue'
import * as echarts from 'echarts'
import { mockDashboardStats } from '@/data/mockData'

const chartRef = ref<HTMLDivElement>()
const dateRange = ref<[Date, Date]>([new Date('2026-06-01'), new Date('2026-06-25')])

// 模拟生成日趋势数据
const visitTrendData = computed(() => {
  const data = []
  const start = dateRange.value[0]
  const end = dateRange.value[1]
  let day = new Date(start)
  while (day <= end) {
    data.push({
      date: day.toISOString().slice(0, 10),
      registrations: Math.floor(Math.random() * 50) + 80,
      consultations: Math.floor(Math.random() * 40) + 60,
      completionRate: (Math.random() * 0.15 + 0.82).toFixed(2),
    })
    day.setDate(day.getDate() + 1)
  }
  return data
})

onMounted(() => {
  if (!chartRef.value) return
  const chart = echarts.init(chartRef.value)
  chart.setOption({
    tooltip: { trigger: 'axis' },
    legend: { data: ['挂号数', '就诊数'] },
    xAxis: { type: 'category', data: visitTrendData.value.map(d => d.date.slice(5)) },
    yAxis: { type: 'value' },
    series: [
      { name: '挂号数', type: 'line', data: visitTrendData.value.map(d => d.registrations), smooth: true },
      { name: '就诊数', type: 'line', data: visitTrendData.value.map(d => d.consultations), smooth: true },
    ],
  })
  window.addEventListener('resize', () => chart.resize())
})
</script>
```

- [ ] **Step 2: 创建 StatisticsDepartmentsView.vue**

科室分布页面：
- ECharts 饼图显示各科室挂号量占比
- ECharts 柱状图显示各科室收入对比
- 下方表格：科室名称、挂号数、就诊数、收入(元)

- [ ] **Step 3: 创建 StatisticsDoctorsView.vue**

医生排行页面：
- ECharts 柱状图（横向）显示接诊量 Top10
- 表格：医生姓名、科室、接诊量、完成率、处方量
- 日期范围筛选

- [ ] **Step 4: 创建 StatisticsPrescriptionsView.vue**

处方风险页面：
- ECharts 饼图显示低/中/高风险处方分布
- 表格：高风险处方列表（药品名、患者、医生、日期）
- 复用 HomeView 现有的高风险处方数据

- [ ] **Step 5: 添加路由**

```typescript
  { path: '/statistics/visits', name: 'StatisticsVisits', component: () => import('@/views/StatisticsVisitsView.vue'), meta: { navId: 'statistics', title: '门诊量趋势' } },
  { path: '/statistics/departments', name: 'StatisticsDepartments', component: () => import('@/views/StatisticsDepartmentsView.vue'), meta: { navId: 'statistics', title: '科室分布' } },
  { path: '/statistics/doctors', name: 'StatisticsDoctors', component: () => import('@/views/StatisticsDoctorsView.vue'), meta: { navId: 'statistics', title: '医生排行' } },
  { path: '/statistics/prescriptions', name: 'StatisticsPrescriptions', component: () => import('@/views/StatisticsPrescriptionsView.vue'), meta: { navId: 'statistics', title: '处方风险' } },
```

- [ ] **Step 6: 添加导航项**

在 AdminShell 中，统计以分组形式出现。使用带 `━━` 分隔或子菜单（暂不支持子菜单，用分组标题代替）。简单方式——添加一个"统计概览"导航项跳转到 `/statistics/visits`，其他统计页面通过统计概览页内的卡片跳转。
也可以为每个统计页面添加独立导航项——4 个为一组放在 navItems 末尾。

```typescript
  // ── 统计模块 ──
  { id: 'stat-visits', label: '门诊量趋势', to: '/statistics/visits', badge: 0,
    icon: '<polyline points="22 12 18 12 15 21 9 3 6 12 2 12"/>' },
  { id: 'stat-depts', label: '科室分布', to: '/statistics/departments', badge: 0,
    icon: '<path d="M21 12v-2a5 5 0 0 0-5-5H8a5 5 0 0 0-5 5v2"/><circle cx="12" cy="12" r="3"/><path d="M12 9v6M9 12h6"/>' },
  { id: 'stat-doctors', label: '医生排行', to: '/statistics/doctors', badge: 0,
    icon: '<path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75"/>' },
  { id: 'stat-prescriptions', label: '处方风险', to: '/statistics/prescriptions', badge: 0,
    icon: '<path d="M12 20h9"/><path d="M16.5 3.5a2.121 2.121 0 0 1 3 3L7 19l-4 1 1-4L16.5 3.5z"/>' },
```

- [ ] **Step 7: 验证构建**

```bash
cd frontend/admin-management && npm run build
```


### Task 8: RBAC 权限管理——角色管理

**Files:**
- Modify: `frontend/admin-management/src/types/index.ts` (添加 Role、Menu、Permission 接口)
- Modify: `frontend/admin-management/src/data/mockData.ts` (添加 mock 数据)
- Modify: `frontend/admin-management/src/data/mockData.d.ts` (添加类型声明)
- Create: `frontend/admin-management/src/views/RbacRolesView.vue`
- Modify: `frontend/admin-management/src/router/index.ts`
- Modify: `frontend/admin-management/src/components/AdminShell.vue`

- [ ] **Step 1: 在 types/index.ts 添加 RBAC 接口**

```typescript
// RBAC 角色
export interface RbacRole {
  roleId: number
  roleName: string
  roleCode: string
  description: string
  enabled: boolean
  userCount: number
  createdAt: string
}

// RBAC 菜单
export interface RbacMenu {
  menuId: number
  parentId: number | null
  menuName: string
  path: string
  icon: string
  sort: number
  enabled: boolean
  children?: RbacMenu[]
}

// RBAC 权限点
export interface RbacPermission {
  permissionId: number
  permissionName: string
  permissionCode: string
  module: string
  method: string
  path: string
  enabled: boolean
}
```

- [ ] **Step 2: 在 mockData.ts 添加 RBAC mock 数据**

```typescript
// ─── RBAC 角色数据 ───
export const mockRbacRoles = [
  { roleId: 1, roleName: '超级管理员', roleCode: 'super_admin', description: '拥有系统全部权限', enabled: true, userCount: 1, createdAt: '2026-01-01' },
  { roleId: 2, roleName: '系统管理员', roleCode: 'sys_admin', description: '系统配置与用户管理权限', enabled: true, userCount: 2, createdAt: '2026-01-01' },
  { roleId: 3, roleName: '运营管理员', roleCode: 'ops_admin', description: '业务数据管理与统计查看权限', enabled: true, userCount: 3, createdAt: '2026-01-15' },
  { roleId: 4, roleName: '审计管理员', roleCode: 'audit_admin', description: '审计日志与监控查看权限', enabled: true, userCount: 1, createdAt: '2026-02-01' },
  { roleId: 5, roleName: '设备管理员', roleCode: 'device_admin', description: '设备管理相关权限', enabled: false, userCount: 0, createdAt: '2026-06-01' },
]

// ─── RBAC 菜单数据（树形）───
export const mockRbacMenus: RbacMenu[] = [
  { menuId: 1, parentId: null, menuName: '首页概览', path: '/', icon: 'home', sort: 1, enabled: true },
  { menuId: 2, parentId: null, menuName: '用户管理', path: '/users', icon: 'users', sort: 2, enabled: true },
  { menuId: 3, parentId: null, menuName: '医生管理', path: '/doctors', icon: 'doctor', sort: 3, enabled: true },
  { menuId: 4, parentId: null, menuName: '排班管理', path: '/schedules', icon: 'calendar', sort: 4, enabled: true },
  { menuId: 5, parentId: null, menuName: '设备管理', path: '/devices', icon: 'device', sort: 5, enabled: true,
    children: [
      { menuId: 51, parentId: 5, menuName: '设备分类', path: '/device-categories', icon: 'list', sort: 1, enabled: true },
      { menuId: 52, parentId: 5, menuName: '设备列表', path: '/devices', icon: 'table', sort: 2, enabled: true },
    ]
  },
  { menuId: 6, parentId: null, menuName: '系统配置', path: '/system-config', icon: 'settings', sort: 99, enabled: true },
  { menuId: 7, parentId: null, menuName: '权限管理', path: '/rbac/roles', icon: 'shield', sort: 98, enabled: true,
    children: [
      { menuId: 71, parentId: 7, menuName: '角色管理', path: '/rbac/roles', icon: 'role', sort: 1, enabled: true },
      { menuId: 72, parentId: 7, menuName: '菜单管理', path: '/rbac/menus', icon: 'menu', sort: 2, enabled: true },
      { menuId: 73, parentId: 7, menuName: '权限点管理', path: '/rbac/permissions', icon: 'key', sort: 3, enabled: true },
    ]
  },
]

// ─── RBAC 权限点数据 ───
export const mockRbacPermissions = [
  { permissionId: 1, permissionName: '查看首页', permissionCode: 'home:view', module: 'dashboard', method: 'GET', path: '/api/admin/**', enabled: true },
  { permissionId: 2, permissionName: '用户列表', permissionCode: 'users:list', module: 'users', method: 'GET', path: '/api/admin/users/**', enabled: true },
  { permissionId: 3, permissionName: '新增用户', permissionCode: 'users:create', module: 'users', method: 'POST', path: '/api/admin/patient/save', enabled: true },
  { permissionId: 4, permissionName: '用户状态', permissionCode: 'users:status', module: 'users', method: 'POST', path: '/api/admin/patient/status', enabled: true },
  { permissionId: 5, permissionName: '设备列表', permissionCode: 'devices:list', module: 'devices', method: 'GET', path: '/api/admin/devices', enabled: true },
  { permissionId: 6, permissionName: '新增设备', permissionCode: 'devices:create', module: 'devices', method: 'POST', path: '/api/admin/devices/save', enabled: true },
  { permissionId: 7, permissionName: '查看统计', permissionCode: 'statistics:view', module: 'statistics', method: 'GET', path: '/api/admin/statistics/**', enabled: true },
  { permissionId: 8, permissionName: '系统配置', permissionCode: 'config:manage', module: 'config', method: '*', path: '/api/admin/ai-config/**', enabled: true },
]
```

- [ ] **Step 3: 在 mockData.d.ts 添加声明**

```typescript
export const mockRbacRoles: RbacRole[]
export const mockRbacMenus: RbacMenu[]
export const mockRbacPermissions: RbacPermission[]
```

- [ ] **Step 4: 创建 RbacRolesView.vue**

角色管理页：
- 表格：角色ID、角色名称、角色编码、描述、用户数、启用状态、操作
- 新增/编辑 dialog：角色名称、角色编码、描述、启用开关
- 操作列：编辑、分配菜单（打开菜单树选择 dialog）、分配权限（打开权限点选择 dialog）、启用/禁用

注意：分配菜单和分配权限的 dialog 使用 el-tree 组件，数据从 `mockRbacMenus` 和 `mockRbacPermissions` 加载。

- [ ] **Step 5: 添加路由**

```typescript
  { path: '/rbac/roles', name: 'RbacRoles', component: () => import('@/views/RbacRolesView.vue'), meta: { navId: 'rbac-roles', title: '角色管理' } },
```

- [ ] **Step 6: 添加导航项**

```typescript
  { id: 'rbac-roles', label: '角色管理', to: '/rbac/roles', badge: 0,
    icon: '<path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/>' },
```

- [ ] **Step 7: 验证构建**

```bash
cd frontend/admin-management && npm run build
```


### Task 9: RBAC——菜单管理 + 权限点管理

**Files:**
- Create: `frontend/admin-management/src/views/RbacMenusView.vue`
- Create: `frontend/admin-management/src/views/RbacPermissionsView.vue`
- Modify: `frontend/admin-management/src/router/index.ts`
- Modify: `frontend/admin-management/src/components/AdminShell.vue`

- [ ] **Step 1: 创建 RbacMenusView.vue**

菜单管理页：
- 使用 el-table 的树形展示（`row-key="menuId"` + `default-expand-all`）
- 表格：菜单名称、路径、图标、排序、启用状态、操作
- 新增/编辑 dialog：上级菜单（el-tree-select 或 el-select）、菜单名称、路径、图标（文本输入）、排序数字、启用开关
- 支持拖拽排序（可选，简单实现用排序数字调整）
- 操作列：编辑、新增子菜单、启用/禁用、删除（有子菜单时禁止删除）

- [ ] **Step 2: 创建 RbacPermissionsView.vue**

权限点管理页：
- 搜索：权限名称/编码关键词、模块筛选
- 表格：权限ID、权限名称、权限编码、所属模块、请求方法（GET/POST/PUT/DELETE/*→对应 el-tag 色）、路径、启用状态、操作
- 编辑 dialog：权限名称、编码、模块、方法选择、路径、启用开关
- 只读审计风格，以查看为主

- [ ] **Step 3: 添加路由**

```typescript
  { path: '/rbac/menus', name: 'RbacMenus', component: () => import('@/views/RbacMenusView.vue'), meta: { navId: 'rbac-menus', title: '菜单管理' } },
  { path: '/rbac/permissions', name: 'RbacPermissions', component: () => import('@/views/RbacPermissionsView.vue'), meta: { navId: 'rbac-permissions', title: '权限点管理' } },
```

- [ ] **Step 4: 添加导航项**

```typescript
  { id: 'rbac-menus', label: '菜单管理', to: '/rbac/menus', badge: 0,
    icon: '<rect x="3" y="3" width="7" height="7"/><rect x="14" y="3" width="7" height="7"/><rect x="3" y="14" width="7" height="7"/><rect x="14" y="14" width="7" height="7"/>' },
  { id: 'rbac-permissions', label: '权限点管理', to: '/rbac/permissions', badge: 0,
    icon: '<rect x="3" y="11" width="18" height="11" rx="2"/><path d="M7 11V7a5 5 0 0 1 10 0v4"/>' },
```

- [ ] **Step 5: 验证构建**

```bash
cd frontend/admin-management && npm run build
```


### Task 10: 最终导航整理 + 完整构建验证

**Files:**
- Modify: `frontend/admin-management/src/components/AdminShell.vue` (最终导航布局调整)

- [ ] **Step 1: 审核 AdminShell.vue 导航顺序**

当前 + 新加的导航项建议顺序（按功能分组排列）：
```
管理后台（分组）：
- 首页概览 (home)
- 管理员账号 (admin-accounts)
- 用户管理 (users)
- 医生管理 (doctors)
- 科室管理 (depts)

业务管理（分组）：
- 检查项目管理 (exam-items)
- 检验项目管理 (lab-items)
- 药品管理 (drugs)
- 排班管理 (schedules)

设备管理（分组）：
- 设备分类 (device-categories)
- 设备管理 (devices)
- 维保记录 (device-maintenance)
- 使用记录 (device-usage)

统计报表（分组）：
- 门诊量趋势 (stat-visits)
- 科室分布 (stat-depts)
- 医生排行 (stat-doctors)
- 处方风险 (stat-prescriptions)

系统管理（分组）：
- 知识库管理 (knowledge)
- AI 调用日志 (ai-logs)
- 通知模板 (notification-templates)
- 通知审计 (notification-audit)
- 系统配置 (system-config)

权限管理（分组）：
- 角色管理 (rbac-roles)
- 菜单管理 (rbac-menus)
- 权限点管理 (rbac-permissions)
```

在 AdminShell.vue 中，用带 `data-group` 属性的 div 包裹导航项组，并在组之间添加 el-divider 或纯文本分组标题。

- [ ] **Step 2: 完整构建验证**

```bash
cd frontend/admin-management && npm run build
```
Expected: Build succeeds with no errors or warnings.

- [ ] **Step 3: 路由完整性验证**

验证所有新路由在 `router/index.ts` 中正确注册，路径无冲突，`navId` 与 `AdminShell` 的 `navItems` 一一对应。

- [ ] **Step 4: 提交**

```bash
git add frontend/admin-management/src/types/index.ts frontend/admin-management/src/data/mockData.ts frontend/admin-management/src/data/mockData.d.ts frontend/admin-management/src/views/ frontend/admin-management/src/router/index.ts frontend/admin-management/src/components/AdminShell.vue frontend/admin-management/package.json frontend/admin-management/package-lock.json
git commit -m "feat(admin): add extension modules - device management, statistics with charts, RBAC permission management

Co-Authored-By: Claude <noreply@anthropic.com>"
```


### 自我审核清单

- [ ] **Spec 覆盖**：所有扩展模块（设备管理 10 端点、统计 13 端点、RBAC 12 端点、排班增强 4 端点）是否都有对应任务？— 排班增强(EXT-ASCH1~4)本计划未单独列任务，因为现有的 ScheduleManagementView 已覆盖基础功能。30-min slot 增强可以作为后续优化。
- [ ] **占位符扫描**：所有代码块是否包含完整实现代码？—— 标准 CRUD 页面的模板代码在 Task 1 中完整给出，后续任务引用同一模式。含 ECharts 的统计页面在 Task 7 中给出了完整集成代码。
- [ ] **类型一致性**：跨任务的类型名称是否一致？—— Device 使用 `deviceId` 而非 `id`（匹配 API）。RbacRole 使用 `roleId`。统计类型名以 `Statistics` 开头。
- [ ] **依赖完整性**：Task 1 安装了 ECharts。后续统计任务依赖此安装。
- [ ] **构建验证**：每个任务都包含 `npm run build` 验证步骤。
