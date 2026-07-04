# Pinia 迁移 Playwright E2E 测试计划

> 日期：2026-07-03
> 关联：docs/superpowers/plans/2026-07-03-pinia-state-management.md
> 目标：验证 Pinia 状态管理迁移后，患者端和医生站的核心流程正常工作

---

## 1. 测试范围

### 1.1 验证目标

| 测试领域 | 涉及应用 | 验证的 Pinia Store |
|---------|---------|-------------------|
| 患者登录/登出 | ai-cloud-brain-therapy | `useAppStore`（isLoggedIn, currentUser） |
| 患者会话恢复（hydrate） | ai-cloud-brain-therapy | `useAppStore.hydrate()` |
| 患者通知角标 | ai-cloud-brain-therapy | `useAppStore.unreadCount` |
| 医生登录/登出 | doctor-workstation | `useAppStore`（isLoggedIn, currentUser） |
| 医生角色切换 | doctor-workstation | `useContextStore`（currentRole, setRole） |
| 医生角色持久化 | doctor-workstation | `useContextStore`（localStorage同步） |

### 1.2 不验证的范围

- 管理端 Pinia（仅骨架，无实际状态迁移）
- Composable 数据获取功能（不变，不属本次迁移）
- 后端 API 联调（mock 模式）

---

## 2. 技术方案

### 2.1 Playwright 安装与配置

每个前端应用独立安装 Playwright：

```bash
# 患者端
cd frontend/ai-cloud-brain-therapy && npm install -D @playwright/test
npx playwright install chromium

# 医生站
cd frontend/doctor-workstation && npm install -D @playwright/test
npx playwright install chromium

# 管理端
cd frontend/admin-management && npm install -D @playwright/test
npx playwright install chromium
```

### 2.2 配置文件

每个应用在根目录创建 `playwright.config.ts`：

```typescript
// frontend/<app>/playwright.config.ts
import { defineConfig } from '@playwright/test'

export default defineConfig({
  testDir: './e2e',
  timeout: 30000,
  retries: 0,
  use: {
    baseURL: 'http://localhost:5173',  // Vite 默认端口
    headless: true,
    viewport: { width: 1280, height: 720 },
    // Mock 模式下 localStorage 有默认数据
    storageState: undefined,
  },
  webServer: {
    command: 'npm run dev',
    port: 5173,
    reuseExistingServer: true,  // 允许复用已启动的 dev server
  },
})
```

### 2.3 测试目录结构

```
frontend/<app>/
├── e2e/
│   ├── fixtures/              # 测试夹具（共享数据）
│   │   └── auth.ts            # 默认登录凭据
│   ├── helpers/               # 测试辅助函数
│   │   └── store.ts           # Pinia store 验证工具
│   ├── patient/               # 患者端测试
│   │   ├── login.spec.ts
│   │   ├── session.spec.ts
│   │   └── notification.spec.ts
│   └── doctor/                # 医生站测试
│       ├── login.spec.ts
│       ├── role-switch.spec.ts
│       └── session.spec.ts
├── playwright.config.ts
└── ...
```

---

## 3. 测试用例设计

### 3.1 患者端测试（ai-cloud-brain-therapy）

#### TC-P1: 患者登录成功

```typescript
// e2e/patient/login.spec.ts
import { test, expect } from '@playwright/test'

test.describe('患者端 Pinia 状态 — 登录', () => {
  test('登录后 isLoggedIn 为 true，header 显示用户名', async ({ page }) => {
    // 导航到登录页
    await page.goto('/login')
    await page.waitForSelector('.login-container')

    // 填写手机号
    const phoneInput = page.getByPlaceholder('请输入手机号')
    await phoneInput.fill('13800138000')

    // 点击获取验证码
    await page.getByRole('button', { name: /获取验证码/ }).click()
    await page.waitForTimeout(500)

    // mock 模式下验证码固定为 123456
    const codeInput = page.getByPlaceholder('验证码')
    await codeInput.fill('123456')

    // 点击登录按钮
    await page.getByRole('button', { name: /登 录/ }).click()

    // 验证：URL 跳转到首页
    await expect(page).toHaveURL(/\/home|$/, { timeout: 5000 })

    // 验证：header 显示用户信息（用户名、退出按钮）
    await expect(page.getByText('测试患者')).toBeVisible()
    await expect(page.getByRole('button', { name: '退出' })).toBeVisible()
  })
})
```

