# 问诊对话与 AI 病历生成 — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 替换 `OutpatientWorkbench.vue` 的"问诊记录" Tab 为聊天 UI + AI 生成病历抽屉；改造 `/records` 页面为按患者筛选的病历列表+详情。

**Architecture:** 4 个新文件（1 composable、1 composable、2 组件）+ 2 个改造文件 + 1 个 mockData 扩展。所有状态用 `ref` / 工厂模块持有，不引入 Pinia。所有 AI 调用走 mock（1.5-2.5s 随机延迟，关键词提取）。

**Tech Stack:** Vue 3 Composition API + `<script setup>`、Vue Router 4、OKLCH CSS Custom Properties、Scoped CSS。无新增依赖。

**Spec:** `docs/superpowers/specs/2026-06-17-ai-consultation-record-design.md`

---

## File Structure

| 文件 | 状态 | 职责 |
|---|---|---|
| `src/data/mockData.js` | Modify | 新增 `mockConversations` + `mockMedicalRecords` |
| `src/composables/useMedicalRecord.js` | Create | 病历 CRUD（工厂模式共享 records） |
| `src/composables/useAiRecord.js` | Create | mock AI 提取 + 状态 |
| `src/components/consultation/ChatPanel.vue` | Create | 聊天 UI、消息列表、输入框、AI 按钮 |
| `src/components/consultation/AiRecordDrawer.vue` | Create | 抽屉 + 5 字段可编辑 + 校验 |
| `src/views/OutpatientWorkbench.vue` | Modify | 问诊 Tab 改写为 `<ChatPanel>` + `<AiRecordDrawer>` |
| `src/views/MedicalHistoryView.vue` | Modify | 改造为按患者筛选 + 列表 + 详情 |

---

## Task 1: 扩展 mockData — 添加 mockConversations 与 mockMedicalRecords

**Files:**
- Modify: `src/data/mockData.js` (末尾追加)

- [ ] **Step 1: 在 `src/data/mockData.js` 末尾追加 mockConversations 与 mockMedicalRecords**

在文件末尾追加以下两个导出：

```js
// ═══ 问诊对话（Mock 预生成）═══
export const mockConversations = {
  1: [ // 王建国
    { id: 'msg-1-1', sender: 'patient', text: '医生您好，我父亲2小时前突然剧烈头痛，还吐了2次', ts: '2026-06-17T08:35:12.000Z' },
    { id: 'msg-1-2', sender: 'doctor',  text: '好的，头是哪个位置痛？是一跳一跳的还是持续的？', ts: '2026-06-17T08:36:01.000Z' },
    { id: 'msg-1-3', sender: 'patient', text: '整个头都疼，胀痛那种，一阵一阵加重', ts: '2026-06-17T08:36:45.000Z' },
    { id: 'msg-1-4', sender: 'doctor',  text: '之前有没有高血压、糖尿病这些？', ts: '2026-06-17T08:37:20.000Z' },
    { id: 'msg-1-5', sender: 'patient', text: '高血压10年了，糖尿病3年，以前还有一次脑梗', ts: '2026-06-17T08:38:00.000Z' },
    { id: 'msg-1-6', sender: 'doctor',  text: '眼睛看东西清楚吗？手脚发麻吗？', ts: '2026-06-17T08:38:42.000Z' },
    { id: 'msg-1-7', sender: 'patient', text: '眼睛还行，腿有点软', ts: '2026-06-17T08:39:15.000Z' },
    { id: 'msg-1-8', sender: 'doctor',  text: '青霉素过敏吗？', ts: '2026-06-17T08:39:50.000Z' },
    { id: 'msg-1-9', sender: 'patient', text: '对，青霉素过敏，用了会起疹子', ts: '2026-06-17T08:40:20.000Z' },
  ],
  2: [ // 李秀英
    { id: 'msg-2-1', sender: 'patient', text: '医生，我右侧手脚发麻3天了', ts: '2026-06-17T09:05:00.000Z' },
    { id: 'msg-2-2', sender: 'doctor',  text: '麻木是从什么时候开始的？是突然出现还是慢慢加重？', ts: '2026-06-17T09:05:30.000Z' },
    { id: 'msg-2-3', sender: 'patient', text: '慢慢加重的，先是手指尖，然后整只手', ts: '2026-06-17T09:06:10.000Z' },
    { id: 'msg-2-4', sender: 'doctor',  text: '有没有头晕、说话不清楚？', ts: '2026-06-17T09:06:45.000Z' },
    { id: 'msg-2-5', sender: 'patient', text: '说话没问题，就是右手写字拿不住筷子', ts: '2026-06-17T09:07:20.000Z' },
    { id: 'msg-2-6', sender: 'doctor',  text: 'BP 145/90 mmHg，我先给你查一下体', ts: '2026-06-17T09:08:00.000Z' },
  ],
  3: [ // 陈志强
    { id: 'msg-3-1', sender: 'patient', text: '医生，我反复头晕1个礼拜了', ts: '2026-06-17T09:30:00.000Z' },
    { id: 'msg-3-2', sender: 'doctor',  text: '什么情况下晕？站起来的时候还是一直晕？', ts: '2026-06-17T09:30:30.000Z' },
    { id: 'msg-3-3', sender: 'patient', text: '站起来会晕，眼前发黑', ts: '2026-06-17T09:31:00.000Z' },
    { id: 'msg-3-4', sender: 'doctor',  text: '吃过什么药吗？', ts: '2026-06-17T09:31:30.000Z' },
    { id: 'msg-3-5', sender: 'patient', text: '没吃过，磺胺类过敏所以一直没敢乱吃', ts: '2026-06-17T09:32:00.000Z' },
  ],
  5: [ // 刘伟
    { id: 'msg-5-1', sender: 'patient', text: '大夫，我脸麻嘴歪4个小时了', ts: '2026-06-17T10:00:00.000Z' },
    { id: 'msg-5-2', sender: 'doctor',  text: '眼睛能闭紧吗？喝水会漏吗？', ts: '2026-06-17T10:00:30.000Z' },
    { id: 'msg-5-3', sender: 'patient', text: '右眼闭不紧，喝水会漏', ts: '2026-06-17T10:01:00.000Z' },
    { id: 'msg-5-4', sender: 'doctor',  text: '考虑面神经麻痹，需要做头颅 MRI 排除脑梗', ts: '2026-06-17T10:02:00.000Z' },
  ],
  7: [ // 周建国
    { id: 'msg-7-1', sender: 'patient', text: '医生，我走路不稳，讲话也说不利索', ts: '2026-06-17T10:30:00.000Z' },
    { id: 'msg-7-2', sender: 'doctor',  text: '什么时候开始的？有没有跌倒？', ts: '2026-06-17T10:30:30.000Z' },
    { id: 'msg-7-3', sender: 'patient', text: '今天早上起床开始的，走路往一边偏', ts: '2026-06-17T10:31:00.000Z' },
    { id: 'msg-7-4', sender: 'doctor',  text: '阿司匹林过敏是吗？', ts: '2026-06-17T10:31:30.000Z' },
    { id: 'msg-7-5', sender: 'patient', text: '对，吃阿司匹林会胃出血', ts: '2026-06-17T10:32:00.000Z' },
  ],
}

// 缺省对话：返回空数组
export function getConversationByPatient(patientId) {
  return mockConversations[patientId] || []
}

// ═══ 病历（Mock 预存 + 动态新增）═══
export const mockMedicalRecords = [
  {
    id: 'rec-20250510001',
    patientId: 4,
    patientName: '赵丽华',
    queNo: '04',
    doctorId: 1,
    doctorName: '张明远',
    createdAt: '2025-05-10T14:20:00.000Z',
    status: 'confirmed',
    fields: {
      chiefComplaint: '睡眠障碍 2 月',
      presentHistory: '患者 2 月前因工作压力出现入睡困难，每晚 2-3 小时方能入睡，易醒多梦，日间困倦。无情绪低落、无兴趣减退。',
      pastHistory: '无高血压、糖尿病史。无药物过敏。',
      physicalExam: '一般情况可，BP 120/78 mmHg，HR 72 次/分，神清。',
      diagnosis: '失眠症；建议睡眠卫生教育，必要时辅助药物治疗。',
    },
  },
  {
    id: 'rec-20251015001',
    patientId: 6,
    patientName: '孙晓梅',
    queNo: '06',
    doctorId: 1,
    doctorName: '张明远',
    createdAt: '2025-10-15T09:30:00.000Z',
    status: 'confirmed',
    fields: {
      chiefComplaint: '偏头痛 3 天',
      presentHistory: '患者 3 天前出现右侧颞部搏动性头痛，伴畏光、恶心，活动后加重，每次持续 4-6 小时。',
      pastHistory: '既往有类似发作史。无高血压。',
      physicalExam: '神经系统查体未见阳性体征。',
      diagnosis: '偏头痛（无先兆）；嘱避光休息，必要时对症止痛。',
    },
  },
  {
    id: 'rec-20251218001',
    patientId: 7,
    patientName: '周建国',
    queNo: '07',
    doctorId: 1,
    doctorName: '张明远',
    createdAt: '2025-12-18T11:00:00.000Z',
    status: 'confirmed',
    fields: {
      chiefComplaint: '行走不稳伴言语不清 1 天',
      presentHistory: '患者昨日晨起出现行走不稳、向右侧偏斜，伴言语含糊，无肢体无力、无意识障碍。',
      pastHistory: '椎基底动脉供血不足病史 3 年。阿司匹林过敏（胃出血）。',
      physicalExam: 'BP 150/95 mmHg，HR 80 次/分，构音欠清，右侧指鼻试验欠准。',
      diagnosis: '椎基底动脉供血不足急性发作；建议头颅 MRI+MRA。',
    },
  },
]
```

