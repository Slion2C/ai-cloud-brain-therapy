# API Service 层设计方案

**日期**: 2026-06-20
**状态**: 待实施
**范围**: ai-cloud-brain-therapy → 推广到 doctor-workstation / admin-management

## 目标

将 View 层对 API 的直接调用（`postJson('/api/xxx')`）封装为语义化 Service 函数（`submitTriage()`），
同时实现 Mock/Real 双模式切换，通过 `VITE_USE_MOCK` 环境变量控制。

## 架构

```
子应用 src/
├── services/              ← Service 层（新增）
│   ├── index.ts          ─ 统一重新导出
│   ├── authService.ts    ─ 认证服务
│   ├── triageService.ts  ─ 分诊服务
│   ├── appointmentService.ts ─ 挂号服务
│   ├── recordsService.ts ─ 病历/处方/检查
│   └── healthService.ts  ─ 健康建议
├── mock/                 ─ Mock 数据（已有）
├── api/client.ts         ─ HTTP 工具层（保留，仅 real 模式使用）
└── config/index.ts       ─ VITE_USE_MOCK 开关（已有）
```

## 核心机制

### 模式选择

每个 Service 函数内部直接判断 `config.useMock`：

```typescript
import { config } from '@/config'
import { postJson } from '@/api/client'
import { mockAnalysis } from '@/mock/triage'

export async function submitTriage(answers: Record<string, string>) {
  if (config.useMock) {
    await delay(1000)              // 模拟网络延迟
    return { analysis: mockAnalysis, dept: '呼吸内科' }
  }
  return postJson('/api/triage/submit', answers)
}
```

### 配置项

```bash
# .env 文件
VITE_USE_MOCK=true       # 启用 Mock 模式（开发）
VITE_USE_MOCK=false      # 调用真实后端（生产）
VITE_API_BASE_URL=http://localhost:8080  # 后端地址
```

## 服务接口清单

### authService.ts

```typescript
export function getPatientToken(): string | null
export function savePatientSession(loginData: any): void
export function clearPatientSession(): void
export async function loginWithPhone(phone: string, code: string, captchaToken: string): Promise<any>
export async function loginWithAccount(username: string, password: string): Promise<any>
export async function sendCaptcha(phone: string): Promise<string>  // returns captchaToken
```

### triageService.ts

```typescript
export async function submitTriage(answers: Record<string, string>): Promise<{
  analysis: string[]
  dept: string
}>
```

### appointmentService.ts

```typescript
export async function getDeptCategories(): Promise<DeptCategory[]>
export async function getDoctorList(dept?: string): Promise<DoctorCard[]>
export async function submitAppointment(data: any): Promise<any>
```

### recordsService.ts

```typescript
export async function getRegistrationList(): Promise<any[]>
export async function getMedicalRecords(): Promise<any[]>
export async function getPrescriptions(): Promise<any[]>
export async function getTestResults(): Promise<any[]>
```

### healthService.ts

```typescript
export async function getLatestAdvice(): Promise<any>
export async function generateAdvice(): Promise<any>
```

## Views 改动模式

**改动前**:
```vue
import { postJson, getJson } from '@/api/client'
const data = await postJson('/api/triage/submit', answers)
```

**改动后**:
```vue
import { submitTriage } from '@/services/triageService'
const data = await submitTriage(answers)
```

View 不再包含 API 路径字符串，只调用语义化的 Service 函数。

## 推广计划

### Phase 1: ai-cloud-brain-therapy（优先）
实现上述 5 个 Service，更新对应的 10+ 个 View。

### Phase 2: doctor-workstation
按同样模式构建 services/，覆盖 30+ 个 API 函数。

### Phase 3: admin-management
按同样模式构建 services/，覆盖 CRUD 操作。

## 不变的部分

- `api/client.ts`  保留为纯 HTTP 工具（apiRequest / postJson / getJson）
- `src/mock/`      保留为 Mock 数据源
- `config/index.ts` 保留为统一配置入口
- Service 函数签名对 View 透明，不引入额外复杂度
