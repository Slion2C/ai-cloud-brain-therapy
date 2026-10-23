/**
 * Seeds the fictional library cases: visit rows in MySQL, then create -> edit stages -> AI stars -> confirm -> publish
 * through the gateway as a teacher. Safe to re-run: published case codes are skipped, drafts are finished.
 *
 * Usage (from deploy/training-library):
 *   node seed.mjs --dry-run          validate only
 *   node seed.mjs                    all cases in cases/
 *   node seed.mjs SC-CYST-01 ...     only these codes
 *   node seed.mjs cases/a.mjs ...    only these files (codes can be combined)
 *   node seed.mjs --upgrade          also retire the code named in `replaces` once its new version is published
 * Env: API (default http://localhost:8080), TEACHER_USER / TEACHER_PASS (default doctor005 / 123456),
 *      MYSQL_CONTAINER (default cloudbrain-mysql). The MySQL root password is read from deploy/.env.
 */
import { execFileSync } from 'node:child_process'
import { readFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { labKey, snapshot } from './helpers.mjs'
import { check, loadCases } from './validate.mjs'

const here = dirname(fileURLToPath(import.meta.url))
const API = process.env.API ?? 'http://localhost:8080'
const CONTAINER = process.env.MYSQL_CONTAINER ?? 'cloudbrain-mysql'
const DOCTOR_ID = 6, DEPARTMENT_ID = 5 // doctor005, 全科医学科
// bcrypt of a random string: the fictional patients are disabled and cannot log in.
const PASSWORD_HASH = '$2b$10$qaBior.MIctvkfkdf9MyyeQprjnGG96CAcyZLfMVyDu61wRrQsMD2'
const PROVENANCE = {
  STAGED: '虚构患者，教学病例；病史、查体与检验数据均为虚构。',
  LAB_READING: '虚构检验报告，教学用；患者信息、检验数值与参考范围均为虚构设定。',
}
const DERIVATION = '根据常见门诊情境编写，不对应任何真实患者。'
// Library cases that were published before the library existed: only their board placement changes.
const EXISTING = [{ code: 'SC-T2DM-01', group: 'URINE' }, { code: 'SC-IDA-01', group: 'FATIGUE' }]

const args = process.argv.slice(2)
const dryRun = args.includes('--dry-run')
const upgrade = args.includes('--upgrade')
const files = args.filter(a => a.endsWith('.mjs'))
const only = args.filter(a => !a.startsWith('--') && !a.endsWith('.mjs'))

// ---------- MySQL ----------
const rootPassword = readFileSync(join(here, '..', '.env'), 'utf8').match(/^MYSQL_ROOT_PASSWORD=(.*)$/m)?.[1]?.trim()
function sql(script) {
  return execFileSync('docker', ['exec', '-i', '-e', `MYSQL_PWD=${rootPassword}`, CONTAINER, 'mysql', '--default-character-set=utf8mb4', '-uroot', 'cloudbrain', '-N', '-B'],
    { input: script, encoding: 'utf8' }).trim()
}
const q = v => v == null ? 'NULL' : typeof v === 'number' ? String(v) : `'${String(v).replace(/\\/g, '\\\\').replace(/'/g, "\\'")}'`

/** Natural keys of the fictional visit rows; the numbers only need to be unique within the library. */
function keys(c) {
  const slug = c.code.replace(/[^A-Z0-9]/g, '')
  return {
    username: `vp-train-${c.code.toLowerCase()}`, name: `实训虚构${c.no}号`, phone: `199000099${String(c.no).padStart(2, '0')}`,
    registrationNo: `REGTRAIN${slug}`, orderNo: i => `LABTRAIN${slug}-${i + 1}`, labNo: i => `LRTRAIN${slug}-${i + 1}`,
  }
}

/** Inserts or refreshes the visit rows of one case and returns the registration id. */
function seedVisit(c) {
  const k = keys(c), p = c.patient, r = c.record, v = c.visit
  const at = `${v.date} 09:30:00`, labAt = `${v.date} 08:10:00`
  const hint = `${v.symptom}待查`
  const lines = [
    'START TRANSACTION;',
    `INSERT INTO patient (username,password_hash,name,phone,enabled,created_at,updated_at,age,gender,allergy_history,past_history,current_medication)
     SELECT ${q(k.username)},${q(PASSWORD_HASH)},${q(k.name)},${q(k.phone)},0,NOW(6),NOW(6),${p.age},${q(p.gender)},${q(p.allergy)},${q(p.past)},${q(p.meds)}
     FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM patient WHERE username=${q(k.username)});`,
    `UPDATE patient SET name=${q(k.name)},phone=${q(k.phone)},enabled=0,age=${p.age},gender=${q(p.gender)},allergy_history=${q(p.allergy)},past_history=${q(p.past)},current_medication=${q(p.meds)},updated_at=NOW(6) WHERE username=${q(k.username)};`,
    `SET @p=(SELECT id FROM patient WHERE username=${q(k.username)});`,
    `INSERT INTO registration (registration_no,patient_id,department_id,doctor_id,visit_date,time_slot,symptom_description,status,payment_status,fee_amount,created_at,updated_at,completed_at,row_version)
     SELECT ${q(k.registrationNo)},@p,${DEPARTMENT_ID},${DOCTOR_ID},${q(v.date)},'上午',${q(v.symptom)},'COMPLETED','PAID',20.00,NOW(6),NOW(6),NOW(6),0
     FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM registration WHERE registration_no=${q(k.registrationNo)});`,
    `UPDATE registration SET patient_id=@p,visit_date=${q(v.date)},symptom_description=${q(v.symptom)},updated_at=NOW(6) WHERE registration_no=${q(k.registrationNo)};`,
    `SET @r=(SELECT id FROM registration WHERE registration_no=${q(k.registrationNo)});`,
    `INSERT INTO consultation_record (registration_id,patient_id,doctor_id,department_id,status,created_at,updated_at)
     SELECT @r,@p,${DOCTOR_ID},${DEPARTMENT_ID},'COMPLETED',NOW(6),NOW(6) FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM consultation_record WHERE registration_id=@r);`,
    `UPDATE consultation_record SET chief_complaint=${q(r.chiefComplaint)},present_illness=${q(r.presentIllness)},past_history=${q(r.pastHistory)},physical_exam=${q(r.physicalExam)},initial_diagnosis=${q(r.diagnosis)},updated_at=NOW(6) WHERE registration_id=@r;`,
    `INSERT INTO medical_record (patient_id,doctor_id,department_id,registration_id,ai_generated,doctor_confirmed,visit_time,created_at)
     SELECT @p,${DOCTOR_ID},${DEPARTMENT_ID},@r,0,1,${q(at)},NOW(6) FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM medical_record WHERE registration_id=@r);`,
    `UPDATE medical_record SET chief_complaint=${q(r.chiefComplaint)},present_illness=${q(r.presentIllness)},past_history=${q(r.pastHistory)},physical_exam=${q(r.physicalExam)},diagnosis=${q(r.diagnosis)},treatment_advice=${q(r.advice)},visit_time=${q(at)} WHERE registration_id=@r;`,
    // Orders dropped from the case data are removed so the frozen lab list matches the file.
    `DELETE FROM lab_result WHERE registration_id=@r AND lab_order_id IN (SELECT id FROM lab_order WHERE registration_id=@r AND order_no NOT IN (${c.labs.map((_, i) => q(k.orderNo(i))).join(',')}));`,
    `DELETE FROM lab_order WHERE registration_id=@r AND order_no NOT IN (${c.labs.map((_, i) => q(k.orderNo(i))).join(',')});`,
  ]
  c.labs.forEach((l, i) => {
    const snap = JSON.stringify(snapshot(l, v.date, `${c.code.toLowerCase()}-${i + 1}`))
    lines.push(
      `INSERT INTO lab_order (order_no,patient_id,doctor_id,department_id,registration_id,lab_item_id,status,created_at,updated_at,completed_at)
       SELECT ${q(k.orderNo(i))},@p,${DOCTOR_ID},${DEPARTMENT_ID},@r,${l.item},'COMPLETED',NOW(6),NOW(6),NOW(6) FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM lab_order WHERE order_no=${q(k.orderNo(i))});`,
      `UPDATE lab_order SET lab_item_id=${l.item},clinical_diagnosis=${q(hint)},purpose=${q(l.purpose || null)},status='COMPLETED' WHERE order_no=${q(k.orderNo(i))};`,
      `SET @o=(SELECT id FROM lab_order WHERE order_no=${q(k.orderNo(i))});`,
      `INSERT INTO lab_result (lab_no,patient_id,doctor_id,department_id,registration_id,lab_order_id,source,created_at)
       SELECT ${q(k.labNo(i))},@p,${DOCTOR_ID},${DEPARTMENT_ID},@r,@o,'TRAINING_FICTIONAL',NOW(6) FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM lab_result WHERE lab_no=${q(k.labNo(i))});`,
      `UPDATE lab_result SET lab_order_id=@o,lab_item_name=(SELECT name FROM lab_item WHERE id=${l.item}),sample_type=${q(l.sample)},lab_time=${q(labAt)},result_summary=${q(l.summary || null)},snapshot_json=${q(snap)} WHERE lab_no=${q(k.labNo(i))};`,
    )
  })
  lines.push('COMMIT;', 'SELECT @r;')
  const id = Number(sql(lines.join('\n')).split('\n').pop())
  if (!id) throw new Error('挂号记录写入失败')
  return id
}

// ---------- gateway ----------
let token
async function api(method, path, body) {
  const res = await fetch(`${API}${path}`, {
    method, headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    body: body === undefined ? undefined : JSON.stringify(body),
  })
  const json = await res.json().catch(() => null)
  if (!json || json.code !== 200) throw new Error(`${method} ${path}: ${json?.message ?? res.status}`)
  return json.data
}

/** Stage 3 / LAB content is frozen by the server; it must list exactly the metrics of the file, in order. */
function checkFrozen(c, blocks) {
  const got = blocks.flatMap(b => b.metrics.map(m => `${m.name}|${m.value}|${m.reference}`))
  const want = c.labs.flatMap(l => l.metrics.map(m => `${m.name}|${m.value}|${m.reference}`))
  if (JSON.stringify(got) !== JSON.stringify(want)) throw new Error(`冻结的检验指标与数据文件不一致：\n  服务器 ${got.join('; ')}\n  文件   ${want.join('; ')}`)
}

async function publish(c, existing) {
  let t = existing
  if (!t) {
    const registrationId = seedVisit(c)
    const body = { registrationId, caseCode: c.code, title: c.title, category: c.category ?? 'ABNORMAL', provenanceType: 'FICTIONAL',
      provenance: PROVENANCE[c.kind], derivationNote: DERIVATION, sortOrder: 0, topic: c.topic, group: c.group }
    t = await api('POST', `/api/training/teacher/cases/${c.kind === 'STAGED' ? 'staged' : 'lab-reading'}`, body)
  }
  const base = `/api/training/teacher/cases/${t.id}`
  if (c.kind === 'STAGED') {
    const p = c.patient, r = c.record
    await api('PUT', `${base}/stages/1`, {
      content: { age: p.age, gender: p.gender, allergyHistory: p.allergy, chiefComplaint: r.chiefComplaint, presentIllness: r.presentIllness,
        pastHistory: r.pastHistory, physicalExam: r.physicalExam, questions: c.consult.questions },
      key: { impression: c.consult.impression, note: c.consult.note ?? null, keyQuestions: c.consult.keyQuestions },
    })
    await api('PUT', `${base}/stages/2`, { key: c.order })
    t = await api('PUT', `${base}/stages/3`, { key: { labs: labKey(c.labs) } })
    checkFrozen(c, t.stages.find(s => s.stageNo === 3).content.labs)
  } else {
    t = await api('PUT', `${base}/stages/1`, { content: { context: c.context, priors: c.priors ?? null },
      key: { labs: labKey(c.labs), note: c.labNote ?? null, script: c.script ?? null } })
    checkFrozen(c, t.stages[0].content.labs)
  }
  let ai = null, aiReasons = []
  try {
    const x = await api('POST', `${base}/difficulty/ai`, {})
    ai = x.difficultyAi; aiReasons = x.difficultyAiReasons ?? []
  } catch (e) { console.log(`    AI 星级失败：${e.message}`) }
  const note = `${ai ? `AI 初评 ${ai}★，` : 'AI 初评不可用，'}带教确认 ${c.stars}★。${c.starsNote ?? ''}`.slice(0, 500)
  t = await api('PUT', base, { topic: c.topic, difficulty: c.stars, difficultyNote: note, group: c.group, origin: 'LIBRARY' })
  if (t.privacyHits?.length) throw new Error(`隐私检查命中：${t.privacyHits.join('；')}`)
  await api('PUT', base, { privacyConfirmed: true })
  t = await api('PUT', base, { status: 'PUBLISHED' })
  return { id: t.id, ai, aiReasons }
}

// ---------- main ----------
const all = (await loadCases(files)).filter(c => !only.length || only.includes(c.code))
const invalid = all.map(c => [c.code, check(c)]).filter(([, e]) => e.length)
for (const [code, errs] of invalid) console.log(`✗ ${code}\n    - ${errs.join('\n    - ')}`)
if (invalid.length) process.exit(1)
console.log(`${all.length} 题数据校验通过`)
if (dryRun) process.exit(0)

token = (await api('POST', '/api/doctor/login', { username: process.env.TEACHER_USER ?? 'doctor005', password: process.env.TEACHER_PASS ?? '123456' })).token
const byCode = new Map((await api('GET', '/api/training/teacher/cases')).map(t => [t.caseCode, t]))
const report = []
for (const c of all) {
  const t = byCode.get(c.code)
  if (t && t.status !== 'DRAFT') { console.log(`- ${c.code} 已存在（${t.status}），跳过`); report.push([c.code, c.group, t.difficultyAi, t.difficulty, '跳过']); continue }
  try {
    const r = await publish(c, t)
    console.log(`✓ ${c.code} #${r.id} ${c.group} AI ${r.ai ?? '-'}★ / 确认 ${c.stars}★${r.aiReasons.length ? `  ${r.aiReasons.join('；')}` : ''}`)
    report.push([c.code, c.group, r.ai, c.stars, '已发布'])
  } catch (e) {
    console.log(`✗ ${c.code}：${e.message}`)
    report.push([c.code, c.group, null, c.stars, '失败'])
  }
}
if (!only.length) for (const x of EXISTING) {
  const t = byCode.get(x.code)
  if (!t) continue
  if (t.group === x.group && t.origin === 'LIBRARY') continue
  await api('PUT', `/api/training/teacher/cases/${t.id}`, { group: x.group, origin: 'LIBRARY' })
  console.log(`✓ ${x.code} 归入 ${x.group}，标为基础题库`)
}
// A replaced case is only retired after its new version is live, so the board never loses the question.
if (upgrade) for (const c of all.filter(c => c.replaces)) {
  const now = new Map((await api('GET', '/api/training/teacher/cases')).map(t => [t.caseCode, t]))
  const old = now.get(c.replaces)
  if (now.get(c.code)?.status !== 'PUBLISHED') { console.log(`- ${c.replaces} 未下线：${c.code} 还没发布`); continue }
  if (!old || old.status !== 'PUBLISHED') continue
  await api('PUT', `/api/training/teacher/cases/${old.id}`, { status: 'RETIRED' })
  console.log(`✓ ${c.replaces} 已下线，由 ${c.code} 替代`)
}
console.table(report.map(([code, group, ai, stars, state]) => ({ code, group, AI: ai ?? '-', 确认: stars, 状态: state })))
process.exit(report.some(r => r[4] === '失败') ? 1 : 0)