- [ ] **Step 2: 构建验证**

Run: `cd frontend/doctor-workstation && npm run build`
Expected: 成功（无错误）。输出包含 `assets/mockData-*.js` chunk，体积约 11kB → 12kB（+1kB）。

- [ ] **Step 3: 提交**

```bash
git add src/data/mockData.js
git commit -m "feat(mock): 新增 mockConversations 与 mockMedicalRecords"
```

---

## Task 2: useMedicalRecord composable（工厂模式）

**Files:**
- Create: `src/composables/useMedicalRecord.js`

- [ ] **Step 1: 创建文件**

创建 `src/composables/useMedicalRecord.js`：

```js
import { ref } from 'vue'
import { mockPatients, mockMedicalRecords } from '@/data/mockData'

/**
 * 模块级共享状态。
 * 同一进程多次调用 useMedicalRecord() 都引用同一份 records。
 */
const records = ref([...mockMedicalRecords])

/**
 * 病历 CRUD composable
 * @returns {{
 *   records: import('vue').Ref<Array>,
 *   create: (payload: object) => object,
 *   getByPatient: (patientId: number) => Array,
 *   getById: (id: string) => object | undefined,
 * }}
 */
export function useMedicalRecord() {
  function create(payload) {
    const patient = mockPatients.find(p => p.id === Number(payload.patientId))
    const record = {
      id: 'rec-' + Date.now(),
      patientId: Number(payload.patientId),
      patientName: patient?.name || '未知患者',
      queNo: patient?.queNo || '',
      doctorId: 1,
      doctorName: '张明远',
      createdAt: new Date().toISOString(),
      status: 'confirmed',
      fields: {
        chiefComplaint: payload.fields.chiefComplaint || '',
        presentHistory: payload.fields.presentHistory || '',
        pastHistory: payload.fields.pastHistory || '',
        physicalExam: payload.fields.physicalExam || '',
        diagnosis: payload.fields.diagnosis || '',
      },
    }
    records.value.unshift(record)
    return record
  }

  function getByPatient(patientId) {
    return records.value
      .filter(r => r.patientId === Number(patientId))
      .sort((a, b) => b.createdAt.localeCompare(a.createdAt))
  }

  function getById(id) {
    return records.value.find(r => r.id === id)
  }

  return { records, create, getByPatient, getById }
}
```

- [ ] **Step 2: 验证 — 创建临时调用脚本**

在浏览器开发者控制台（或在 `OutpatientWorkbench.vue` 临时添加一行）测试：

