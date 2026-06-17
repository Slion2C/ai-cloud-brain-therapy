# Spec — 问诊对话与 AI 病历生成

> **Status**: Draft
> **Date**: 2026-06-17
> **Branch**: `prototype-doctor-admin-optimization`
> **Project**: `frontend/doctor-workstation`

## 1. Background & Goal

医生工作站当前"问诊记录"是一个结构化表单（主诉/现病史/既往史/初步诊断 4 个 textarea），医生需手工填写。本次需求替换为：

- **模拟对话形态**输入：医生侧以聊天方式记录与患者的对话内容
- **AI 生成病历**：点击"AI 生成病历"按钮，对话文本被发送给 AI，提取结构化病历草稿
- **医生可编辑后保存**：AI 草稿在抽屉中可编辑，校验后保存为正式病历
- **病历列表与详情**：在 `/records` 页面按患者查询，查看已保存的病历

成功标准：医生通过 1 次点击从对话生成结构化病历草稿；草稿可逐字段编辑；保存后出现在 `/records` 列表。

## 2. Approach Decision

经过 3 方案权衡（A. 嵌入工作台 / B. 独立聊天页 / C. 全局聊天侧栏），**采用方案 A**：聊天 UI 嵌入 `OutpatientWorkbench.vue` 的"问诊记录" Tab；AI 生成结果通过右滑抽屉回填。

理由：
- 尊重 distill 决策（看诊不跳出主面板）
- 与 DESIGN.md 的"信息密度高、节奏清晰"原则一致
- 与现有开单/处方/审方的工作区风格统一

## 3. Architecture

```
┌────────────────────────────────────────────────────────────────────┐
│ doctor-workstation                                                  │
│                                                                     │
│  OutpatientWorkbench.vue                                            │
│   └─ <WorkPane>                                                     │
│      └─ 工作区 Tab 栏 (问诊 | 开单 | 处方 | 审核 | 完成)            │
│         └─ <ConsultationTab>  ← 改造现有问诊 Tab                    │
│            ├─ 左侧 60% : <ChatPanel>  对话 UI + 医生手写 + AI 按钮 │
│            └─ 右侧 40% : <PatientContextBar>  患者上下文(已有)      │
│                                                                     │
│  <TeleportDrawer>                                                   │
│    └─ <AiRecordDrawer>  ← 新组件                                    │
│       ├─ 加载态 (Mock 1.5-2.5s)                                     │
│       └─ 5 个字段可编辑 textarea + "保存" / "取消"                  │
│                                                                     │
│  /records 页面  ← 改造 MedicalHistoryView                            │
│   ├─ 顶部: 患者搜索/筛选 (按姓名 / 排队号 / ID)                     │
│   ├─ 左侧 360px: 该患者病历列表                                     │
│   └─ 右侧 主区: 选中病历的详情(只读)                                │
│                                                                     │
│  mockData.js                                                        │
│   ├─ mockConversations : Map<patientId, ChatMessage[]>              │
│   └─ mockMedicalRecords : MedicalRecord[]   ← 新增                  │
└────────────────────────────────────────────────────────────────────┘
```

### Component Boundaries

| 组件 | 职责 | 不负责 |
|---|---|---|
| `<ChatPanel>` | 渲染消息、输入框、AI 按钮、发送消息 | AI 调用、消息持久化、滚动到底部 |
| `<AiRecordDrawer>` | 渲染+编辑 AI 草稿、字段校验 | AI 调用、对话、跳转 |
| `useAiRecord()` | 包装 mock AI 提取 | UI |
| `useMedicalRecord()` | 病历 CRUD（实例共享）| UI、AI |
| `<RecordsView>` (改造) | 三段式：筛选 / 列表 / 详情 | 病历写入 |

### Data Flow — 病历生成

