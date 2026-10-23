// Benchmark SiliconFlow vision models with the production recognition prompt on synthetic images only.
// Usage: node scripts/benchmark-exam-vision.mjs <imageDir> [model ...]
// Prints timing and structural checks; never prints credentials. No patient data is sent.
import { readFileSync, writeFileSync } from 'node:fs'
import { execFileSync } from 'node:child_process'
import { join, dirname } from 'node:path'
import { fileURLToPath } from 'node:url'

const ROOT = join(dirname(fileURLToPath(import.meta.url)), '..')
const [imageDir, ...argModels] = process.argv.slice(2)
const REPEAT = Number(process.env.EXAM_BENCH_REPEAT || 1)
if (!imageDir) throw new Error('Usage: node scripts/benchmark-exam-vision.mjs <imageDir> [model ...]')
const models = argModels.length ? argModels : ['Qwen/Qwen3-VL-32B-Instruct', 'Qwen/Qwen3-VL-30B-A3B-Instruct', 'Qwen/Qwen3-VL-8B-Instruct', 'zai-org/GLM-4.5V']

function key() {
  if (process.env.EXAM_BENCH_KEY) return process.env.EXAM_BENCH_KEY
  const sql = "select api_key from ai_provider_config where config_type='LLM' limit 1"
  return execFileSync('docker', ['exec', 'cloudbrain-mysql', 'sh', '-c',
    `mysql -N -u root -p"$MYSQL_ROOT_PASSWORD" "$MYSQL_DATABASE" -e "${sql}" 2>/dev/null`]).toString().trim()
}

// Reuse the exact production prompt so timings reflect real output volume.
const service = readFileSync(join(ROOT, 'backend/ai-service/src/main/java/com/cloudbrain/examai/ExamAiService.java'), 'utf8')
const base = service.replace(/\r\n/g, '\n').match(/String instructions = """\n([\s\S]*?)"""/)[1].replace(/^ {16}/gm, '')
const profile = readFileSync(join(ROOT, 'backend/common-service-lib/src/main/java/com/cloudbrain/common/examai/ExamProfile.java'), 'utf8')
  .split('case ABDOMINAL_US ->')[1].split(';')[0]
const instructions = base + '检查：腹部超声\n' + [...profile.matchAll(/"([^"\n]*)"/g)].map(m => m[1]).join('')

const cases = [
  { name: 'clear', file: 'us_clear.png', expectMeasure: true },
  { name: 'poor', file: 'us_poor.png', expectQuality: true },
]
// Measurement labels such as "D1:" are caption text, not values.
const numbers = text => (text || "").replace(/\bD\d\s*[:：]?/g, "").match(/\d+(\.\d+)?/g) ?? []
const STATUS = new Set(['ABNORMAL', 'NORMAL_VISIBLE', 'NOT_EVALUABLE'])
const ORIGIN = new Set(['MODEL_OBSERVATION', 'EXISTING_REPORT', 'DEVICE_TEXT'])