```js
import { useMedicalRecord } from '@/composables/useMedicalRecord'
const { records, create, getByPatient } = useMedicalRecord()
const newRec = create({ patientId: 1, fields: { chiefComplaint: 'test', presentHistory: 't', pastHistory: 't', physicalExam: 't', diagnosis: 't' } })
console.log(newRec, getByPatient(1).length)
```

Expected: 打印 `{id: 'rec-...', ...}` 且 `getByPatient(1).length === 1`（因为 mock 没有 ID=1 的预存病历）。

- [ ] **Step 3: 构建验证**

Run: `npm run build`
Expected: 成功。

- [ ] **Step 4: 提交**

```bash
git add src/composables/useMedicalRecord.js
git commit -m "feat(composable): 新增 useMedicalRecord (工厂模式共享 records)"
```

---

## Task 3: useAiRecord composable

**Files:**
- Create: `src/composables/useAiRecord.js`

- [ ] **Step 1: 创建文件**

创建 `src/composables/useAiRecord.js`：

```js
import { ref } from 'vue'

/**
 * Mock AI 提取：基于关键词从对话中提取结构化字段。
 * 1.5-2.5s 随机延迟模拟网络/推理。
 */
function extract(messages) {
  const patientTexts = messages.filter(m => m.sender === 'patient').map(m => m.text)
  const allTexts = messages.map(m => m.text)

  const chiefComplaint = patientTexts[0] || ''
  const presentHistory = patientTexts.slice(0, 3).join('；') || ''
  const pastHistory =
    patientTexts.find(t => /过敏|手术|糖尿病|高血压|病史|梗死|脑梗|胃出血|不能/.test(t)) || '无明显既往史'
  const physicalExam =
    allTexts.find(t => /BP|血压|\bT |心率|HR|神经系统|查体|听诊/.test(t)) || '生命体征平稳'

  return {
    chiefComplaint: chiefComplaint || '未提取到 — 请医生手动补充',
    presentHistory: presentHistory || '未提取到 — 请医生手动补充',
    pastHistory,
    physicalExam: physicalExam || '未提取到 — 请医生手动补充',
    diagnosis: '基于对话生成（Mock）— 待医生确认',
  }
}

const generating = ref(false)
const draft = ref(null)
const error = ref(null)

export function useAiRecord() {
  async function generate(messages) {
    generating.value = true
    error.value = null
    draft.value = null

    const delay = 1500 + Math.random() * 1000 // 1.5-2.5s
    await new Promise(r => setTimeout(r, delay))

    try {
      draft.value = extract(messages)
    } catch (e) {
      error.value = '提取失败：' + e.message
      console.warn('[useAiRecord] extract failed', e)
    } finally {
      generating.value = false
    }
    return draft.value
  }

  function reset() {
    generating.value = false
    draft.value = null
    error.value = null
  }

  return { generating, draft, error, generate, reset }
}
```

- [ ] **Step 2: 构建验证**

Run: `npm run build`
Expected: 成功。

- [ ] **Step 3: 提交**

```bash
git add src/composables/useAiRecord.js
git commit -m "feat(composable): 新增 useAiRecord (mock AI 提取)"
```

---

## Task 4: ChatPanel 组件

**Files:**
- Create: `src/components/consultation/ChatPanel.vue`

- [ ] **Step 1: 创建文件**

创建 `src/components/consultation/ChatPanel.vue`：

```vue
<template>
  <div class="chat-panel">
    <div v-if="!patientId" class="chat-empty">
      <p>请先在左侧选择患者开始问诊</p>
    </div>

    <template v-else>
      <div class="chat-header">
        <span class="chat-title">与 {{ patientName }} 的对话</span>
        <span class="chat-count">共 {{ messages.length }} 条</span>
      </div>

      <div class="chat-messages" ref="messagesRef" role="log" aria-live="polite" aria-label="问诊对话记录">
        <div
          v-for="msg in messages"
          :key="msg.id"
          class="chat-msg"
          :class="msg.sender"
        >
          <div class="chat-avatar" :class="msg.sender" aria-hidden="true">
            {{ msg.sender === 'doctor' ? '医' : '患' }}
          </div>
          <div class="chat-bubble" :class="msg.sender">
            <div class="chat-sender">{{ msg.sender === 'doctor' ? '医生' : '患者' }}</div>
            <div class="chat-text">{{ msg.text }}</div>
            <div class="chat-time">{{ formatTime(msg.ts) }}</div>
          </div>
        </div>
        <div v-if="messages.length === 0" class="chat-empty">
          <p>暂无对话记录</p>
        </div>
      </div>

      <div class="chat-input-bar">
        <input
          v-model="draftText"
          type="text"
          class="chat-input"
          placeholder="输入问诊内容…"
          :disabled="loading"
          @keydown.enter.prevent="onSend"
          aria-label="问诊内容输入"
        />
        <button
          type="button"
          class="btn btn-secondary"
          :disabled="!draftText.trim() || loading"
          @click="onSend"
        >发送</button>
        <button
          type="button"
          class="btn btn-primary"
          :disabled="loading || messages.length === 0"
          :aria-busy="loading"
          :aria-label="loading ? 'AI 正在生成病历' : '调用 AI 生成结构化病历'"
          @click="onGenerate"
        >
          <span v-if="loading" class="spinner spinner-sm" aria-hidden="true"></span>
          {{ loading ? 'AI 生成中…' : 'AI 生成病历' }}
        </button>
      </div>
    </template>
  </div>
</template>

<script setup>
import { ref, nextTick, watch } from 'vue'

const props = defineProps({
  patientId: { type: Number, default: null },
  patientName: { type: String, default: '患者' },
  messages: { type: Array, required: true },
  loading: { type: Boolean, default: false },
})

const emit = defineEmits(['generate', 'sendMessage'])

const draftText = ref('')
const messagesRef = ref(null)

function formatTime(iso) {
  if (!iso) return ''
  const d = new Date(iso)
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}

function onSend() {
  const text = draftText.value.trim()
  if (!text) return
  emit('sendMessage', text)
  draftText.value = ''
}

function onGenerate() {
  emit('generate')
}

watch(() => props.messages.length, async () => {
  await nextTick()
  if (messagesRef.value) messagesRef.value.scrollTop = messagesRef.value.scrollHeight
})
</script>

<style scoped>
.chat-panel { display: flex; flex-direction: column; height: 100%; min-height: 480px; }

.chat-empty { display: grid; place-items: center; flex: 1; color: var(--muted); font: 400 13px/1.4 var(--font-body); padding: 40px 20px; text-align: center; }

.chat-header { display: flex; align-items: baseline; justify-content: space-between; padding: 0 0 8px; border-bottom: 1px solid var(--border); }
.chat-title { font: 600 13px/1.3 var(--font-body); }
.chat-count { font: 400 11px/1 var(--font-mono); color: var(--muted); }

.chat-messages { flex: 1; overflow-y: auto; padding: 12px 0; display: flex; flex-direction: column; gap: 10px; }

.chat-msg { display: flex; gap: 8px; align-items: flex-start; }
.chat-msg.patient { flex-direction: row-reverse; }
.chat-avatar { width: 28px; height: 28px; border-radius: 50%; display: grid; place-items: center; font: 600 11px/1 var(--font-display); flex-shrink: 0; }
.chat-avatar.doctor { background: var(--accent); color: #fff; }
.chat-avatar.patient { background: var(--fg-soft); color: var(--muted); }

.chat-bubble { max-width: 70%; padding: 8px 12px; border-radius: 10px; }
.chat-bubble.doctor { background: var(--accent-soft); border: 1px solid color-mix(in oklch, var(--accent) 18%, transparent); }
.chat-bubble.patient { background: var(--fg-soft); border: 1px solid var(--border); }
.chat-sender { font: 500 10px/1 var(--font-mono); color: var(--muted); margin-bottom: 2px; }
.chat-text { font: 400 13px/1.5 var(--font-body); color: var(--fg); word-break: break-word; white-space: pre-wrap; }
.chat-time { font: 400 10px/1 var(--font-mono); color: var(--muted); margin-top: 4px; }

.chat-input-bar { display: flex; gap: 6px; padding-top: 10px; border-top: 1px solid var(--border); margin-top: 8px; }
.chat-input { flex: 1; padding: 7px 10px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.4 var(--font-body); outline: none; background: var(--bg); }
.chat-input:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.chat-input:disabled { opacity: 0.5; }

.btn-secondary { white-space: nowrap; }
.btn-primary { white-space: nowrap; }
</style>
```

