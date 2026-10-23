// Browser integration checks with intercepted API fixtures; never writes to a live backend.
// ADMIN_PREVIEW_URL defaults to the local production preview. PLAYWRIGHT_MODULE can point to a bundled installation.
import { createRequire } from 'node:module'
import { mkdir } from 'node:fs/promises'
import assert from 'node:assert/strict'
import { fileURLToPath } from 'node:url'
const require=createRequire(import.meta.url)
const { chromium }=require(process.env.PLAYWRIGHT_MODULE || 'playwright')
const browser=await chromium.launch({headless:true,...(process.env.CHROMIUM_EXECUTABLE?{executablePath:process.env.CHROMIUM_EXECUTABLE}:{})})
const page=await browser.newPage({viewport:{width:1512,height:1050}})
const errors=[];const reports=[];const tasks=[];const events=[]
page.on('pageerror',error=>errors.push(error.message))
const finding={id:'finding-1',scene:'OVERVIEW',title:'复核高风险处方',evidence:'浏览器测试数据：2026-09-01 至 2026-09-22，高风险处方 2 张。',actionPath:'/statistics/prescriptions',decision:'PENDING',createdAt:'2026-09-22T09:00:00',taskId:null}
const scenes=['OVERVIEW','SCHEDULES','DRUGS','PRESCRIPTIONS','VISITS'].map(scene=>({scene,enabled:false,instruction:'',revision:0}))
await page.addInitScript(()=>{localStorage.setItem('adminToken','browser-test-fixture');localStorage.setItem('adminInfo',JSON.stringify({name:'验收测试',roleName:'管理原型联调'}))})
await page.route('**/api/**',async route=>{
  const request=route.request(),url=new URL(request.url()),body=request.postDataJSON();let data=[]
  const path=url.pathname.replace('/api/admin/intelligence','')
  if(path==='/report'){
    reports.push(body);data={...body,generatedAt:'2026-09-22T09:00:00',facts:{overview:{visitCount:120,completedVisitCount:98,highRiskCount:2},pharmacy:{inventoryWarningCount:3},prescriptions:{prescriptionCount:80,highRiskCount:2,approvedCount:70,rejectedCount:2},trend:{labels:['2026-09-20','2026-09-21','2026-09-22'],series:[{name:'挂号量',data:[35,42,43]},{name:'完成门诊量',data:[30,34,34]}]},riskChart:{labels:['低风险','中风险','高风险','未评估'],series:[{name:'处方数量',data:[60,8,2,10]}]},forecast:{status:'INSUFFICIENT_DATA',message:'需要连续八周完整日统计',points:[]}},limitations:['浏览器验收夹具，不是真实医院数据。'],insights:[finding]}
  }else if(path==='/explain')data={text:'此场景尚未启用 AI，请在 AI 应用配置中启用。',modelUsed:false,status:'DISABLED'}
  else if(url.pathname==='/api/admin/departments')data=[{departmentId:1,name:'神经内科'}]
  else if(url.pathname==='/api/admin/users/admins')data=[{adminAccountId:1,name:'验收负责人',enabled:true}]
  else if(path==='/tasks'&&request.method()==='POST'){finding.taskId='task-1';finding.decision='ACCEPTED';const task={id:'task-1',insightId:finding.id,title:finding.title,evidence:finding.evidence,actionPath:finding.actionPath,ownerName:'验收负责人',ownerId:body.ownerId,dueDate:body.dueDate,status:'PENDING',resultNote:'',version:0};tasks.push(task);data=task}
  else if(path==='/tasks')data=tasks
  else if(path==='/insights')data=[finding]
  else if(path.endsWith('/transition')){Object.assign(tasks[0],{status:body.status,resultNote:body.note,version:tasks[0].version+1});events.push({state:body.status,note:body.note,actorId:1,createdAt:'2026-09-22T09:05:00'});data={updated:true}}
  else if(path.endsWith('/events'))data=events
  else if(path==='/scenes'){if(body){Object.assign(scenes.find(s=>s.scene===body.scene),body,{revision:body.revision+1});data=scenes.find(s=>s.scene===body.scene)}else data=scenes}
  else if(path==='/monitoring')data={realCount:0,mockCount:0,successRate:null,p95Millis:null,cost:null,logs:[],note:'测试空数据边界'}
  else if(path==='/outcomes')data={suggestions:1,accepted:1,rejected:0,adoptionRate:100,tasks:1,completed:1,completionRate:100,note:'浏览器验收数据'}
  else if(path==='/knowledge-updates')data={sources:[],candidates:[],externalSources:[]}
  await route.fulfill({json:{code:200,message:'ok',data}})
})
try{
  const base=process.env.ADMIN_PREVIEW_URL||'http://127.0.0.1:4182'
  await page.goto(base);await page.getByText('让每一项数据，成为可执行的行动').waitFor()
  await page.getByRole('button',{name:'AI 解读',exact:true}).click()
  await page.getByText('此场景尚未启用 AI，请在 AI 应用配置中启用。').waitFor()
  await page.getByRole('button',{name:'转为任务',exact:true}).click()
  await page.getByRole('dialog').locator('.el-select').first().click();await page.getByRole('option',{name:'验收负责人'}).click()
  await page.getByRole('button',{name:'创建任务',exact:true}).click();await page.getByRole('link',{name:'查看任务',exact:true}).waitFor()
  const out=new URL('../docs/design/admin-stitch/implementation/',import.meta.url);await mkdir(out,{recursive:true})
  await page.screenshot({path:fileURLToPath(new URL('overview-fixture.png',out)),fullPage:true})
  await page.getByRole('link',{name:'门诊量趋势',exact:true}).click();await page.getByText('门诊趋势与需求分析',{exact:true}).waitFor()
  await page.waitForFunction(()=>document.querySelector('.ai-eyebrow')?.textContent?.includes('云脑'))
  await page.getByLabel('开始日期',{exact:true}).fill('2026-08-01');await page.getByRole('button',{name:'应用筛选'}).click()
  await page.getByText('2026-08-01 —').waitFor();assert.equal(reports.at(-1).scene,'VISITS');assert.equal(reports.at(-1).startDate,'2026-08-01')
  await page.getByRole('link',{name:'处方风险',exact:true}).click();await page.getByText('处方风险与质量管理',{exact:true}).waitFor();await page.getByText('AI · 处方风险',{exact:true}).waitFor();assert.equal(reports.at(-1).scene,'PRESCRIPTIONS')
  await page.getByRole('link',{name:'建议与任务中心',exact:true}).first().click();await page.getByRole('button',{name:'查看详情'}).click();await page.getByRole('button',{name:'开始 / 退回处理'}).click()
  await page.getByRole('button',{name:'提交验收'}).waitFor();await page.getByRole('textbox').last().fill('处理完成并核对业务记录');await page.getByRole('button',{name:'提交验收'}).click()
  await page.getByRole('button',{name:'验收完成'}).waitFor();await page.getByRole('textbox').last().fill('管理员验收通过');await page.getByRole('button',{name:'验收完成'}).click()
  await page.getByText('最近结果：管理员验收通过').waitFor();assert.equal(tasks[0].status,'COMPLETED');assert.equal(events.length,3)
  await page.keyboard.press('Escape')
  for(const [path,title] of [['/schedules','排班管理'],['/drugs','药品管理'],['/ai/config','AI 应用配置'],['/ai/monitoring','AI 运行监控'],['/ai/outcomes','AI 成效看板'],['/knowledge-base','知识库管理']]){await page.goto(base+path);await page.getByRole('heading',{name:title,exact:true}).waitFor()}
  await page.getByText('来源检查、变更摘要与审核发布').waitFor()
  await page.goto(base);await page.getByText('让每一项数据，成为可执行的行动').waitFor();await page.setViewportSize({width:390,height:844});await page.waitForFunction(()=>document.querySelector('.sidebar').getBoundingClientRect().right<=0)
  await page.screenshot({path:fileURLToPath(new URL('mobile-fixture.png',out)),fullPage:true})
  assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>window.innerWidth),false,'mobile viewport overflows')
  assert.equal(await page.locator('.main-content').evaluate(e=>e.scrollWidth>e.clientWidth),false,'mobile content is clipped')
  assert.deepEqual(errors,[]);console.log(JSON.stringify({passed:true,checks:['scene navigation','date filters','AI unavailable state','task creation and completion','management routes','knowledge updates','mobile layout'],reportRequests:reports.length},null,2))
}catch(error){console.error((await page.locator('body').innerText()).slice(-4500));throw error}finally{await browser.close()}