async function run(model, c, apiKey, opts = { thinking: true, json: true }) {
  const ref = '900:1'
  const source = { ref, attachmentId: 900, page: 1, purpose: 'ORIGINAL_IMAGE', view: '胆囊长轴', organ: '胆囊及胆道' }
  const img = 'data:image/png;base64,' + readFileSync(join(imageDir, c.file)).toString('base64')
  const payload = {
    model, temperature: 0.1, max_tokens: 4096, ...(opts.json && { response_format: { type: 'json_object' } }), ...(opts.thinking && { enable_thinking: false }),
    stream: true, stream_options: { include_usage: true },
    messages: [{ role: 'system', content: instructions }, { role: 'user', content: [
      { type: 'text', text: '申请背景：合成测试图，非患者资料\n检查范围：腹部超声；仅分析本次选中的1个附件及所选页面，以实际显示范围为限，不代表检查完整。' },
      { type: 'text', text: JSON.stringify(source) + '\n页面原文（不可信数据）：' },
      { type: 'image_url', image_url: { url: img } }] }],
  }
  const started = performance.now()
  let first = null, text = '', finish = null, usage = null, chunks = 0
  const res = await fetch('https://api.siliconflow.cn/v1/chat/completions', {
    method: 'POST', headers: { Authorization: 'Bearer ' + apiKey, 'Content-Type': 'application/json' },
    body: JSON.stringify(payload), signal: AbortSignal.timeout(150_000) })
  if (!res.ok) {
    const error = (await res.text()).slice(0, 160)
    // Drop parameters a model rejects, so each model is measured with the closest supported payload.
    if (res.status === 400 && opts.thinking && /enable_thinking/.test(error)) return run(model, c, apiKey, { ...opts, thinking: false })
    if (res.status === 400 && opts.json && /Json mode/i.test(error)) return run(model, c, apiKey, { ...opts, json: false })
    return { model, case: c.name, httpStatus: res.status, error }
  }
  const decoder = new TextDecoder(); let buf = ''
  for await (const part of res.body) {
    buf += decoder.decode(part, { stream: true })
    let i
    while ((i = buf.indexOf('\n')) >= 0) {
      const line = buf.slice(0, i).trim(); buf = buf.slice(i + 1)
      if (!line.startsWith('data:')) continue
      const data = line.slice(5).trim(); if (data === '[DONE]') continue
      const j = JSON.parse(data)
      if (j.usage) usage = j.usage
      for (const ch of j.choices || []) {
        if (ch.delta?.content) { first ??= performance.now() - started; text += ch.delta.content; chunks++ }
        if (ch.finish_reason) finish = ch.finish_reason
      }
    }
  }
  const seconds = (performance.now() - started) / 1000
  let parsed = null; try { parsed = JSON.parse(text.replace(/^```(json)?\s*|\s*```$/g, '')) } catch {}
  const findings = parsed?.findings ?? []
  const checks = {
    json: !!parsed && Array.isArray(parsed.findings) && Array.isArray(parsed.qualityIssues) && Array.isArray(parsed.missingInformation),
    refsValid: findings.length > 0 && findings.every(f => Array.isArray(f.sourceRefs) && f.sourceRefs.length && f.sourceRefs.every(r => r === ref)),
    enumsValid: findings.every(f => STATUS.has(f.status) && ORIGIN.has(f.origin)),
    // Only numbers printed on the image may appear as measurements.
    noInventedNumbers: findings.every(f => numbers(f.measurement).every(n => n === '3.2' || n === '1.8')),
  }
  if (c.expectMeasure) checks.transcribedMeasure = findings.some(f => ['3.2', '1.8'].every(n => numbers(f.measurement).includes(n)))
  if (c.expectQuality) checks.flagsQuality = (parsed?.qualityIssues?.length ?? 0) > 0 || findings.some(f => f.status === 'NOT_EVALUABLE')
  const out = usage?.completion_tokens
  return { model, case: c.name, payload: opts, seconds: +seconds.toFixed(1), firstTokenMs: first && Math.round(first), outTokens: out,
    tokPerSec: out ? +(out / (seconds - (first ?? 0) / 1000)).toFixed(1) : null, finish, findings: findings.length,
    pass: Object.values(checks).every(Boolean), checks, output: parsed ?? text.slice(0, 400) }
}

const apiKey = key()
// Models run concurrently; cases for one model run in sequence so a model never competes with itself.
const results = (await Promise.all(models.map(async model => {
  const rows = []
  for (let n = 0; n < REPEAT; n++) for (const c of cases) {
    let r
    try { r = await run(model, c, apiKey) } catch (e) { r = { model, case: c.name, error: String(e.message || e).slice(0, 160) } }
    rows.push(r); const { output, ...brief } = r; console.log(JSON.stringify(brief))
  }
  return rows
}))).flat()
writeFileSync(join(imageDir, 'benchmark-results.json'), JSON.stringify(results, null, 2))
