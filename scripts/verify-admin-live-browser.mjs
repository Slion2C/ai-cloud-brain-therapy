// Authenticated browser checks against the deployed services, without API interception.
import { createRequire } from 'node:module'
import { mkdir,writeFile } from 'node:fs/promises'
import { fileURLToPath } from 'node:url'
import assert from 'node:assert/strict'
const require=createRequire(import.meta.url)
const {chromium}=require(process.env.PLAYWRIGHT_MODULE||'playwright')
const browser=await chromium.launch({headless:true,...(process.env.CHROMIUM_EXECUTABLE?{executablePath:process.env.CHROMIUM_EXECUTABLE}:{})})
const page=await browser.newPage({viewport:{width:1512,height:1050}})
const base=process.env.ADMIN_BASE_URL||'http://127.0.0.1:4000'
const issues=[],checks=[]
page.on('pageerror',e=>issues.push(e.message))
page.on('response',r=>{if(r.url().includes('/api/')&&r.status()>=400)issues.push(`${r.status()} ${new URL(r.url()).pathname}`)})
try{
 await page.goto(base+'/login')
 await page.getByPlaceholder('请输入管理员账号').fill(process.env.ADMIN_SMOKE_USERNAME||'admin')
 await page.getByPlaceholder('请输入密码').fill(process.env.ADMIN_SMOKE_PASSWORD||'admin123')
 await page.getByLabel('记住账号').check()
 await page.getByRole('button',{name:'登 录',exact:true}).click()
 await page.waitForURL(base+'/')
 await page.locator('.ai-panel').getByText('更新于',{exact:false}).waitFor()
 assert.equal(await page.evaluate(()=>Object.hasOwn(JSON.parse(localStorage.getItem('admin_login_remember')||'{}'),'password')),false)
 checks.push('real login and overview; remembered account contains no password')
 const out=new URL('../artifacts/admin-deploy/',import.meta.url);await mkdir(out,{recursive:true})
 await page.screenshot({path:fileURLToPath(new URL('overview-live.png',out)),fullPage:true})
 for(const [path,api] of [['/schedules','/intelligence/report'],['/drugs','/intelligence/report'],['/statistics/visits','/intelligence/report'],['/statistics/prescriptions','/intelligence/report'],['/ai/tasks','/intelligence/tasks'],['/ai/config','/intelligence/scenes'],['/ai/monitoring','/intelligence/monitoring'],['/ai/outcomes','/intelligence/outcomes'],['/knowledge-base','/intelligence/knowledge-updates']]){
  const response=page.waitForResponse(r=>r.url().includes(api)&&r.status()===200)
  await page.goto(base+path);await response
  const alerts=await page.locator('.el-alert--error').allTextContents();assert.deepEqual(alerts,[],path+' displayed an error')
  checks.push(path)
 }
 await page.getByText('来源检查、变更摘要与审核发布').waitFor()
 await page.getByRole('button',{name:'查看与审核'}).first().click()
 await page.getByText('更新证据与审核',{exact:true}).waitFor();checks.push('knowledge candidate detail')
 await page.keyboard.press('Escape')
 await page.goto(base+'/');await page.locator('.ai-panel').getByText('更新于',{exact:false}).waitFor()
 await page.getByRole('button',{name:'✧ AI 管理助手',exact:true}).click()
 await page.getByText('AI 管理助手',{exact:true}).waitFor();checks.push('global assistant')
 await page.keyboard.press('Escape');await page.setViewportSize({width:390,height:844})
 await page.waitForFunction(()=>document.querySelector('.sidebar').getBoundingClientRect().right<=0)
 assert.equal(await page.locator('.main-content').evaluate(e=>e.scrollWidth>e.clientWidth),false)
 await page.locator('#sidebar-toggle').click();await page.getByRole('button',{name:'关闭导航'}).click()
 await page.waitForFunction(()=>document.querySelector('.sidebar').getBoundingClientRect().right<=0)
 checks.push('mobile navigation and layout')
 assert.deepEqual(issues,[])
 const result={passed:true,checkedAt:new Date().toISOString(),base,checks}
 await writeFile(new URL('browser-verification.json',out),JSON.stringify(result,null,2))
 console.log(JSON.stringify(result,null,2))
}finally{await browser.close()}