- [ ] **Step 2: 构建验证**

Run: `npm run build`
Expected: 成功（包含 `ChatPanel-*.js` chunk）。

- [ ] **Step 3: 提交**

```bash
git add src/components/consultation/ChatPanel.vue
git commit -m "feat(consultation): 新增 ChatPanel 聊天 UI 组件"
```

---

## Task 5: AiRecordDrawer 组件

**Files:**
- Create: `src/components/consultation/AiRecordDrawer.vue`

- [ ] **Step 1: 创建文件**

创建 `src/components/consultation/AiRecordDrawer.vue`：

```vue
<template>
  <Teleport to="body">
    <div v-if="open" class="drawer-mask" @click.self="onClose">
      <aside
        class="drawer"
        role="dialog"
        aria-modal="true"
        aria-labelledby="drawer-title"
      >
        <header class="drawer-header">
          <h3 id="drawer-title">AI 病历草稿</h3>
          <button type="button" class="drawer-close" @click="onClose" aria-label="关闭">×</button>
        </header>

        <div v-if="loading" class="drawer-loading">
          <div class="spinner" aria-hidden="true"></div>
          <p class="loading-title">AI 正在分析对话记录…</p>
          <p class="loading-hint">通常需要 1.5-2.5 秒</p>
        </div>

        <form v-else-if="draft" class="drawer-body" @submit.prevent="onSave">
          <div v-if="validationErrors.length" class="alert alert-danger" role="alert">
            <span>⚠</span>
            <div>
              <div v-for="err in validationErrors" :key="err">{{ err }}</div>
            </div>
          </div>

          <div class="field-group">
            <label for="f-complaint" class="required">主诉</label>
            <textarea id="f-complaint" v-model="local.chiefComplaint" rows="2" :aria-invalid="isInvalid('chiefComplaint')"></textarea>
          </div>

          <div class="field-group">
            <label for="f-present" class="required">现病史</label>
            <textarea id="f-present" v-model="local.presentHistory" rows="4" :aria-invalid="isInvalid('presentHistory')"></textarea>
          </div>

          <div class="field-group">
            <label for="f-past">既往史</label>
            <textarea id="f-past" v-model="local.pastHistory" rows="3"></textarea>
          </div>

          <div class="field-group">
            <label for="f-physical">体格检查</label>
            <textarea id="f-physical" v-model="local.physicalExam" rows="3"></textarea>
          </div>

          <div class="field-group">
            <label for="f-diagnosis" class="required">初步诊断</label>
            <textarea id="f-diagnosis" v-model="local.diagnosis" rows="3" :aria-invalid="isInvalid('diagnosis')"></textarea>
          </div>

          <footer class="drawer-footer">
            <span class="draft-hint">医生可任意编辑后保存</span>
            <button type="button" class="btn btn-secondary" @click="onClose">取消</button>
            <button type="submit" class="btn btn-primary">保存病历</button>
          </footer>
        </form>

        <div v-else class="drawer-loading">
          <p>暂无草稿</p>
        </div>
      </aside>
    </div>
  </Teleport>
</template>

<script setup>
import { ref, watch } from 'vue'

const props = defineProps({
  open: { type: Boolean, default: false },
  loading: { type: Boolean, default: false },
  draft: {
    type: Object,
    default: null,
    // { chiefComplaint, presentHistory, pastHistory, physicalExam, diagnosis }
  },
  hasUnsavedChanges: { type: Boolean, default: false },
})

const emit = defineEmits(['close', 'save'])

const local = ref({
  chiefComplaint: '',
  presentHistory: '',
  pastHistory: '',
  physicalExam: '',
  diagnosis: '',
})

const validationErrors = ref([])

// 每次 drawer 打开或 draft 变化时同步到 local
watch(
  () => [props.open, props.draft],
  ([isOpen, d]) => {
    if (isOpen && d) {
      local.value = {
        chiefComplaint: d.chiefComplaint || '',
        presentHistory: d.presentHistory || '',
        pastHistory: d.pastHistory || '',
        physicalExam: d.physicalExam || '',
        diagnosis: d.diagnosis || '',
      }
      validationErrors.value = []
    }
  },
  { immediate: true }
)

function isInvalid(field) {
  return validationErrors.value.some(e => e.includes(fieldLabel(field)))
}

function fieldLabel(field) {
  return { chiefComplaint: '主诉', presentHistory: '现病史', diagnosis: '初步诊断' }[field]
}

function validate() {
  const errors = []
  if (!local.value.chiefComplaint.trim()) errors.push('主诉 必填')
  if (!local.value.presentHistory.trim()) errors.push('现病史 必填')
  if (!local.value.diagnosis.trim()) errors.push('初步诊断 必填')
  validationErrors.value = errors
  return errors.length === 0
}

function onSave() {
  if (!validate()) return
  emit('save', { ...local.value })
}

function onClose() {
  if (props.hasUnsavedChanges) {
    if (!confirm('当前草稿未保存，确定关闭？')) return
  }
  emit('close')
}
</script>

<style scoped>
.drawer-mask { position: fixed; inset: 0; background: rgba(0,0,0,0.4); z-index: 1000; display: flex; justify-content: flex-end; }
.drawer { width: 480px; max-width: 100vw; height: 100vh; background: var(--surface); box-shadow: -8px 0 24px rgba(0,0,0,0.12); display: flex; flex-direction: column; overflow: hidden; }

.drawer-header { display: flex; align-items: center; justify-content: space-between; padding: 16px 20px; border-bottom: 1px solid var(--border); }
.drawer-header h3 { font: 600 16px/1 var(--font-display); margin: 0; }
.drawer-close { width: 32px; height: 32px; border: 0; background: transparent; cursor: pointer; font-size: 20px; color: var(--muted); border-radius: 6px; }
.drawer-close:hover { background: var(--fg-soft); color: var(--fg); }

.drawer-loading { display: flex; flex-direction: column; align-items: center; justify-content: center; flex: 1; gap: 8px; padding: 40px; }
.loading-title { font: 600 14px/1.4 var(--font-body); margin: 12px 0 0; }
.loading-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); margin: 0; }

.drawer-body { flex: 1; overflow-y: auto; padding: 20px; display: flex; flex-direction: column; gap: 14px; }
.field-group { display: flex; flex-direction: column; gap: 4px; }
.field-group label { font: 500 12px/1.3 var(--font-body); color: var(--fg); }
.field-group label.required::after { content: ' *'; color: var(--danger); }
.field-group textarea { padding: 8px 10px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.5 var(--font-body); outline: none; background: var(--bg); resize: vertical; font-family: var(--font-body); }
.field-group textarea:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.field-group textarea[aria-invalid="true"] { border-color: var(--danger); box-shadow: 0 0 0 3px var(--danger-soft); }

.drawer-footer { display: flex; gap: 8px; align-items: center; padding-top: 12px; border-top: 1px solid var(--border); margin-top: 4px; }
.draft-hint { font: 400 11px/1 var(--font-body); color: var(--muted); margin-right: auto; }

.alert { display: flex; gap: 8px; padding: 10px 14px; border-radius: 8px; font: 400 12px/1.5 var(--font-body); }
.alert-danger { background: var(--danger-soft); color: var(--danger); border: 1px solid color-mix(in oklch, var(--danger) 18%, transparent); }
</style>
```

