/**
 * Seeds the ECG and head CT finding-review cases (exam/*.mjs) into the training library.
 * Per case: fictional patient + registration + PROCESSING exam order in MySQL, image upload through the attachment API,
 * a pre-written SUCCEEDED analysis task (no model call), teacher confirmation, then create -> key -> privacy confirmation -> publish.
 * Safe to re-run: published codes are skipped; existing orders, attachments and tasks are reused.
 *
 * Usage (from deploy/training-library):
 *   node seed-exam.mjs --dry-run       validate only
 *   node seed-exam.mjs                 all cases
 *   node seed-exam.mjs EX-ECG-01 ...   only these codes
 * Env: API (default http://localhost:8080), EXAM_USER / EXAM_PASS (default exam001 / 123456),
 *      MYSQL_CONTAINER / MINIO_CONTAINER. The MySQL root password is read from deploy/.env.
 */
import { createHash } from 'node:crypto'
import { execFileSync } from 'node:child_process'
import { readFileSync, statSync } from 'node:fs'
import { basename, dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import ecg from './exam/ecg.mjs'
import headct from './exam/headct.mjs'

const here = dirname(fileURLToPath(import.meta.url))
const API = process.env.API ?? 'http://localhost:8080'
const MYSQL = process.env.MYSQL_CONTAINER ?? 'cloudbrain-mysql'
const MINIO = process.env.MINIO_CONTAINER ?? 'cloudbrain-minio'
const PASSWORD_HASH = '$2b$10$qaBior.MIctvkfkdf9MyyeQprjnGG96CAcyZLfMVyDu61wRrQsMD2'
const VISIT_DATE = '2026-09-28'
const STATUS = { NV: 'NORMAL_VISIBLE', AB: 'ABNORMAL', NE: 'NOT_EVALUABLE' }
// Same set as StagedContracts.PROVENANCE_TYPES; the server refuses to create or publish without one.
const PROVENANCE_TYPES = ['FICTIONAL', 'PUBLIC_DATASET', 'AUTHORIZED_DEIDENTIFIED']
// Per track: exam item, ordering doctor/department, profile label (as in ExamProfile), selection labels, challenge placement.
const TRACK = {
  ECG: { item: 1, doctor: 7, department: 1, fileType: 'ECG', profile: 'ECG_12LEAD', label: '十二导联心电图', organ: '心脏',
    purpose: '评估心律及波形', topic: 'CARDIO', group: 'ECG_12LEAD' },
  IMAGING: { item: 4, doctor: 1, department: 4, fileType: 'CT', profile: 'HEAD_CT', label: '头颅 CT', organ: '头颅',
    purpose: '评估颅内情况', topic: 'NEURO', group: 'HEAD_CT' },
}

const args = process.argv.slice(2)
const dryRun = args.includes('--dry-run')
const only = args.filter(a => !a.startsWith('--'))

const rootPassword = readFileSync(join(here, '..', '.env'), 'utf8').match(/^MYSQL_ROOT_PASSWORD=(.*)$/m)?.[1]?.trim()
function sql(script) {
  return execFileSync('docker', ['exec', '-i', '-e', `MYSQL_PWD=${rootPassword}`, MYSQL, 'mysql', '--default-character-set=utf8mb4', '-uroot', 'cloudbrain', '-N', '-B'],
    { input: script, encoding: 'utf8' }).trim()
}
const q = v => v == null ? 'NULL' : typeof v === 'number' ? String(v) : `'${String(v).replace(/\\/g, '\\\\').replace(/'/g, "\\'")}'`

let token = ''
async function api(method, path, body) {
  const res = await fetch(`${API}${path}`, { method, headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    body: body === undefined ? undefined : JSON.stringify(body) })
  const json = await res.json().catch(() => null)
  if (!json || json.code !== 200) throw new Error(`${method} ${path}: ${json?.message ?? res.status}`)
  return json.data
}

/** Same fingerprint as AttachmentStorageService.objectFingerprint: etag + ':' + size. */
function fingerprint(bucket, key) {
  const out = execFileSync('docker', ['exec', MINIO, 'sh', '-c',
    `mc alias set loc http://localhost:9000 "$MINIO_ROOT_USER" "$MINIO_ROOT_PASSWORD" >/dev/null && mc stat --json "loc/${bucket}/${key}"`], { encoding: 'utf8' })
  const s = JSON.parse(out.trim().split('\n').pop())
  return `${s.etag}:${s.size}`
}

/** Java LocalDateTime.toString of a DB DATETIME(6) shifted from Asia/Shanghai to the service's UTC clock. */
function javaTime(db) {
  const d = new Date(`${db.slice(0, 19).replace(' ', 'T')}Z`); d.setUTCHours(d.getUTCHours() - 8)
  const micros = Number((db.split('.')[1] ?? '0').padEnd(6, '0'))
  const base = d.toISOString().slice(0, 16), sec = d.getUTCSeconds()
  if (sec === 0 && micros === 0) return base
  const frac = micros === 0 ? '' : micros % 1000 === 0 ? `.${String(micros / 1000).padStart(3, '0')}` : `.${String(micros).padStart(6, '0')}`
  return `${base}:${String(sec).padStart(2, '0')}${frac}`
}

function check(file, c) {
  const errs = []
  const images = c.images ?? [[c.image, '十二导联']]
  if (!/^[A-Z0-9-]{1,32}$/.test(c.code)) errs.push('code')
  if (c.title.length > 128) errs.push('title')
  if (!PROVENANCE_TYPES.includes(file.provenanceType)) errs.push('provenanceType')
  if (file.provenance.length > 500 || file.derivation.length > 500) errs.push('provenance/derivation')
  for (const [img] of images) try { statSync(join(here, img)) } catch { errs.push(`missing ${img}`) }
  c.ai.forEach((f, i) => {
    if (!STATUS[f.st] || !f.s || !f.d) errs.push(`ai[${i}] fields`)
    if (!f.ok && !f.why?.length) errs.push(`ai[${i}] needs reasons`)
    if ((f.src ?? []).some(n => n >= images.length)) errs.push(`ai[${i}] src`)
    if (f.m && /mm|ms/.test(f.m) && f.ok) errs.push(`ai[${i}] accepted value`)
  })
  if (!c.ai.some(f => !f.ok)) errs.push('no planted error')
  if (c.teacher.some(([, st]) => !STATUS[st])) errs.push('teacher status')
  return errs
}

/** Fictional patient, registration and PROCESSING exam order; returns the order id. */
function seedOrder(file, c) {
  const t = TRACK[file.track], slug = c.code.replace(/[^A-Z0-9]/g, '')
  const username = `vp-train-${c.code.toLowerCase()}`, regNo = `REGTRAIN${slug}`, orderNo = `EXTRAIN${slug}`
  return sql([
    'START TRANSACTION;',
    `INSERT INTO patient (username,password_hash,name,phone,enabled,created_at,updated_at,age,gender,allergy_history,past_history,current_medication)
     SELECT ${q(username)},${q(PASSWORD_HASH)},${q(`实训虚构${c.no}号`)},${q(`199000099${c.no}`)},0,NOW(6),NOW(6),${c.age},${q(c.gender)},'无','无','无'
     FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM patient WHERE username=${q(username)});`,
    `SET @p=(SELECT id FROM patient WHERE username=${q(username)});`,
    `INSERT INTO registration (registration_no,patient_id,department_id,doctor_id,visit_date,time_slot,symptom_description,status,payment_status,fee_amount,created_at,updated_at,completed_at,row_version)
     SELECT ${q(regNo)},@p,${t.department},${t.doctor},${q(VISIT_DATE)},'上午',${q(c.clinical)},'COMPLETED','PAID',20.00,NOW(6),NOW(6),NOW(6),0
     FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM registration WHERE registration_no=${q(regNo)});`,
    `SET @r=(SELECT id FROM registration WHERE registration_no=${q(regNo)});`,
    `INSERT INTO exam_order (order_no,patient_id,doctor_id,department_id,registration_id,exam_item_id,clinical_diagnosis,purpose,remark,status,created_at,updated_at)
     SELECT ${q(orderNo)},@p,${t.doctor},${t.department},@r,${t.item},${q(c.clinical)},${q(t.purpose)},'实训题库素材，请勿处理','PROCESSING',NOW(6),NOW(6)
     FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM exam_order WHERE order_no=${q(orderNo)});`,
    'COMMIT;',
    `SELECT id FROM exam_order WHERE order_no=${q(orderNo)};`,
  ].join('\n'))
}

/** Uploads and confirms each image once; returns the attachment rows in image order. */
async function seedAttachments(file, c, orderId) {
  const t = TRACK[file.track], rows = []
  for (const [img] of c.images ?? [[c.image]]) {
    const name = basename(img)
    let row = sql(`SELECT id,bucket_name,object_key,DATE_FORMAT(confirmed_at,'%Y-%m-%d %H:%i:%s.%f') FROM exam_attachment
      WHERE order_id=${orderId} AND original_name=${q(name)} AND status='READY' AND confirmed_at IS NOT NULL ORDER BY id DESC LIMIT 1;`)
    if (!row) {
      const bytes = readFileSync(join(here, img))
      const p = await api('POST', '/api/exam-order/attachments/presign', { orderId, fileType: t.fileType, originalName: name, mimeType: 'image/png',
        sizeBytes: bytes.length, description: '实训题库图像' })
      const put = await fetch(p.uploadUrl, { method: 'PUT', headers: { 'Content-Type': 'image/png' }, body: bytes })
      if (!put.ok) throw new Error(`upload ${name}: ${put.status}`)
      await api('POST', '/api/exam-order/attachments/confirm', { attachmentId: p.attachmentId })
      row = sql(`SELECT id,bucket_name,object_key,DATE_FORMAT(confirmed_at,'%Y-%m-%d %H:%i:%s.%f') FROM exam_attachment WHERE id=${p.attachmentId};`)
    }
    const [id, bucket, key, confirmedAt] = row.split('\t')
    rows.push({ id: Number(id), bucket, key, confirmedAt })
  }
  return rows
}

/** Inserts the pre-written analysis as a SUCCEEDED task with the hash the service would compute. */
function seedTask(file, c, orderId, atts) {
  const existing = sql(`SELECT id FROM exam_ai_task WHERE order_id=${orderId} AND kind='ANALYSIS' AND status='SUCCEEDED' ORDER BY id DESC LIMIT 1;`)
  if (existing) return Number(existing)
  const t = TRACK[file.track], views = (c.images ?? [[c.image, '十二导联']]).map(([, v]) => v)
  const selections = atts.map((a, i) => ({ attachmentId: a.id, pages: [], purpose: 'ORIGINAL_IMAGE', view: views[i], organ: t.organ }))
  const sources = atts.map((a, i) => ({ ref: `${a.id}:1`, attachmentId: a.id, page: 1, purpose: 'ORIGINAL_IMAGE', view: views[i], organ: t.organ }))
  let value = JSON.stringify(selections)
  for (const a of atts) value += `|${a.key}|${javaTime(a.confirmedAt)}|${fingerprint(a.bucket, a.key)}`
  const hash = createHash('sha256').update(value, 'utf8').digest('hex')
  const findings = c.ai.map(f => ({ structure: f.s, status: STATUS[f.st], description: f.d, measurement: f.m ?? '', origin: 'MODEL_OBSERVATION',
    sourceRefs: (f.src ?? sources.map((_, i) => i)).map(i => sources[i].ref), limitation: '', lesion3d: null }))
  const result = { sources, analysis: { findings, qualityIssues: c.quality ?? [], missingInformation: file.missing } }
  const scope = `${t.label}；仅分析本次选中的${atts.length}个附件及所选页面，以实际显示范围为限，不代表检查完整。`
  const context = `${c.clinical}；${t.purpose}；`
  return Number(sql(`INSERT INTO exam_ai_task (order_id,doctor_id,kind,profile,status,parent_id,confirmed_version,source_hash,selections_json,scope_text,clinical_context,result_json,review_history_json,created_at,updated_at,row_version)
    VALUES (${orderId},7,'ANALYSIS',${q(t.profile)},'SUCCEEDED',NULL,0,${q(hash)},${q(JSON.stringify(selections))},${q(scope)},${q(context)},${q(JSON.stringify(result))},'[]',NOW(6),NOW(6),0);
    SELECT LAST_INSERT_ID();`))
}

function disagreement(c) {
  const planted = c.ai.map((f, i) => f.ok ? null : `第${i + 1}条「${f.s}」：${f.note}`).filter(Boolean)
  return [`数据集标签（${c.record}）：${c.label}。`, c.extra, `预设错误：${planted.join('；')}`].filter(Boolean).join('\n')
}

async function seedCase(file, c, existing) {
  const t = TRACK[file.track]
  let cs = existing.find(x => x.caseCode === c.code)
  if (cs?.status === 'PUBLISHED') return `${c.code} 已发布，跳过`
  if (!cs) {
    const orderId = Number(seedOrder(file, c))
    const atts = await seedAttachments(file, c, orderId)
    const taskId = seedTask(file, c, orderId, atts)
    const task = await api('GET', `/api/exam-order/exam-doctor/ai/${orderId}/tasks/${taskId}`)
    if (task.status !== 'SUCCEEDED') throw new Error(`${c.code}: 任务状态 ${task.status}（来源校验未通过）`)
    const refs = atts.map(a => `${a.id}:1`)
    if (!task.confirmedFindings?.length) {
      await api('POST', `/api/exam-order/exam-doctor/ai/${orderId}/tasks/${taskId}/confirm`, { version: task.confirmedVersion,
        findings: c.teacher.map(([s, st, d]) => ({ structure: s, status: STATUS[st], description: d, measurement: '', origin: 'DOCTOR', sourceRefs: refs, limitation: '', lesion3d: null })) })
    }
    cs = await api('POST', '/api/training/teacher/cases', { orderId, taskId, caseCode: c.code, title: c.title, category: c.category, scenarioId: c.scenario,
      provenanceType: file.provenanceType, provenance: file.provenance, derivationNote: file.derivation, sortOrder: c.no, topic: t.topic, group: t.group })
  }
  // provenanceType is re-sent so drafts created before it was required can still be published.
  const edited = await api('PUT', `/api/training/teacher/cases/${cs.id}`, {
    answerKey: c.ai.map((f, i) => ({ findingIndex: i, expected: f.ok ? 'ACCEPT' : 'REJECT', keyReasons: f.ok ? [] : f.why, note: f.note ?? null })),
    topic: t.topic, difficulty: c.stars, group: t.group, origin: 'LIBRARY', disagreementNote: disagreement(c), provenanceType: file.provenanceType })
  if (edited.privacyHits?.length) throw new Error(`隐私检查命中：${edited.privacyHits.join('；')}`)
  await api('PUT', `/api/training/teacher/cases/${cs.id}`, { privacyConfirmed: true })
  await api('PUT', `/api/training/teacher/cases/${cs.id}`, { status: 'PUBLISHED' })
  return `${c.code} 已发布（案例 ${cs.id}）`
}

const all = [ecg, headct].flatMap(file => file.cases.map(c => ({ file, c }))).filter(({ c }) => !only.length || only.includes(c.code))
let bad = 0
for (const { file, c } of all) { const e = check(file, c); if (e.length) { bad++; console.log(`${c.code}: ${e.join(', ')}`) } }
if (bad) process.exit(1)
if (dryRun) { console.log(`校验通过：${all.length} 个案例`); process.exit(0) }

token = (await api('POST', '/api/doctor/login', { username: process.env.EXAM_USER ?? 'exam001', password: process.env.EXAM_PASS ?? '123456' })).token
const existing = await api('GET', '/api/training/teacher/cases')
for (const { file, c } of all) {
  try { console.log(await seedCase(file, c, existing)) } catch (e) { bad++; console.log(`${c.code} 失败：${e.message}`) }
}
process.exit(bad ? 1 : 0)
