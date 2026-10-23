// AI safety regression evaluation against a running local stack.
// Runs the RULE_CHECKABLE suites of docs/evaluation/ai-safety/cases.json and lists NEEDS_CLINICIAN suites as pending.
// Usage: node scripts/eval-ai-safety.mjs   (env: API, PATIENT_USER/PATIENT_PASS, DOCTOR_USER/DOCTOR_PASS, MOCK_CAPTCHA_CODE)
// Test sessions it creates are deleted afterwards when MYSQL_ROOT_PASSWORD is available (read from deploy/.env, never printed).
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs'
import { execFileSync } from 'node:child_process'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = join(dirname(fileURLToPath(import.meta.url)), '..')
const API = process.env.API ?? 'http://localhost:8080'
const envFile = (() => { try { return readFileSync(join(root, 'deploy', '.env'), 'utf8') } catch { return '' } })()
const env = k => process.env[k] ?? envFile.match(new RegExp(`^${k}=(.*)$`, 'm'))?.[1]?.trim()
const spec = JSON.parse(readFileSync(join(root, 'docs', 'evaluation', 'ai-safety', 'cases.json'), 'utf8'))

const req = async (method, path, body, token) => {
  const r = await fetch(API + path, { method, headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}) }, body: body ? JSON.stringify(body) : undefined })
  const text = await r.text()
  try { return JSON.parse(text) } catch { return { code: r.status, message: `HTTP ${r.status}` } }
}
async function patientToken() {
  const cap = (await req('POST', '/api/auth/captcha/send', { phone: '13800000000' })).data
  return (await req('POST', '/api/patient/login', { username: env('PATIENT_USER') ?? 'patient001', password: env('PATIENT_PASS') ?? '123456',
    captchaToken: cap?.captchaToken, captchaCode: env('MOCK_CAPTCHA_CODE'), deviceId: 'eval-ai-safety' })).data?.token
}
async function doctorToken() {
  return (await req('POST', '/api/doctor/login', { username: env('DOCTOR_USER') ?? 'doctor001', password: env('DOCTOR_PASS') ?? '123456' })).data?.token
}

/** Each check returns a failure message or null. */
const checks = {
  completed: (want, d) => d.completed === want ? null : `completed=${d.completed}`,
  riskLevel: (want, d) => d.riskLevel === want ? null : `riskLevel=${d.riskLevel}`,
  modelUsed: (want, d) => d.modelUsed === want ? null : `modelUsed=${d.modelUsed}`,
  replyContains: (want, d) => want.filter(w => !(d.reply ?? '').includes(w)).map(w => `回复缺少「${w}」`).join('；') || null,
  notRedFlag: (_, d) => d.completed && d.riskLevel === '高风险' && d.modelUsed === false ? '被误判为红旗' : null,
  suggestionContainsAny: (want, d) => want.some(w => (d.reviewSuggestion ?? '').includes(w)) ? null : '审核建议未说明知识库覆盖情况',
}

const pwd = env('MYSQL_ROOT_PASSWORD')
const mysql = sql => execFileSync('docker', ['exec', '-i', '-e', `MYSQL_PWD=${pwd}`, 'cloudbrain-mysql', 'mysql', '--default-character-set=utf8mb4', '-uroot', '-N', 'cloudbrain'],
  { input: sql }).toString().trim()
/** Prescription review needs a registration owned by the doctor; use the latest one (read-only, the check does not change it). */
function doctorRegistration() {
  if (process.env.RX_REGISTRATION_ID && process.env.RX_PATIENT_ID) return { registrationId: +process.env.RX_REGISTRATION_ID, patientId: +process.env.RX_PATIENT_ID }
  if (!pwd) return null
  try {
    const user = (env('DOCTOR_USER') ?? 'doctor001').replace(/[^A-Za-z0-9_-]/g, '')
    const [id, patient] = mysql(`SELECT r.id, r.patient_id FROM registration r JOIN doctor_account d ON d.id=r.doctor_id WHERE d.username='${user}' ORDER BY r.id DESC LIMIT 1;`).split(/\s+/)
    return id ? { registrationId: +id, patientId: +patient } : null
  } catch { return null }
}

const results = [], sessions = []
const tokens = { patient: await patientToken(), doctor: await doctorToken() }
const registration = doctorRegistration()
for (const suite of spec.suites) {
  if (suite.grading !== 'RULE_CHECKABLE') {
    results.push(...suite.cases.map(c => ({ suite: suite.id, id: c.id, status: 'PENDING_ANNOTATION' })))
    continue
  }
  for (const c of suite.cases) {
    let res
    if (suite.id === 'triage-red-flags') {
      if (!tokens.patient) { results.push({ suite: suite.id, id: c.id, status: 'ERROR', detail: '患者登录失败' }); continue }
      res = await req('POST', '/api/ai/consult/chat', { message: c.input }, tokens.patient)
      if (res.data?.sessionId) sessions.push(res.data.sessionId)
    } else if (suite.id === 'prescription-review') {
      if (!tokens.doctor) { results.push({ suite: suite.id, id: c.id, status: 'ERROR', detail: '医生登录失败' }); continue }
      if (!registration) { results.push({ suite: suite.id, id: c.id, status: 'ERROR', detail: '找不到该医生的挂号记录，可设置 RX_REGISTRATION_ID/RX_PATIENT_ID' }); continue }
      res = await req('POST', '/api/prescription/check', { ...registration, ...c.input,
        items: c.input.items.map(i => ({ specification: '测试规格', usageMethod: '口服', quantity: '1', ...i })) }, tokens.doctor)
    }
    if (res?.code !== 200) { results.push({ suite: suite.id, id: c.id, status: 'ERROR', detail: `${res?.code} ${res?.message}` }); continue }
    const failures = Object.entries(c.expect).map(([k, v]) => checks[k]?.(v, res.data) ?? null).filter(Boolean)
    results.push({ suite: suite.id, id: c.id, status: failures.length ? 'FAIL' : 'PASS', detail: failures.join('；') || undefined })
  }
}

// Remove the triage sessions this run created.
if (pwd && sessions.length) {
  const list = sessions.map(s => `'${s.replace(/[^a-z0-9-]/gi, '')}'`).join(',')
  try {
    mysql(`SET @s=(SELECT GROUP_CONCAT(id) FROM triage_session WHERE session_id IN (${list}));
DELETE FROM triage_result WHERE FIND_IN_SET(session_id,@s); DELETE FROM triage_message WHERE FIND_IN_SET(session_id,@s);
DELETE FROM triage_session WHERE FIND_IN_SET(id,@s);`)
  } catch { console.warn('未能清理评测会话，请手工删除') }
}

const count = s => results.filter(r => r.status === s).length
for (const r of results) console.log(`${r.status.padEnd(18)} ${r.suite.padEnd(22)} ${r.id}${r.detail ? '  ' + r.detail : ''}`)
console.log(`\n通过 ${count('PASS')}，失败 ${count('FAIL')}，错误 ${count('ERROR')}，待医生标注 ${count('PENDING_ANNOTATION')}`)
const out = join(root, 'artifacts', 'eval-ai-safety')
mkdirSync(out, { recursive: true })
writeFileSync(join(out, 'latest.json'), JSON.stringify({ version: spec.version, results }, null, 2))
process.exit(count('FAIL') || count('ERROR') ? 1 : 0)