- [ ] **Step 2: 构建验证**

Run: `npm run build`
Expected: 成功。

- [ ] **Step 3: 提交**

```bash
git add src/components/consultation/AiRecordDrawer.vue
git commit -m "feat(consultation): 新增 AiRecordDrawer 抽屉组件"
```

---

## Task 6: 改造 OutpatientWorkbench — 问诊 Tab 集成 ChatPanel 与 AiRecordDrawer

**Files:**
- Modify: `src/views/OutpatientWorkbench.vue` (替换 `activeTab === 'consultation'` 分支)

- [ ] **Step 1: 在 `OutpatientWorkbench.vue` 顶部 import 新组件与 composable**

找到 `<script setup>` 部分（约第 245 行附近），替换 imports 段为：

```js
import { ref, computed, onMounted, nextTick } from 'vue'
import { useRouter } from 'vue-router'
import { mockPatients, mockOrders, EXAM_CATEGORIES, getConversationByPatient } from '@/data/mockData'
import { useAiRecord } from '@/composables/useAiRecord'
import { useMedicalRecord } from '@/composables/useMedicalRecord'
import ChatPanel from '@/components/consultation/ChatPanel.vue'
import AiRecordDrawer from '@/components/consultation/AiRecordDrawer.vue'
```

- [ ] **Step 2: 在 script 内增加 composable 实例与本地消息状态**

在 `// 工作区 Tab ═══` 注释之前，**新增**：

```js
// ═══ 问诊聊天 ═══
const { generating, draft, generate: runGenerate, reset: resetAi } = useAiRecord()
const { create: createRecord, getByPatient } = useMedicalRecord()

const drawerOpen = ref(false)
const drawerHasUnsaved = ref(false)
const toastMsg = ref('')
const toastVisible = ref(false)
const toastType = ref('info')

const localMessages = ref([])

// 监听选中患者变化，初始化对话
watch(selectedId, (newId) => {
  if (newId) {
    localMessages.value = [...getConversationByPatient(newId)]
  } else {
    localMessages.value = []
  }
  resetAi()
  drawerOpen.value = false
  drawerHasUnsaved.value = false
}, { immediate: true })

function showToast(msg, type = 'info') {
  toastMsg.value = msg
  toastType.value = type
  toastVisible.value = true
  setTimeout(() => { toastVisible.value = false }, 3000)
}

function onSendMessage(text) {
  localMessages.value.push({
    id: 'msg-local-' + Date.now(),
    sender: 'doctor',
    text,
    ts: new Date().toISOString(),
  })
}

async function onGenerate() {
  if (!currentPatient.value) return
  await runGenerate(localMessages.value)
  drawerOpen.value = true
  drawerHasUnsaved.value = true
}

function onDrawerClose() {
  drawerOpen.value = false
  resetAi()
  drawerHasUnsaved.value = false
}

function onDrawerSave(fields) {
  if (!currentPatient.value) return
  const rec = createRecord({
    patientId: currentPatient.value.id,
    fields,
  })
  drawerOpen.value = false
  drawerHasUnsaved.value = false
  resetAi()
  showToast(`病历已保存 (${rec.id})`, 'success')
}
```

