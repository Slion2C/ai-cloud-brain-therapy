import { createRequire } from 'node:module'
import assert from 'node:assert/strict'
const require=createRequire(import.meta.url)
const {chromium}=require(process.env.PLAYWRIGHT_MODULE||'playwright')
const browser=await chromium.launch({headless:true,...(process.env.CHROMIUM_EXECUTABLE?{executablePath:process.env.CHROMIUM_EXECUTABLE}:{})})
const doctorSession=JSON.parse(process.env.DEVICE_TEST_DOCTOR_SESSION),adminSession=JSON.parse(process.env.DEVICE_TEST_ADMIN_SESSION)
const id=Number(process.env.DEVICE_TEST_ORDER_ID),code=process.env.DEVICE_TEST_CODE
const errors=[]
try {
  const context=await browser.newContext({viewport:{width:1512,height:1050}})
  await context.addInitScript(({doctorSession,adminSession})=>{
    localStorage.setItem('doctorToken',doctorSession.token);localStorage.setItem('doctorInfo',JSON.stringify(doctorSession.doctor));localStorage.setItem('doctorRoleId',doctorSession.doctor.roleId)
    localStorage.setItem('adminToken',adminSession.token);localStorage.setItem('adminInfo',JSON.stringify(adminSession.admin))
  },{doctorSession,adminSession})
  const doctor=await context.newPage(),admin=await context.newPage()
  for(const page of [doctor,admin])page.on('pageerror',e=>errors.push(e.message))
  await doctor.goto(`http://localhost:5174/orders/${id}/result`)
  const panel=doctor.locator('.device-panel')
  await panel.getByRole('combobox').click()
  await doctor.getByRole('option',{name:new RegExp(code)}).click()
  await panel.getByRole('button',{name:'确认设备并开始检查',exact:true}).click()
  await panel.getByText('执行医生：',{exact:false}).waitFor()
  await admin.goto('http://localhost:4000/device-usage')
  const row=admin.locator('.el-table__body tr').filter({hasText:code+'-2'})
  await row.getByText('医生操作',{exact:true}).waitFor()
  assert.match(await row.innerText(),/检查中/)
  await doctor.locator('#result-summary').fill('SYNTHETIC DEVICE TEST - NOT A CLINICAL REPORT')
  await doctor.locator('#result-interpretation').fill('SYNTHETIC TEST ONLY')
  await doctor.getByRole('button',{name:'提交完成',exact:true}).click()
  await doctor.locator('.completed-card').waitFor()
  await admin.getByRole('button',{name:'查询 / 刷新'}).click()
  await row.getByText('已完成',{exact:true}).waitFor()
  assert.doesNotMatch(await row.innerText(),/未记录/)
  await admin.setViewportSize({width:390,height:844})
  await admin.getByRole('heading',{name:'设备使用记录',exact:true}).waitFor()
  assert.deepEqual(errors,[])
  console.log('PASS: real browser device selection -> start -> report completion -> administrator audit')
} finally {await browser.close()}