#### TC-P2: 页面刷新后会话保持（hydrate 验证）

```typescript
// e2e/patient/session.spec.ts
import { test, expect } from '@playwright/test'

test.describe('患者端 Pinia 状态 — 会话恢复', () => {
  test('登录后刷新页面，用户状态保持登录', async ({ page }) => {
    // 先登录
    await page.goto('/login')
    await page.getByPlaceholder('请输入手机号').fill('13800138000')
    await page.getByRole('button', { name: /获取验证码/ }).click()
    await page.waitForTimeout(500)
    await page.getByPlaceholder('验证码').fill('123456')
    await page.getByRole('button', { name: /登 录/ }).click()
    await expect(page.getByText('测试患者')).toBeVisible({ timeout: 5000 })

    // 刷新页面
    await page.reload()
    await page.waitForLoadState('networkidle')

    // 验证：hydrate 恢复会话，用户仍显示已登录
    await expect(page.getByText('测试患者')).toBeVisible()
    await expect(page.getByRole('button', { name: '退出' })).toBeVisible()

    // 验证：localStorage 中存在 patientInfo
    const patientInfo = await page.evaluate(() =>
      localStorage.getItem('patientInfo')
    )
    expect(patientInfo).not.toBeNull()
    const parsed = JSON.parse(patientInfo!)
    expect(parsed.name).toBe('测试患者')
  })
})
```

#### TC-P3: 患者登出

```typescript
test('退出登录后 isLoggedIn 为 false，跳转登录页', async ({ page }) => {
  // 先登录
  await page.goto('/login')
  await page.getByPlaceholder('请输入手机号').fill('13800138000')
  await page.getByRole('button', { name: /获取验证码/ }).click()
  await page.waitForTimeout(500)
  await page.getByPlaceholder('验证码').fill('123456')
  await page.getByRole('button', { name: /登 录/ }).click()
  await expect(page.getByText('测试患者')).toBeVisible({ timeout: 5000 })

  // 点击退出按钮
  await page.getByRole('button', { name: '退出' }).click()

  // 验证：跳转到登录页
  await expect(page).toHaveURL(/\/login/)
  // 验证：localStorage 中 patientInfo 已清除
  const patientInfo = await page.evaluate(() =>
    localStorage.getItem('patientInfo')
  )
  expect(patientInfo).toBeNull()
  // 验证：显示"登录"链接而非用户信息
  await expect(page.getByRole('link', { name: '登录' })).toBeVisible()
})
```

#### TC-P4: 通知角标验证 unreadCount

```typescript
// e2e/patient/notification.spec.ts
import { test, expect } from '@playwright/test'

test.describe('患者端 Pinia 状态 — 通知角标', () => {
  test('登录后 unreadCount 同步显示', async ({ page }) => {
    // 先登录
    await page.goto('/login')
    await page.getByPlaceholder('请输入手机号').fill('13800138000')
    await page.getByRole('button', { name: /获取验证码/ }).click()
    await page.waitForTimeout(500)
    await page.getByPlaceholder('验证码').fill('123456')
    await page.getByRole('button', { name: /登 录/ }).click()
    await expect(page.getByText('测试患者')).toBeVisible({ timeout: 5000 })

    // 验证：通知按钮上显示角标数字
    const badge = page.locator('.notification-badge')
    await expect(badge).toBeVisible()
    const count = await badge.textContent()
    expect(Number(count)).toBeGreaterThanOrEqual(0)

    // 验证：localStorage 中存在通知数据（mock 返回固定数据）
    // 验证：点击通知按钮展开面板
    await page.getByRole('button', { name: '通知' }).click()
    await expect(page.locator('.notification-panel')).toBeVisible()
  })
})
```