- [ ] **Step 3: 在 `</script>` 上方加入 `watch` import**

确认顶部 import 已包含 `watch`（Step 1 已加），无需重复。

- [ ] **Step 4: 替换问诊 Tab 模板**

在模板中，找到：

```vue
<!-- 问诊记录 -->
<div v-if="activeTab === 'consultation'" class="tab-section">
  <div class="form-row">
    ...
```

**整段替换为**：

```vue
<!-- 问诊记录 — 聊天 + AI 生成 -->
<div v-if="activeTab === 'consultation'" class="tab-section consultation-tab">
  <div class="consultation-grid">
    <div class="consultation-chat">
      <ChatPanel
        :patient-id="currentPatient?.id"
        :patient-name="currentPatient?.name"
        :messages="localMessages"
        :loading="generating"
        @send-message="onSendMessage"
        @generate="onGenerate"
      />
    </div>
    <div class="consultation-context">
      <h5>本患者最近病历</h5>
      <div v-if="currentPatient && getByPatient(currentPatient.id).length === 0" class="empty-hint">
        尚无病历，点击上方「AI 生成病历」开始
      </div>
      <ul v-else-if="currentPatient" class="record-list">
        <li
          v-for="r in getByPatient(currentPatient.id).slice(0, 3)"
          :key="r.id"
          class="record-item"
        >
          <div class="record-date">{{ formatDate(r.createdAt) }}</div>
          <div class="record-diagnosis">{{ r.fields.diagnosis || '(无诊断)' }}</div>
        </li>
      </ul>
      <div v-else class="empty-hint">请先选择患者</div>
    </div>
  </div>

  <AiRecordDrawer
    :open="drawerOpen"
    :loading="generating"
    :draft="draft"
    :has-unsaved-changes="drawerHasUnsaved"
    @close="onDrawerClose"
    @save="onDrawerSave"
  />

  <Teleport to="body">
    <div class="toast" :class="[toastType, toastVisible ? 'show' : '']" role="alert" aria-live="polite">{{ toastMsg }}</div>
  </Teleport>
</div>
```

并在 script 中 `confirmVisit` 函数之前新增 helper：

```js
function formatDate(iso) {
  if (!iso) return ''
  const d = new Date(iso)
  return `${d.getMonth() + 1}月${d.getDate()}日 ${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}
```

- [ ] **Step 5: 添加对应的 scoped 样式**

在 `<style scoped>` 内追加：

```css
.consultation-tab { padding: 0; }
.consultation-grid { display: grid; grid-template-columns: 1.4fr 1fr; gap: 12px; min-height: 480px; }
.consultation-chat { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); padding: 16px 18px; }
.consultation-context { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); padding: 14px 18px; }
.consultation-context h5 { font: 600 13px/1 var(--font-body); margin: 0 0 10px; padding-bottom: 8px; border-bottom: 1px solid var(--border); }
.record-list { list-style: none; padding: 0; margin: 0; }
.record-item { padding: 8px 0; border-bottom: 1px solid var(--border); cursor: pointer; }
.record-item:last-child { border-bottom: 0; }
.record-item:hover { background: var(--fg-soft); }
.record-date { font: 400 11px/1 var(--font-mono); color: var(--muted); }
.record-diagnosis { font: 500 12px/1.4 var(--font-body); margin-top: 3px; }
.empty-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); padding: 12px 0; text-align: center; }