```
医生点击 [AI 生成病历]
  → ChatPanel 触发 emit('generate')
  → ConsultationTab 调用 useAiRecord().generate(conversation)
  → useAiRecord 调 mockAiService.extract(messages)  (1.5-2.5s 模拟延迟)
  → 返回结构化草稿 {chiefComplaint, presentHistory, pastHistory, physicalExam, diagnosis}
  → AiRecordDrawer 打开，渲染可编辑字段
  → 医生点击 [保存]
  → useMedicalRecord().create(payload)
  → mockMedicalRecords 数组追加一条
  → Drawer 关闭，ChatPanel 显示"✓ 病历已保存 (病历#xxx)"
```

## 4. Data Shapes

### ChatMessage

```ts
interface ChatMessage {
  id: string              // 'msg-' + 序号
  sender: 'doctor' | 'patient'
  text: string            // 1-2 句话
  ts: string              // ISO 时间
}
```

### MedicalRecord

```ts
interface MedicalRecord {
  id: string              // 'rec-' + 时间戳
  patientId: number
  patientName: string
  queNo: string           // 冗余存储便于列表显示
  doctorId: number
  doctorName: string
  createdAt: string       // ISO 时间
  status: 'draft' | 'confirmed'
  fields: {
    chiefComplaint: string
    presentHistory: string
    pastHistory: string
    physicalExam: string
    diagnosis: string
  }
}
```

## 5. Component Contracts

### `<ChatPanel>` (新)

```ts
// Props
props: {
  patientId: Number,            // 必填
  messages: ChatMessage[],      // 由父组件传入
  loading: Boolean,             // AI 生成中状态
}

// Emits
emit('generate'): void          // 点击 AI 生成按钮
emit('sendMessage', text): void // 医生在底部输入框发送消息
```

**职责**：
- 渲染消息列表（默认正序，与聊天习惯一致）
- 区分医生/患者气泡（左/右 + 头像 + 姓名）
- 底部输入框 + 发送按钮 + "AI 生成病历" 按钮
- 空状态：「请先选择患者开始问诊」

### `<AiRecordDrawer>` (新)

```ts
// Props
props: {
  open: Boolean,
  loading: Boolean,
  draft: {
    chiefComplaint: String,
    presentHistory: String,
    pastHistory: String,
    physicalExam: String,
    diagnosis: String,
  } | null
}

// Emits
emit('close'): void
emit('save', payload): void    // payload = 医生编辑后的 5 个字段
```

**职责**：
- 右侧抽屉，宽度 480px，背板遮罩（点击关闭需 confirm? **暂不阻塞**）
- 加载态：spinner + "AI 正在分析对话记录..."
- 5 个字段：每个 `<label>` + `<textarea>`，可编辑
- 底部：`[取消]` `[保存病历]`
- 校验：必填 `chiefComplaint`、`presentHistory`、`diagnosis` 至少非空

### `useAiRecord()`

```ts
{
  generating: Ref<boolean>,
  draft: Ref<Draft | null>,
  error: Ref<string | null>,
  generate(messages: ChatMessage[]): Promise<Draft>,
  reset(): void
}
```

**职责**：包装 mock AI 调用，1.5-2.5s 随机延迟，从对话中提取结构化字段。

### `useMedicalRecord()`

```ts
{
  records: Ref<MedicalRecord[]>,           // 工厂模式：多次调用共享同一份
  create(payload): MedicalRecord,          // 返回新增的 record
  getByPatient(patientId): MedicalRecord[],
  getById(id): MedicalRecord | undefined,
}
```

**存储**：模块级 `ref` 持有 `records` 数组。`mockMedicalRecords` 数组作为初始数据。

## 6. Mock Strategy

### `mockConversations` — 预生成对话

每个患者预生成 6-10 条对话：
- 患者侧 4-6 条，覆盖：症状、时长、伴随症状、过敏/手术/慢病、用药
- 医生侧 2-4 条，覆盖：问诊、确认