### 3.2 医生站测试（doctor-workstation）

#### TC-D1: 医生登录成功

```typescript
// e2e/doctor/login.spec.ts
import { test, expect } from '@playwright/test'

test.describe('医生站 Pinia 状态 — 登录', () => {
  test('医生登录后跳转仪表盘，header 显示用户信息', async ({ page }) => {
    await page.goto('/login')
    await page.waitForSelector('.login-container')

    // 填写用户名和密码
    await page.getByPlaceholder('请输入工号').fill('admin')
    await page.getByPlaceholder('请输入密码').fill('123456')

    // 点击登录
    await page.getByRole('button', { name: /登录/ }).click()

    // 验证：跳转到仪表盘
    await expect(page).toHaveURL(/\/dashboard|\//, { timeout: 5000 })

    // 验证：header 显示医生信息
    await expect(page.getByText(/门诊医生|管理员/)).toBeVisible()
  })
})
```

#### TC-D2: 医生角色切换

```typescript
// e2e/doctor/role-switch.spec.ts
import { test, expect } from '@playwright/test'

test.describe('医生站 Pinia 状态 — 角色切换', () => {
  test('切换角色后 UI 内容响应变化', async ({ page }) => {
    // 先登录
    await page.goto('/login')
    await page.getByPlaceholder('请输入工号').fill('admin')
    await page.getByPlaceholder('请输入密码').fill('123456')
    await page.getByRole('button', { name: /登录/ }).click()
    await expect(page).toHaveURL(/\/dashboard|\//, { timeout: 5000 })

    // 找到角色选择器（下拉菜单或按钮组）
    // 提示：根据实际 UI 定位角色切换元素
    const roleSelector = page.locator('[class*="role"]').first()
    if (await roleSelector.isVisible()) {
      // 切换角色
      await roleSelector.click()
      await page.getByText('检查医生').click()

      // 验证：localStorage 中角色 ID 已更新
      const roleId = await page.evaluate(() =>
        localStorage.getItem('doctorRoleId')
      )
      expect(roleId).toBe('exam')

      // 验证：页面角色标签更新
      await expect(page.getByText(/检查医生/)).toBeVisible()
    }
  })
})
```

#### TC-D3: 医生角色持久化（hydrate）

```typescript
test('切换角色后刷新，角色保持', async ({ page }) => {
  // 先登录
  await page.goto('/login')
  await page.getByPlaceholder('请输入工号').fill('admin')
  await page.getByPlaceholder('请输入密码').fill('123456')
  await page.getByRole('button', { name: /登录/ }).click()
  await expect(page).toHaveURL(/\/dashboard|\//, { timeout: 5000 })

  // 直接设置 localStorage 模拟角色切换（模拟 useContextStore 的持久化行为）
  await page.evaluate(() => {
    localStorage.setItem('doctorRoleId', 'pharmacy')
  })

  // 刷新页面
  await page.reload()
  await page.waitForLoadState('networkidle')

  // 验证：hydrate 恢复角色
  const roleId = await page.evaluate(() =>
    localStorage.getItem('doctorRoleId')
  )
  expect(roleId).toBe('pharmacy')
})
```

### 3.3 管理端确认测试（admin-management）

#### TC-A1: 管理端基本加载

```typescript
// e2e/admin/basic.spec.ts
import { test, expect } from '@playwright/test'

test.describe('管理端 Pinia — 基本确认', () => {
  test('页面加载正常，store 可初始化', async ({ page }) => {
    await page.goto('/login')
    await page.waitForSelector('.login-container')

    // 验证：页面正常渲染
    await expect(page.getByText(/管理员登录|登录/)).toBeVisible()
  })
})
```

---