.toast { position: fixed; top: 80px; right: 24px; z-index: 2000; padding: 10px 16px; background: var(--surface); border: 1px solid var(--border); border-radius: 8px; font: 500 13px/1.4 var(--font-body); box-shadow: 0 4px 16px rgba(0,0,0,0.1); opacity: 0; transform: translateY(-8px); transition: opacity 0.2s, transform 0.2s; pointer-events: none; }
.toast.show { opacity: 1; transform: translateY(0); }
.toast.success { border-left: 3px solid var(--success); }
.toast.info { border-left: 3px solid var(--info); }
.toast.warning { border-left: 3px solid var(--warning); }
.toast.danger { border-left: 3px solid var(--danger); }
```

- [ ] **Step 6: 构建验证**

Run: `npm run build`
Expected: 成功（包含 ChatPanel 与 AiRecordDrawer 子 chunk）。

- [ ] **Step 7: 提交**

```bash
git add src/views/OutpatientWorkbench.vue
git commit -m "feat(workbench): 问诊 Tab 改造为 ChatPanel + AiRecordDrawer"
```

---

## Task 7: 改造 MedicalHistoryView 为按患者筛选的病历列表 + 详情

**Files:**
- Modify: `src/views/MedicalHistoryView.vue` (整文件重写)

- [ ] **Step 1: 整文件重写**

完全替换 `src/views/MedicalHistoryView.vue` 为：

```vue
<template>
  <div class="records-root">
    <!-- 顶部筛选 -->
    <div class="section-card">
      <div class="filter-bar">
        <div class="search-wrap">
          <svg class="search-icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14" aria-hidden="true"><circle cx="7" cy="7" r="5"/><path d="M11 11l3.5 3.5"/></svg>
          <label for="patient-search" class="visually-hidden">搜索患者</label>
          <input id="patient-search" type="text" v-model="searchQuery" placeholder="按患者姓名 / 排队号 / ID 搜索…" class="search-input" />
        </div>
        <div v-if="selectedPatient" class="filter-status">
          当前患者：<strong>{{ selectedPatient.name }}</strong> · {{ selectedPatient.queNo }} 号
          <button type="button" class="btn-link" @click="clearSelection">清除</button>
        </div>
      </div>

      <!-- 患者候选下拉 -->
      <div v-if="searchQuery && matchedPatients.length > 0 && !selectedPatient" class="patient-suggest">
        <button
          v-for="p in matchedPatients.slice(0, 5)"
          :key="p.id"
          type="button"
          class="patient-suggest-item"
          @click="selectPatient(p)"
        >
          <span class="suggest-avatar">{{ p.name[0] }}</span>
          <span>{{ p.name }}</span>
          <span class="muted">{{ p.queNo }} 号 · {{ p.gender }}/{{ p.age }}</span>
        </button>
      </div>
    </div>

    <!-- 主体：列表 + 详情 -->
    <div v-if="!selectedPatient" class="state-box">
      <svg viewBox="0 0 24 24" width="36" height="36" fill="none" stroke="var(--muted)" stroke-width="1.5"><rect x="3" y="2" width="18" height="20" rx="2"/><path d="M9 10h6"/><path d="M9 14h6"/><path d="M9 18h3"/></svg>
      <h3>请选择患者</h3>
      <p>在上方搜索框输入姓名、排队号或患者 ID</p>
    </div>

    <div v-else class="records-grid">
      <!-- 左侧：病历列表 -->
      <aside class="records-list-pane">
        <div class="list-header">
          <h3>{{ selectedPatient.name }} 的病历</h3>
          <span class="list-count">{{ patientRecords.length }} 条</span>
        </div>
        <div v-if="patientRecords.length === 0" class="empty-hint">该患者尚无病历</div>
        <ul v-else class="record-list" role="listbox" aria-label="病历列表">
          <li
            v-for="r in patientRecords"
            :key="r.id"
            class="record-item"
            :class="{ active: selectedRecordId === r.id }"
            role="option"
            :aria-selected="selectedRecordId === r.id"
            @click="selectRecord(r.id)"
          >
            <div class="record-item-header">
              <span class="record-id">{{ r.id }}</span>
              <span class="record-date">{{ formatDate(r.createdAt) }}</span>
            </div>
            <div class="record-diagnosis">{{ r.fields.diagnosis || '(无诊断)' }}</div>
            <div class="record-meta">
              <span class="badge badge-success">已确认</span>
              <span class="muted">{{ r.doctorName }}</span>
            </div>
          </li>
        </ul>
      </aside>

      <!-- 右侧：病历详情 -->
      <main class="records-detail-pane">
        <div v-if="!selectedRecord" class="state-box">
          <p class="muted">从左侧选择一条病历查看详情</p>
        </div>
        <div v-else class="detail-card">
          <header class="detail-header">
            <div>
              <h2>{{ selectedRecord.patientName }} · {{ selectedRecord.queNo }} 号</h2>
              <div class="detail-meta">
                病历 ID: {{ selectedRecord.id }} · {{ formatDateTime(selectedRecord.createdAt) }} · {{ selectedRecord.doctorName }}
              </div>
            </div>
            <span class="badge badge-success">已确认</span>
          </header>

          <div class="detail-body">
            <div class="field">
              <div class="field-label">主诉</div>
              <div class="field-value">{{ selectedRecord.fields.chiefComplaint || '—' }}</div>
            </div>
            <div class="field">
              <div class="field-label">现病史</div>
              <div class="field-value">{{ selectedRecord.fields.presentHistory || '—' }}</div>
            </div>
            <div class="field">
              <div class="field-label">既往史</div>
              <div class="field-value">{{ selectedRecord.fields.pastHistory || '—' }}</div>
            </div>
            <div class="field">
              <div class="field-label">体格检查</div>
              <div class="field-value">{{ selectedRecord.fields.physicalExam || '—' }}</div>
            </div>
            <div class="field">
              <div class="field-label">初步诊断</div>
              <div class="field-value diagnosis">{{ selectedRecord.fields.diagnosis || '—' }}</div>
            </div>
          </div>
        </div>
      </main>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, watch } from 'vue'
import { mockPatients } from '@/data/mockData'
import { useMedicalRecord } from '@/composables/useMedicalRecord'

const { records, getByPatient } = useMedicalRecord()

const searchQuery = ref('')
const selectedPatientId = ref(null)
const selectedRecordId = ref(null)

const matchedPatients = computed(() => {
  if (!searchQuery.value) return []
  const q = searchQuery.value.trim()
  return mockPatients.filter(p =>
    p.name.includes(q) ||
    p.queNo.includes(q) ||
    String(p.id).includes(q)
  )
})

const selectedPatient = computed(() =>
  selectedPatientId.value
    ? mockPatients.find(p => p.id === selectedPatientId.value)
    : null
)

const patientRecords = computed(() =>
  selectedPatient.value ? getByPatient(selectedPatient.value.id) : []
)

const selectedRecord = computed(() =>
  selectedRecordId.value
    ? records.value.find(r => r.id === selectedRecordId.value)
    : null
)

function selectPatient(p) {
  selectedPatientId.value = p.id
  searchQuery.value = ''
  selectedRecordId.value = null
}

function clearSelection() {
  selectedPatientId.value = null
  selectedRecordId.value = null
  searchQuery.value = ''
}

function selectRecord(id) {
  selectedRecordId.value = id
}

function formatDate(iso) {
  if (!iso) return ''
  const d = new Date(iso)
  return `${d.getMonth() + 1}月${d.getDate()}日`
}

function formatDateTime(iso) {
  if (!iso) return ''
  const d = new Date(iso)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')} ${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}
</script>

<style scoped>
.records-root { display: flex; flex-direction: column; gap: 14px; }

.filter-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; flex-wrap: wrap; }
.search-wrap { position: relative; flex: 1; min-width: 240px; }
.search-icon { position: absolute; left: 10px; top: 50%; transform: translateY(-50%); color: var(--muted); pointer-events: none; }
.search-input { width: 100%; padding: 7px 10px 7px 30px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.4 var(--font-body); outline: none; background: var(--bg); }
.search-input:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.filter-status { display: flex; align-items: center; gap: 8px; font: 400 13px/1.4 var(--font-body); color: var(--muted); }
.btn-link { background: transparent; border: 0; color: var(--accent); cursor: pointer; font: 500 12px/1 var(--font-body); padding: 2px 4px; }
.btn-link:hover { text-decoration: underline; }