**示例（王建国，高风险）**：
```
patient: 医生您好，我父亲2小时前突然剧烈头痛，还吐了2次
doctor:   好的，头是哪个位置痛？是一跳一跳的还是持续的？
patient: 整个头都疼，胀痛那种，一阵一阵加重
doctor:   之前有没有高血压、糖尿病这些？
patient: 高血压10年了，糖尿病3年，以前还有一次脑梗
doctor:   眼睛看东西清楚吗？手脚发麻吗？
patient: 眼睛还行，腿有点软
doctor:   青霉素过敏吗？
patient: 对，青霉素过敏，用了会起疹子
```

### `mockMedicalRecords` — 预存 3-4 条历史病历

覆盖不同患者、不同状态，让 `/records` 页面有内容展示。

### AI 草稿提取（Mock 规则）

```ts
function extract(messages) {
  const patient = messages.filter(m => m.sender === 'patient').map(m => m.text)
  const all     = messages.map(m => m.text)
  return {
    chiefComplaint:  patient[0] || '',
    presentHistory:  patient.slice(0, 3).join('；') || '',
    pastHistory:     patient.find(t => /过敏|手术|糖尿病|高血压|病史/.test(t)) || '无明显既往史',
    physicalExam:    all.find(t => /BP|血压|T |心率|HR|神经系统/.test(t)) || '生命体征平稳',
    diagnosis:       '基于对话生成（Mock）— 待医生确认',
  }
}
```

**延迟**：1.5-2.5s 随机。

**字段为空时 fallback**：所有字段如果为空字符串，用"未提取到 — 请医生手动补充"。

### 写入路径

`useMedicalRecord().create(payload)` 调用时：
1. 生成 `id` （`rec-` + 当前时间戳）
2. 拼装 `patientName`、`queNo`（从 `mockPatients` 查询）
3. 拼装 `doctorId: 1, doctorName: '张明远'`（当前医生 — Mock 固定）
4. `status: 'confirmed'` （医生点保存 = 已确认）
5. `createdAt: new Date().toISOString()`
6. `unshift` 到 `records.value`

## 7. Routing & State Management

### 路由

不新增路由。`/records` 已存在（指向 `MedicalHistoryView`），**改造现有组件**：

| 路径 | 组件 | 说明 |
|---|---|---|
| `/records` | `MedicalHistoryView.vue`（重写内容）| 病历列表 + 详情（按患者筛选） |

URL 不持久化选中（避免与 `/queue?patientId=X` 重复）。

### 文件改动清单

```
src/
├─ views/
│  ├─ OutpatientWorkbench.vue       (改造: 问诊 Tab 内嵌 <ChatPanel>)
│  ├─ MedicalHistoryView.vue        (重写: 改造为 RecordsView; 保留旧文件名)
│  └─ ...
├─ components/
│  ├─ consultation/
│  │  ├─ ChatPanel.vue              (新)
│  │  └─ AiRecordDrawer.vue         (新)
│  └─ ...
├─ composables/
│  ├─ useAiRecord.js                (新)
│  └─ useMedicalRecord.js           (新)
└─ data/
   └─ mockData.js                   (新增 mockConversations + mockMedicalRecords)
```

### 状态管理

**不引入 Pinia**。两个 composable 用工厂模式持有模块级 `ref`：

- `useMedicalRecord` 内部用闭包持有 `records: MedicalRecord[]` 数组
- 同一进程多次调用 `useMedicalRecord()` **共享**同一份 records
- 不需要跨页面共享状态（`/records` 自己 filter；`OutpatientWorkbench` 通过 `getByPatient` 拉取）

### 与工作台 Tab 的整合

`OutpatientWorkbench.vue` 当前 `consultation` Tab 是一个**结构化表单**。这次改造：

- **保留**底部的 [暂存草稿] [保存并生成 AI 病历] 按钮逻辑
- **改写** Tab 主体为：左侧 `<ChatPanel>`（聊天 + AI 生成按钮） + 右侧 `<PatientContextBar>`（患者上下文）
- "暂存草稿" = 暂存聊天消息（仅会话内存，不持久化）
- "保存并生成 AI 病历" = **触发 `<AiRecordDrawer>`**