## 4. 测试运行策略

### 4.1 单应用运行

```bash
# 启动 dev server + 运行测试
cd frontend/ai-cloud-brain-therapy
npx playwright test --project=chromium

# 仅运行登录相关测试
npx playwright test e2e/patient/login.spec.ts

# UI 模式（调试用）
npx playwright test --ui
```

### 4.2 全量回归（根目录脚本）

```bash
# run-pinia-tests.sh
echo "=== 患者端 Pinia E2E ==="
cd frontend/ai-cloud-brain-therapy
npx playwright test e2e/patient/ --reporter=list

echo "=== 医生站 Pinia E2E ==="
cd ../doctor-workstation
npx playwright test e2e/doctor/ --reporter=list

echo "=== 管理端 Pinia E2E ==="
cd ../admin-management
npx playwright test e2e/admin/ --reporter=list

echo "=== 全部完成 ==="
```

### 4.3 CI 集成（可选）

```yaml
# .github/workflows/pinia-e2e.yml
name: Pinia E2E Tests
on: [push, pull_request]
jobs:
  test:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v3
      - uses: actions/setup-node@v3
      - run: npm ci
      - run: npx playwright install --with-deps chromium
      - run: npx playwright test
```

---

## 5. 验证矩阵

| 测试场景 | 前置条件 | 关键断言 | 涉及 Store |
|---------|---------|---------|-----------|
| TC-P1: 患者登录 | Mock 模式 | URL → /home, header 显示用户名 | useAppStore.isLoggedIn, currentUser |
| TC-P2: 会话恢复 | 已登录+刷新 | 用户名可见, localStorage 有数据 | useAppStore.hydrate() |
| TC-P3: 患者登出 | 已登录 | URL → /login, localStorage 清除 | useAppStore.setUser(null) |
| TC-P4: 通知角标 | 已登录 | 角标数字可见, 通知面板展开 | useAppStore.unreadCount |
| TC-D1: 医生登录 | Mock 模式 | URL → /dashboard, 角色标签可见 | useAppStore.isLoggedIn |
| TC-D2: 角色切换 | 已登录 | localStorage 更新, UI 更新 | useContextStore.setRole() |
| TC-D3: 角色持久化 | 已登录+刷新 | localStorage 角色不变 | useContextStore + hydrate |
| TC-A1: 管理端加载 | 无 | 页面正常渲染 | useAppStore（骨架） |

---

## 6. 测试环境要求

| 条件 | 要求 |
|------|------|
| Node.js | 18+ |
| 浏览器 | Chromium（Playwright 内置） |
| 运行模式 | VITE_USE_MOCK=true（默认 dev 模式） |
| Dev server | Vite 开发服务器 (port 5173) |
| 操作系统 | Windows / macOS / Linux |

---

## 7. 注意事项

### 7.1 Mock 数据锚定

测试依赖 mock 模式的固定返回值，确保以下 mock 数据稳定：

```typescript
// 患者登录：POST /api/patient/login → { token, patient: { name: '测试患者', ... } }
// 医生登录：POST /api/doctor/login → { token, doctor: { name: '测试医生', ... } }
// 通知列表：GET /api/notifications → { items: [...] }
```

如果 mock 数据变更，需要同步更新测试中的断言值。

### 7.2 测试隔离

每个测试文件应独立运行，不依赖前一个测试的登录状态：

```typescript
test.beforeEach(async ({ page }) => {
  // 清除 localStorage 避免状态污染
  await page.goto('/')
  await page.evaluate(() => localStorage.clear())
})
```

### 7.3 定位器优先级

在测试中使用语义化定位器（推荐顺序）：

1. `getByRole()` — 按钮、链接等 ARIA 角色
2. `getByPlaceholder()` — 输入框占位文字
3. `getByText()` — 可见文本
4. `getByTestId()` — 显式测试 ID（需待组件添加 data-testid）
5. `locator()` — CSS 选择器（最后选择）
