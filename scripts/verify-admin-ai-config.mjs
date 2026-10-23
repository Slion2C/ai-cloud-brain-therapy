import { createRequire } from 'node:module'
import assert from 'node:assert/strict'
import { fileURLToPath } from 'node:url'

const require = createRequire(import.meta.url)
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || 'playwright')
const browser = await chromium.launch({ headless: true, ...(process.env.CHROMIUM_EXECUTABLE ? { executablePath: process.env.CHROMIUM_EXECUTABLE } : {}) })
const base = process.env.ADMIN_BASE_URL || 'http://127.0.0.1:4001'
const page = await browser.newPage({ viewport: { width: 1440, height: 900 } })

try {
  await page.goto(`${base}/login`)
  await page.getByPlaceholder('请输入管理员账号').fill(process.env.ADMIN_SMOKE_USERNAME || 'admin')
  await page.getByPlaceholder('请输入密码').fill(process.env.ADMIN_SMOKE_PASSWORD || 'admin123')
  await page.getByRole('button', { name: '登 录' }).click()
  await page.waitForURL(`${base}/`)
  await page.goto(`${base}/ai/config`)
  await page.getByRole('heading', { name: 'AI 应用配置' }).waitFor()
  const scenes = page.locator('.ai-config-scene')
  await scenes.first().waitFor()
  assert.equal(await scenes.count(), 5)
  assert.match(await page.locator('.ai-config-summary').innerText(), /待保存修改\s*0/)
  await page.screenshot({ path: fileURLToPath(new URL('../artifacts/admin-deploy/ai-config-desktop.png', import.meta.url)), fullPage: true })

  const first = scenes.first()
  await first.locator('.el-switch').click()
  assert.match(await first.innerText(), /有未保存修改/)
  assert.match(await page.locator('.ai-config-summary').innerText(), /待保存修改\s*1/)
  await first.getByRole('button', { name: '撤销修改' }).click()
  assert.match(await page.locator('.ai-config-summary').innerText(), /待保存修改\s*0/)

  await page.setViewportSize({ width: 390, height: 844 })
  const backdrop = page.locator('.sidebar-backdrop')
  if (await backdrop.isVisible()) await backdrop.click()
  await page.waitForFunction(() => document.querySelector('.sidebar').getBoundingClientRect().right <= 0)
  assert.equal(await page.evaluate(() => document.documentElement.scrollWidth > document.documentElement.clientWidth), false)
  await page.screenshot({ path: fileURLToPath(new URL('../artifacts/admin-deploy/ai-config-mobile.png', import.meta.url)), fullPage: true })
  console.log('AI config: five scenes, edit/undo, desktop and mobile layout passed')
} finally {
  await browser.close()
}