**问：原"问诊表单"的字段去哪？**
答：抽屉中（`<AiRecordDrawer>`），医生点 [保存] 时把整个表单字段写入 `MedicalRecord.fields`。**结构化字段是病历的内容**，不是问诊 Tab 的内容。

## 8. Error Handling

| 场景 | 表现 |
|---|---|
| 没选患者就点 AI 生成 | 按钮 disabled，hover 提示"请先选择患者" |
| AI 提取返回空（无患者消息） | 抽屉打开但字段全空，必填字段红框 + 提示"主诉/现病史/初步诊断 必填" |
| 抽屉保存时校验失败 | 红色 alert 区域列出缺失项，定位到第一个缺失字段 focus |
| `/records` 选了无病历患者 | 主区显示空状态 "该患者尚无病历" |
| 抽屉打开后医生改了字段又想关闭 | 二次确认（`confirm()`）防误关 |
| 同一患者多次保存 | 提示"已有病历 N 条，是否新增？"，避免覆盖（仅 toast，不阻塞） |

不引入全局错误边界，组件级 try/catch + `console.warn` 即可。

## 9. Accessibility

- 聊天消息用 `role="log" aria-live="polite"`，新增消息时屏幕阅读器播报
- AI 生成按钮：`aria-busy="true"` + `aria-label="AI 正在生成病历"`
- 抽屉：`role="dialog" aria-modal="true" aria-labelledby="drawer-title"`
- 抽屉打开时焦点移入；关闭时焦点回到触发按钮
- 所有按钮可键盘访问（`Enter` / `Space`）
- 颜色对比度沿用 DESIGN.md 规范

## 10. Testing

**手动验证清单**（原型阶段，不引入单元测试）：

1. 选「王建国」→ 聊天 Tab 显示 8 条预存消息
2. 在底部输入框输入文字 → 点 [发送] → 消息出现在底部
3. 点 [AI 生成病历] → 1.5-2.5s 后抽屉从右侧滑入
4. 抽屉内 5 个字段预填值（基于 mock 规则）
5. 医生修改「初步诊断」字段 → 点 [保存] → 抽屉关闭，工作台显示 toast "病历已保存"
6. 切到 `/records` → 顶部输入「王」 → 下拉选中「王建国」 → 左侧显示该患者病历列表（含刚保存的）
7. 点击病历 → 右侧详情显示 5 个字段
8. 切换患者「李秀英」→ 病历列表刷新

## 11. Risks & Mitigations

| 风险 | 缓解 |
|---|---|
| mock 提取规则不准，导致抽屉里字段全空 | fallback：所有字段如果为空，用"未提取到 — 请医生手动补充" |
| 聊天 UI 偏长，工作区滚动条出现 | 聊天容器 `max-height` 限定，消息列表内部滚动 |
| 抽屉打开后医生改了字段又想关闭 | 二次确认（`confirm()`）防误关 |
| 同一患者多次保存 | toast 提示"已有病历 N 条，是否新增"，不阻塞 |

## 12. Out of Scope

- 真实 LLM 接入（保留 mock 延迟）
- 病历 PDF 导出
- 病历模板 / 复制既往病历
- 多医生协作 / 评论
- 病历打印

## 13. Build Order

1. 新增 `mockConversations` 与 `mockMedicalRecords` 到 `mockData.js`
2. 新增 `useMedicalRecord.js` composable（带工厂模式）
3. 新增 `useAiRecord.js` composable
4. 新增 `<ChatPanel>` 组件
5. 新增 `<AiRecordDrawer>` 组件
6. 改造 `OutpatientWorkbench.vue` 问诊 Tab
7. 改造 `MedicalHistoryView.vue` 为 RecordsView
8. 手动验证 8 项测试清单
9. 构建验证 `npm run build`