.patient-suggest { display: flex; flex-direction: column; border-top: 1px solid var(--border); padding: 4px 0; }
.patient-suggest-item { display: flex; align-items: center; gap: 10px; padding: 8px 20px; border: 0; background: transparent; text-align: left; cursor: pointer; font: 400 13px/1.4 var(--font-body); }
.patient-suggest-item:hover { background: var(--fg-soft); }
.suggest-avatar { width: 24px; height: 24px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 600 11px/1 var(--font-display); }

.records-grid { display: grid; grid-template-columns: 360px 1fr; gap: 14px; min-height: 480px; }

.records-list-pane { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); padding: 14px 0; overflow: hidden; display: flex; flex-direction: column; }
.list-header { display: flex; align-items: baseline; justify-content: space-between; padding: 0 18px 10px; border-bottom: 1px solid var(--border); }
.list-header h3 { font: 600 14px/1 var(--font-display); margin: 0; }
.list-count { font: 400 11px/1 var(--font-mono); color: var(--muted); }

.record-list { list-style: none; padding: 0; margin: 0; overflow-y: auto; flex: 1; }
.record-item { padding: 10px 18px; border-bottom: 1px solid var(--border); cursor: pointer; transition: background 0.12s; }
.record-item:hover { background: var(--fg-soft); }
.record-item.active { background: var(--accent-soft); }
.record-item-header { display: flex; justify-content: space-between; align-items: baseline; }
.record-id { font: 400 11px/1 var(--font-mono); color: var(--muted); }
.record-date { font: 400 11px/1 var(--font-mono); color: var(--muted); }
.record-diagnosis { font: 500 13px/1.4 var(--font-body); margin: 4px 0; }
.record-meta { display: flex; gap: 8px; align-items: center; font: 400 11px/1 var(--font-body); }
.muted { color: var(--muted); }

.records-detail-pane { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); padding: 0; }
.detail-card { display: flex; flex-direction: column; height: 100%; }
.detail-header { display: flex; justify-content: space-between; align-items: flex-start; padding: 18px 22px; border-bottom: 1px solid var(--border); gap: 12px; }
.detail-header h2 { font: 600 18px/1.3 var(--font-display); margin: 0 0 4px; }
.detail-meta { font: 400 12px/1.5 var(--font-body); color: var(--muted); }

.detail-body { padding: 18px 22px; display: flex; flex-direction: column; gap: 16px; }
.field { display: flex; flex-direction: column; gap: 4px; }
.field-label { font: 500 12px/1.3 var(--font-body); color: var(--muted); }
.field-value { font: 400 13px/1.6 var(--font-body); color: var(--fg); white-space: pre-wrap; }
.field-value.diagnosis { font-weight: 500; color: var(--accent); }

.state-box { display: flex; flex-direction: column; align-items: center; justify-content: center; padding: 60px 20px; gap: 8px; text-align: center; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); }
.state-box h3 { font: 600 14px/1.3 var(--font-body); margin: 0; }
.state-box p { font: 400 12px/1.4 var(--font-body); color: var(--muted); margin: 0; }

.empty-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); padding: 24px 18px; text-align: center; }
.visually-hidden { position: absolute; width: 1px; height: 1px; padding: 0; margin: -1px; overflow: hidden; clip: rect(0,0,0,0); border: 0; }
</style>
```

- [ ] **Step 2: 构建验证**

Run: `npm run build`
Expected: 成功。

- [ ] **Step 3: 手动验证 8 项测试**

启动 `npm run dev`，按 `frontend/doctor-workstation/docs/superpowers/specs/2026-06-17-ai-consultation-record-design.md` Section 10 的清单逐项验证：
1. 选「王建国」→ 聊天 Tab 显示 8 条预存消息
2. 输入文字 → [发送] → 消息出现在底部
3. [AI 生成病历] → 1.5-2.5s 后抽屉从右侧滑入
4. 抽屉内 5 个字段预填值
5. 修改「初步诊断」 → [保存] → 抽屉关闭，工作台显示 toast
6. 切到 `/records` → 输入「王」 → 选中「王建国」 → 左侧显示病历列表
7. 点击病历 → 右侧详情显示 5 个字段
8. 切换患者「李秀英」→ 病历列表刷新

- [ ] **Step 4: 提交**

```bash
git add src/views/MedicalHistoryView.vue
git commit -m "feat(records): 改造为按患者筛选的病历列表+详情"
```

---

## Task 8: 端到端构建验证

**Files:**
- Read: `docs/superpowers/specs/2026-06-17-ai-consultation-record-design.md`

- [ ] **Step 1: 全量构建**

Run: `cd frontend/doctor-workstation && npm run build 2>&1 | tee /tmp/build.log`
Expected: 0 错误 0 警告。

- [ ] **Step 2: 启动开发服务器**

Run: `npm run dev`
Expected: 5174 端口可访问。

- [ ] **Step 3: 端到端 spec 覆盖验证**

对照 spec 13 个章节，每项找一个对应实现：

| Spec 章节 | 实现位置 |
|---|---|
| 3. Architecture (ChatPanel + Drawer) | Task 4, 5, 6 |
| 4. Data Shapes | Task 1, 2 |
| 5. Component Contracts | Task 4, 5, 2, 3 |
| 6. Mock Strategy (5 字段提取规则) | Task 3 (`extract` function) |
| 7. Routing | Task 7（沿用 `/records`） |
| 8. Error Handling (空字段红框、保存校验) | Task 5 |
| 9. Accessibility (role="log", aria-busy) | Task 4, 5 |
| 10. Testing (8 项) | Task 7 Step 3 |
| 11. Risks (fallback "未提取到") | Task 3 |
| 13. Build Order (9 步) | Task 1-7 |

- [ ] **Step 4: 关闭 dev server**

- [ ] **Step 5: 提交最终文档（如有需要更新）**

如果 spec 或 plan 文件需要根据实际实现微调，更新并：

```bash
git add docs/
git commit -m "docs: 同步实现与 spec 的最终差异"
```
