# 多角色门诊工作流 — 设计文档

## 概述

在现有医生工作站前端基础上，扩展为支持多角色协同的门诊工作流系统。同一账号可切换角色，共享统一工作台。

## 角色模型

| 角色 | 职责 | 核心操作 |
|---|---|---|
| 门诊医生 | 接诊、开检查/检验、开处方 | 问诊录入、开检查单、开处方 |
| 检验医生 | 处理检验标本、上传检验结果 | 查看检验申请、录入结果 |
| 影像医生 | 处理影像检查、上传影像报告 | 查看影像申请、录入报告 |
| 药房管理员 | 审核处方、发药 | 查看待发药处方、确认发药 |

角色切换在 AppShell 顶栏右侧实现，通过 composable (`useRole`) 管理当前角色状态。

## 数据模型

### 检查/检验单 (Order)
```
id: string
patientId: string
doctorId: string              // 开单医生
type: 'lab' | 'imaging'       // 检验科 / 影像科
category: string               // 项目名称（血常规、头颅 CT 等）
status: 'pending' | 'completed'
result: string                 // 检查医生填写的结果/报告
resultFile: string | null      // 附件路径
createdAt: string
completedAt: string | null
notes: string
```

### 处方状态扩展
```
status: 'created' | 'approved' | 'dispensed' | 'completed'
pharmacistId: string | null
dispensedAt: string | null
```

### 就诊任务 (Task)
```
id: string
encounterId: string
type: 'consult' | 'exam_lab' | 'exam_imaging' | 'rx_review' | 'dispense'
assigneeRole: 'doctor' | 'lab' | 'imaging' | 'pharmacy'
status: 'pending' | 'done'
createdAt: string
```

## 路由设计

### 现有路由（保持不变）
| 路径 | 页面 | 可见角色 |
|---|---|---|
| /dashboard | 工作台 | 全部（内容按角色过滤） |
| /patient-list | 患者列表 | 门诊医生 |
| /patient-detail | 患者详情 | 门诊医生（增加检查结果 Tab） |
| /consultation-record | 问诊录入 | 门诊医生（增加开单区域） |
| /prescription | 处方开具 | 门诊医生 |
| /prescription-review | 处方审核 | 门诊医生、药房 |
| /ai-records | AI 病历 | 门诊医生 |
| /medical-history | 历史病历 | 门诊医生 |
| /profile | 个人中心 | 全部 |

### 新增路由
| 路径 | 页面 | 可见角色 |
|---|---|---|
| /orders | 检查/检验列表 | 门诊医生、检验医生、影像医生 |
| /orders/create | 开检查/检验单 | 门诊医生 |
| /orders/:id/result | 上传检查结果 | 检验医生、影像医生 |
| /dispense | 药房发药管理 | 药房 |

## 组件变更

### AppShell.vue
- 顶栏新增角色切换下拉菜单
- 侧边栏导航根据当前角色动态过滤菜单项
- 新增 `useRole` composable

### DashboardView.vue
- 按角色显示不同的统计卡片和待办列表
- 门诊医生：待诊人数、待开单数、待审核处方
- 检验/影像医生：待处理申请列表
- 药房：待发药处方数

### PatientDetailView.vue
- 基本信息 Tab 下方增加"检查检验" Tab
- 展示已开检查/检验项目列表及状态

### ConsultationRecordView.vue
- 表单底部新增"检查/检验申请"区块
- 预置常见检查项目供选择

### PrescriptionView.vue
- 状态扩展为 created → approved → dispensed → completed
- 药房角色可见发药确认按钮

## 实现顺序

1. **角色切换基础设施** — useRole composable + AppShell 修改
2. **Order 数据模型 + 路由** — orders 相关页面
3. **Dashboard 角色适配** — 按角色过滤内容
4. **PatientDetail 检查结果 Tab**
5. **ConsultationRecord 嵌入开单**
6. **处方状态扩展 + 药房发药**

## 当前限制

- 所有数据为前端 mock，通过 setTimeout 模拟 API
- 无真实认证系统，角色切换不涉及后端权限校验
- 原型阶段，优先保证 UI 和交互流程完整
