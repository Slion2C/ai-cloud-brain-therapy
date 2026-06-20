<template>
  <div class="workbench">
    <!-- ═══ 左栏：候诊列表 ═══ -->
    <aside class="queue-pane">
      <header class="queue-header">
        <h3>候诊队列</h3>
        <span class="queue-count">{{ filteredPatients.length }} 位</span>
      </header>

      <div class="queue-filters">
        <div class="search-wrap">
          <svg class="search-icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14" aria-hidden="true"><circle cx="7" cy="7" r="5"/><path d="M11 11l3.5 3.5"/></svg>
          <label for="wb-search" class="visually-hidden">搜索患者</label>
          <input id="wb-search" type="text" v-model="searchQuery" placeholder="姓名或主诉…" class="search-input" />
        </div>
        <div class="risk-filter">
          <label for="risk-filter" class="visually-hidden">风险筛选</label>
          <select id="risk-filter" v-model="riskFilter" class="risk-filter-select">
            <option v-for="f in riskFilters" :key="f.value" :value="f.value">{{ f.label }}</option>
          </select>
        </div>
      </div>

      <div v-if="loading" class="state-box">
        <div class="spinner"></div>
        <p>加载中…</p>
      </div>
      <div v-else-if="filteredPatients.length === 0" class="state-box">
        <h3>暂无匹配患者</h3>
        <p>尝试调整筛选条件</p>
      </div>
      <ul v-else class="queue-list" role="listbox" aria-label="候诊患者列表">
        <li
          v-for="p in sortedPatients"
          :key="p.id"
          class="queue-item"
          :class="{ active: selectedId === p.id, ['risk-' + p.risk]: true }"
          role="option"
          :aria-selected="selectedId === p.id"
          @click="selectPatient(p.id)"
        >
          <div class="queue-avatar" :class="['risk-' + p.risk]">{{ p.name[0] }}</div>
          <div class="queue-info">
            <div class="queue-name">
              <span>{{ p.name }}</span>
              <span class="queue-no">{{ p.queNo }} 号</span>
            </div>
            <div class="queue-detail">{{ p.complaint }}</div>
            <div class="queue-meta">
              <span class="status-tag" :class="p.status">{{ statusText(p.status) }}</span>
              <span v-if="draftCache[p.id]" class="draft-pill" :title="'该患者有 ' + (draftCache[p.id].length - getInitialMessages(p.id).length) + ' 条未保存草稿'">草稿</span>
            </div>
          </div>
        </li>
      </ul>
    </aside>

    <!-- ═══ 右栏：患者工作区 ═══ -->
    <section class="work-pane">
      <div v-if="!currentPatient" class="state-box state-empty">
        <svg viewBox="0 0 24 24" width="40" height="40" fill="none" stroke="var(--muted)" stroke-width="1.4"><rect x="3" y="3" width="18" height="18" rx="2"/><path d="M3 9h18"/><path d="M9 21V9"/></svg>
        <h3>从左侧选择患者</h3>
        <p>查看候诊队列并选择患者开始接诊</p>
      </div>

      <template v-else>
        <!-- ═══ 1. 患者识别 + 风险 — 最强视觉锚点 ═══ -->
        <header class="patient-id">
          <div class="patient-id-main">
            <div class="overview-avatar" :class="['risk-' + currentPatient.risk]" aria-hidden="true">{{ currentPatient.name[0] }}</div>
            <div class="patient-id-text">
              <div class="patient-id-line1">
                <h2>{{ currentPatient.name }}</h2>
                <span class="risk-pill" :class="['risk-' + currentPatient.risk]">
                  <span class="risk-dot"></span>
                  {{ currentPatient.risk === 'high' ? '高风险' : currentPatient.risk === 'mid' ? '中风险' : '低风险' }}
                </span>
              </div>
              <div class="patient-id-line2">
                <span>{{ currentPatient.gender }} · {{ currentPatient.age }} 岁</span>
                <span class="dot-sep">·</span>
                <span>{{ currentPatient.queNo }} 号</span>
                <span v-if="currentPatient.allergy" class="allergy-chip">
                  <svg viewBox="0 0 12 12" fill="none" stroke="currentColor" stroke-width="1.5" width="10" height="10" aria-hidden="true"><circle cx="6" cy="6" r="4.5"/><path d="M6 4v3M6 8.5v.5"/></svg>
                  过敏：{{ currentPatient.allergy }}
                </span>
              </div>
            </div>
          </div>
          <div class="patient-id-actions">
            <span v-if="getByPatient(currentPatient.id).length > 0" class="record-pill" :title="'该患者有 ' + getByPatient(currentPatient.id).length + ' 条病历'">
              <svg viewBox="0 0 14 14" fill="none" stroke="currentColor" stroke-width="1.5" width="11" height="11" aria-hidden="true"><path d="M3 1h6l2 2v9a1 1 0 0 1-1 1H3a1 1 0 0 1-1-1V2a1 1 0 0 1 1-1z"/><path d="M5 6h4M5 9h3"/></svg>
              {{ getByPatient(currentPatient.id).length }} 条病历
            </span>
            <button class="btn btn-secondary" @click="goLink('/outpatient-confirm?patientId=' + currentPatient.id)">门诊确认</button>
            <button class="btn btn-primary" @click="goLink('/prescription?patientId=' + currentPatient.id)">开具处方</button>
          </div>
        </header>

        <!-- AI 风险提醒 — 提升为强 label (顶部) -->
        <div v-if="aiRiskAlert" class="ai-alert" role="alert">
          <span class="ai-alert-label">AI 风险</span>
          <span class="ai-alert-text">{{ aiRiskAlert }}</span>
        </div>

        <!-- ═══ 2. 主诉 — 大字诊断核心, 视觉焦点 ═══ -->
        <section class="chief-zone">
          <div class="chief-label">主诉</div>
          <p class="chief-text">{{ currentPatient.complaint }}</p>
          <div class="chief-ai">
            <span class="chief-ai-label">AI 分诊</span>
            <span class="chief-ai-dept">神经内科</span>
            <span class="dot-sep">·</span>
            <span class="chief-ai-reason">突发性剧烈头痛 + 呕吐 + 高龄</span>
          </div>
        </section>

        <!-- ═══ 3. 上下文 (检查/检验 + 历史病历) — 紧凑, 默认折叠, 按需展开 ═══ -->
        <section class="context-zone">
          <button
            type="button"
            class="context-toggle"
            :aria-expanded="contextExpanded"
            @click="contextExpanded = !contextExpanded"
          >
            <svg class="context-chevron" :class="{ open: contextExpanded }" viewBox="0 0 12 12" fill="none" stroke="currentColor" stroke-width="1.5" width="10" height="10" aria-hidden="true"><path d="M3 4.5l3 3 3-3"/></svg>
            <span class="context-toggle-text">检查/检验与历史</span>
            <span class="context-count">{{ patientOrders.length + getByPatient(currentPatient.id).length }} 项</span>
          </button>
          <div v-if="contextExpanded" class="context-body">
            <div class="context-col">
              <h6>本次检查 / 检验</h6>
              <div v-if="patientOrders.length === 0" class="empty-hint">本次就诊尚无检查/检验</div>
              <ul v-else class="context-list">
                <li v-for="o in patientOrders" :key="o.id" class="context-item">
                  <span class="badge" :class="o.type === 'lab' ? 'badge-info' : 'badge-accent'">{{ o.type === 'lab' ? '检验' : '检查' }}</span>
                  <span class="context-item-name">{{ o.category }}</span>
                  <span class="status-tag" :class="o.status === 'completed' ? 'done' : 'wait'">{{ o.status === 'completed' ? '已完成' : '待结果' }}</span>
                </li>
              </ul>
            </div>
            <div class="context-col">
              <h6>历史病历</h6>
              <div v-if="getByPatient(currentPatient.id).length === 0" class="empty-hint">该患者尚无历史病历</div>
              <ul v-else class="context-list">
                <li v-for="r in getByPatient(currentPatient.id).slice(0, 3)" :key="r.id" class="context-item">
                  <span class="context-item-date">{{ formatDate(r.createdAt) }}</span>
                  <span class="context-item-name">{{ r.fields.diagnosis }}</span>
                </li>
              </ul>
            </div>
          </div>
        </section>

        <!-- 工作区 Tab -->
        <nav class="work-tabs" role="tablist">
          <button
            v-for="t in tabs"
            :key="t.id"
            type="button"
            role="tab"
            :aria-selected="activeTab === t.id"
            class="tab"
            :class="{ active: activeTab === t.id }"
            @click="activeTab = t.id"
          >
            {{ t.label }}
          </button>
        </nav>

        <!-- Tab 内容 -->
        <div class="work-tab-pane">
          <!-- 接诊对话 — 聊天 + AI 生成 -->
          <div v-if="activeTab === 'consultation'" class="consultation-tab">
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
          </div>

          <!-- 开单 — Step 1(检查/检验) → Step 2(选项目) -->
          <div v-else-if="activeTab === 'orders'" class="tab-section orders-tab">
            <!-- Step 1: 检查 or 检验 -->
            <div class="order-type-tabs">
              <button type="button" class="order-type-btn" :class="{ active: orderType === 'exam' }" @click="orderType = 'exam'">
                <span class="order-type-name">检查</span>
                <span class="order-type-count">{{ totalExamItems }} 项</span>
              </button>
              <button type="button" class="order-type-btn" :class="{ active: orderType === 'lab' }" @click="orderType = 'lab'">
                <span class="order-type-name">检验</span>
                <span class="order-type-count">{{ totalLabItems }} 项</span>
              </button>
            </div>

            <!-- 搜索项目 -->
            <div class="order-search">
              <svg class="search-icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="13" height="13" aria-hidden="true"><circle cx="7" cy="7" r="5"/><path d="M11 11l3.5 3.5"/></svg>
              <input v-model="orderSearch" type="text" placeholder="搜索{{ orderType === 'exam' ? '检查' : '检验' }}项目…" class="order-search-input" />
            </div>

            <!-- Step 2: 选项目 -->
            <div class="order-groups">
              <div v-for="(g, gKey) in filteredOrderGroups" :key="gKey" class="order-group">
                <h5>{{ g.label }} <span class="muted">{{ g.items.length }} 项</span></h5>
                <div class="order-grid">
                  <label v-for="item in g.items" :key="item.id" class="order-checkbox">
                    <input type="checkbox" :value="item.id" v-model="selectedOrders" />
                    <span>{{ item.name }}</span>
                  </label>
                </div>
              </div>
              <div v-if="filteredOrderGroups.length === 0" class="empty-hint">未找到匹配项目，尝试其他关键词</div>
            </div>

            <!-- 已选摘要 + 检查目的 -->
            <div class="order-summary">
              <div class="order-summary-top">
                <div class="form-row">
                  <label>检查目的</label>
                  <input v-model="orderNotes" type="text" placeholder="如：急诊头颅 CT 排除脑出血" />
                </div>
                <div v-if="selectedOrders.length > 0" class="selected-list">
                  <span class="selected-label">已选 {{ selectedOrders.length }} 项：</span>
                  <span v-for="(sid, idx) in selectedOrders" :key="sid" class="selected-chip" @click="selectedOrders = selectedOrders.filter(s => s !== sid)" :title="'点击移除 ' + getItemName(sid)">
                    {{ getItemName(sid) }} <span class="chip-remove">×</span>
                  </span>
                </div>
              </div>
              <button class="btn btn-secondary" @click="selectedOrders = []">清空</button>
              <button class="btn btn-primary" :disabled="selectedOrders.length === 0" @click="submitOrders">
                确认开单 ({{ selectedOrders.length }})
              </button>
            </div>
          </div>

          <!-- 处方 — AI 智能开方 + 人工审核 -->
          <div v-else-if="activeTab === 'prescription'" class="tab-section rx-tab">
            <!-- AI 智能开方 -->
            <div class="rx-ai-bar">
              <button
                type="button"
                class="btn btn-primary rx-ai-btn"
                :disabled="aiRxGenerating"
                @click="generateAiPrescription"
              >
                <span v-if="aiRxGenerating" class="spinner spinner-sm" aria-hidden="true"></span>
                {{ aiRxGenerating ? 'AI 分析中…' : 'AI 智能开方' }}
              </button>
              <span class="rx-ai-hint">基于患者主诉与诊断智能推荐处方，医生审核后生效</span>
            </div>

            <!-- AI 处方审核面板 -->
            <div v-if="aiRxDraft.length > 0" class="rx-review-panel">
              <div class="rx-review-header">
                <h5>AI 推荐处方 ({{ aiRxDraft.length }} 种药品)</h5>
                <div class="rx-review-actions">
                  <button class="btn btn-ghost btn-sm" @click="acceptAllAiRx">全部接受</button>
                  <button class="btn btn-ghost btn-sm" @click="rejectAllAiRx">全部拒绝</button>
                  <button class="btn btn-ghost btn-sm" @click="aiRxDraft = []" title="关闭 AI 推荐">×</button>
                </div>
              </div>
              <div v-for="(rx, idx) in aiRxDraft" :key="'ai-' + idx" class="rx-review-item" :class="{ accepted: rx.accepted, rejected: rx.rejected }">
                <div class="rx-review-main">
                  <div class="rx-review-name">{{ rx.name }} <span class="rx-review-spec">{{ rx.spec }}</span></div>
                  <div class="rx-review-meta">{{ rx.dosage }} · {{ rx.frequency }} · {{ rx.route }}</div>
                  <div v-if="rx.reason" class="rx-review-reason">{{ rx.reason }}</div>
                </div>
                <div class="rx-review-btns">
                  <button v-if="!rx.accepted && !rx.rejected" class="btn btn-sm btn-primary" @click="acceptAiRx(idx)">接受</button>
                  <button v-if="!rx.accepted && !rx.rejected" class="btn btn-sm btn-secondary" @click="rejectAiRx(idx)">拒绝</button>
                  <span v-if="rx.accepted" class="rx-status accepted">已接受</span>
                  <span v-if="rx.rejected" class="rx-status rejected">已拒绝</span>
                </div>
              </div>
            </div>

            <!-- 手动处方列表 -->
            <div v-for="(drug, idx) in drugs" :key="idx" class="drug-entry">
              <button v-if="drugs.length > 1" class="drug-remove" @click="removeDrug(idx)" :aria-label="'删除 ' + (drug.name || '药品')">×</button>
              <div class="form-row two-col">
                <div>
                  <label class="required">药品名称</label>
                  <input v-model="drug.name" type="text" placeholder="输入药品名称" />
                </div>
                <div>
                  <label class="required">规格</label>
                  <input v-model="drug.spec" type="text" placeholder="如 250ml:50g" />
                </div>
              </div>
              <div class="form-row three-col">
                <div>
                  <label class="required">用量</label>
                  <input v-model="drug.dosage" type="text" placeholder="如 250ml" />
                </div>
                <div>
                  <label class="required">频次</label>
                  <select v-model="drug.frequency">
                    <option>每日 1 次</option>
                    <option>每日 2 次</option>
                    <option>每日 3 次</option>
                    <option>每 8 小时</option>
                    <option>睡前 1 次</option>
                  </select>
                </div>
                <div>
                  <label class="required">用法</label>
                  <select v-model="drug.route">
                    <option>口服</option>
                    <option>静脉滴注</option>
                    <option>外用</option>
                  </select>
                </div>
              </div>
            </div>
            <button class="btn btn-ghost btn-sm" @click="addDrug">+ 添加药品</button>
            <div class="tab-actions">
              <span class="muted">共 {{ drugs.length }} 种</span>
              <button class="btn btn-secondary" @click="savePrescriptionDraft">暂存</button>
              <button class="btn btn-primary" :disabled="submittingRx" @click="submitPrescription">
                {{ submittingRx ? '提交中…' : '提交处方' }}
              </button>
            </div>
          </div>

          <!-- 完成就诊 -->
          <div v-else-if="activeTab === 'confirm'" class="tab-section">
            <p class="section-desc">确认后患者状态将标记为「已完成」</p>
            <div class="confirm-summary">
              <div class="info-row"><span>本次诊断</span><span>{{ summaryDiagnosis }}</span></div>
              <div class="info-row"><span>已开检查</span><span>{{ patientOrders.filter(o => o.type !== 'lab').length }} 项</span></div>
              <div class="info-row"><span>已开检验</span><span>{{ patientOrders.filter(o => o.type === 'lab').length }} 项</span></div>
              <div class="info-row"><span>处方药品</span><span>{{ drugs.length }} 种</span></div>
            </div>
            <div class="tab-actions">
              <button class="btn btn-secondary" @click="goLink('/queue')">返回候诊</button>
              <button class="btn btn-primary" :disabled="visitConfirmed" @click="confirmVisit">
                {{ visitConfirmed ? '✓ 已确认' : '确认完成就诊' }}
              </button>
            </div>
          </div>

          <AiRecordDrawer
            :open="drawerOpen"
            :loading="generating"
            :draft="draft"
            @close="onDrawerClose"
            @save="onDrawerSave"
          />

          <Teleport to="body">
            <div class="toast" :class="[toastType, toastVisible ? 'show' : '']" role="alert" aria-live="polite">{{ toastMsg }}</div>
          </Teleport>
        </div>
      </template>
    </section>

    <!-- AI 审核中提示（保留 Mock 节奏） -->
    <Teleport to="body">
      <div v-if="showAiModal" class="ai-modal-mask" role="dialog" aria-modal="true">
        <div class="ai-modal">
          <div class="spinner"></div>
          <p class="ai-modal-title">AI 处方审核中</p>
          <p class="ai-modal-hint">正在分析药物相互作用及用药风险</p>
        </div>
      </div>
    </Teleport>
  </div>
</template>

<script setup lang="ts">// @ts-nocheck
import { ref, computed, onMounted, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { mockPatients, mockOrders, EXAM_CATEGORIES, LAB_CATEGORIES, getConversationByPatient } from '@/data/mockData'
import { useAiRecord } from '@/composables/useAiRecord'
import { useMedicalRecord } from '@/composables/useMedicalRecord'
import ChatPanel from '@/components/consultation/ChatPanel.vue'
import AiRecordDrawer from '@/components/consultation/AiRecordDrawer.vue'

const router = useRouter()
const route = useRoute()

// ═══ 候诊列表 ═══
const loading = ref(true)
const searchQuery = ref('')
const riskFilter = ref('all')
const selectedId = ref(null)
const riskFilters = [
  { value: 'all', label: '全部' },
  { value: 'high', label: '高风险' },
  { value: 'mid', label: '中风险' },
  { value: 'low', label: '低风险' },
]

const filteredPatients = computed(() =>
  mockPatients.filter(p => {
    if (searchQuery.value && !p.name.includes(searchQuery.value) && !p.complaint.includes(searchQuery.value)) return false
    if (riskFilter.value !== 'all' && p.risk !== riskFilter.value) return false
    return true
  })
)

const sortedPatients = computed(() => {
  const list = [...filteredPatients.value]
  const riskWeight = { high: 3, mid: 2, low: 1 }
  return list.sort((a, b) => riskWeight[b.risk] - riskWeight[a.risk] || a.queNo.localeCompare(b.queNo))
})

const currentPatient = computed(() =>
  selectedId.value ? mockPatients.find(p => p.id === selectedId.value) : null
)

const patientOrders = computed(() =>
  currentPatient.value ? mockOrders.filter(o => o.patientId === currentPatient.value.id) : []
)

const aiRiskAlert = computed(() => {
  if (!currentPatient.value) return ''
  if (currentPatient.value.risk === 'high') {
    return `${currentPatient.value.name} 高风险：年龄 ${currentPatient.value.age} 岁，${currentPatient.value.complaint}，建议优先完成头颅 CT 排查。`
  }
  if (currentPatient.value.allergy) {
    return `用药注意：患者对 ${currentPatient.value.allergy} 过敏，开方时需规避。`
  }
  return ''
})

function statusText(s) { return { wait: '待诊', treating: '就诊中', done: '已完成' }[s] || '' }

// 按 patientId 缓存医生补充的草稿消息（不覆盖预存对话）
const draftCache = ref({})

function getInitialMessages(patientId) {
  return [...getConversationByPatient(patientId)]
}

function hasUnsavedDraft(patientId) {
  const cached = draftCache.value[patientId]
  if (!cached) return false
  const baseline = getInitialMessages(patientId)
  // 草稿比预存对话多出任何消息 → 有未保存内容
  return cached.length > baseline.length || cached.some((m, i) => {
    const base = baseline[i]
    return !base || m.id !== base.id || m.text !== base.text
  })
}

function selectPatient(id) {
  if (id === selectedId.value) return
  // 检查当前患者是否有未保存草稿
  if (selectedId.value && hasUnsavedDraft(selectedId.value)) {
    if (!confirm('当前患者有未保存的问诊草稿，切换后可在原患者卡片上继续。是否继续切换？')) return
    // 把当前 localMessages 缓存到草稿库
    draftCache.value[selectedId.value] = [...localMessages.value]
  }
  selectedId.value = id
  activeTab.value = 'consultation'
}

// ═══ 工作区 Tab ═══
const activeTab = ref('consultation')
const tabs = [
  { id: 'consultation', label: '接诊对话' },
  { id: 'orders', label: '开单' },
  { id: 'prescription', label: '处方' },
  { id: 'confirm', label: '完成就诊' },
]

// 问诊聊天 + AI 生成 + 抽屉
const { generating, draft, generate: runGenerate, reset: resetAi } = useAiRecord()
const { create: createRecord, getByPatient } = useMedicalRecord()

const localMessages = ref([])
const drawerOpen = ref(false)
const contextExpanded = ref(false) // 上下文区 (检查/检验 + 历史) 默认折叠
const toastMsg = ref('')
const toastVisible = ref(false)
const toastType = ref('info')

function showToast(msg, type = 'info') {
  toastMsg.value = msg
  toastType.value = type
  toastVisible.value = true
  // success 类型 5s (病历保存等关键事件)，其他 3s
  const duration = type === 'success' ? 5000 : 3000
  setTimeout(() => { toastVisible.value = false }, duration)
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
  // 立即打开抽屉显示加载状态，避免主区静止 1.5-2.5s
  drawerOpen.value = true
  await runGenerate(localMessages.value)
  // 生成完成后才标记有未保存修改
}

function onDrawerClose() {
  drawerOpen.value = false
  resetAi()
}

function onDrawerSave(fields) {
  if (!currentPatient.value) return
  const rec = createRecord({
    patientId: currentPatient.value.id,
    fields,
  })
  drawerOpen.value = false
  resetAi()
  showToast(`病历已保存 (${rec.id})`, 'success')
}

function formatDate(iso) {
  if (!iso) return ''
  const d = new Date(iso)
  return `${d.getMonth() + 1}月${d.getDate()}日 ${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}

// 监听选中患者变化，初始化对话
watch(selectedId, (newId) => {
  // 如果 selectPatient 已经把草稿缓存了，这里直接从草稿恢复
  if (newId && draftCache.value[newId]) {
    localMessages.value = [...draftCache.value[newId]]
  } else if (newId) {
    localMessages.value = getInitialMessages(newId)
  } else {
    localMessages.value = []
  }
  resetAi()
  drawerOpen.value = false
  contextExpanded.value = false
}, { immediate: true })

// 开单 — Step 1(检查/检验) → Step 2(选项目)
const orderType = ref('exam')
const orderSearch = ref('')
const selectedOrders = ref([])
const orderNotes = ref('')

const totalExamItems = computed(() =>
  Object.values(EXAM_CATEGORIES).reduce((n, arr) => n + arr.length, 0)
)
const totalLabItems = computed(() =>
  Object.values(LAB_CATEGORIES).reduce((n, arr) => n + arr.length, 0)
)

const examGroups = [
  { key: 'imaging', label: '影像类检查', items: EXAM_CATEGORIES.imaging },
  { key: 'functional', label: '功能检查', items: EXAM_CATEGORIES.functional },
  { key: 'endoscopy', label: '内镜微创', items: EXAM_CATEGORIES.endoscopy },
  { key: 'procedure', label: '专科操作', items: EXAM_CATEGORIES.procedure },
]
const labGroups = [
  { key: 'blood', label: '血液检验', items: LAB_CATEGORIES.blood },
  { key: 'urine', label: '尿液检验', items: LAB_CATEGORIES.urine },
  { key: 'stool', label: '粪便检验', items: LAB_CATEGORIES.stool },
  { key: 'microbiology', label: '微生物检验', items: LAB_CATEGORIES.microbiology },
  { key: 'pathology', label: '病理检验', items: LAB_CATEGORIES.pathology },
  { key: 'other', label: '其他检验', items: LAB_CATEGORIES.other },
]

const filteredOrderGroups = computed(() => {
  const groups = orderType.value === 'exam' ? examGroups : labGroups
  if (!orderSearch.value) return groups
  const q = orderSearch.value.toLowerCase()
  return groups.map(g => ({
    ...g,
    items: g.items.filter(i => i.name.toLowerCase().includes(q) || i.id.includes(q)),
  })).filter(g => g.items.length > 0)
})

// 从 exam + lab 全局查 item name（用于 chip 展示）
const allOrderItems = computed(() => {
  const map = {}
  ;[...Object.values(EXAM_CATEGORIES), ...Object.values(LAB_CATEGORIES)].flat().forEach(i => { map[i.id] = i.name })
  return map
})
function getItemName(id) { return allOrderItems.value[id] || id }

function submitOrders() {
  selectedOrders.value = []
  orderNotes.value = ''
  orderSearch.value = ''
  activeTab.value = 'prescription'
}

// 处方 — AI 智能开方 + 人工审核
const drugs = ref([{ name: '甘露醇注射液', spec: '250ml:50g', dosage: '250ml', frequency: '每日 2 次', route: '静脉滴注' }])
const submittingRx = ref(false)
const showAiModal = ref(false)
const aiRxGenerating = ref(false)
const aiRxDraft = ref([]) // [{name, spec, dosage, frequency, route, reason, accepted, rejected}]

function addDrug() {
  drugs.value.push({ name: '', spec: '', dosage: '', frequency: '每日 1 次', route: '口服' })
}
function removeDrug(idx) {
  if (drugs.value.length > 1) drugs.value.splice(idx, 1)
}
function savePrescriptionDraft() { /* mock */ }

// AI 智能开方：基于患者主诉 mock 推荐
function generateAiPrescription() {
  if (!currentPatient.value) return
  aiRxGenerating.value = true
  const p = currentPatient.value
  const delay = 1500 + Math.random() * 1000
  setTimeout(() => {
    aiRxGenerating.value = false
    // 根据患者主诉 mock 推荐处方
    const rxMap = {
      high: [
        { name: '甘露醇注射液', spec: '250ml:50g', dosage: '250ml', frequency: '每 8 小时', route: '静脉滴注', reason: '基于突发头痛 + 呕吐，建议降颅压脱水治疗' },
        { name: '氨甲环酸注射液', spec: '5ml:0.5g', dosage: '1g', frequency: '每日 2 次', route: '静脉滴注', reason: '辅助止血，防止出血加重' },
        { name: '硝苯地平控释片', spec: '30mg', dosage: '30mg', frequency: '每日 1 次', route: '口服', reason: '患者高血压病史，控制血压' },
      ],
      mid: [
        { name: '阿司匹林肠溶片', spec: '100mg', dosage: '100mg', frequency: '每日 1 次', route: '口服', reason: '基于肢体麻木主诉，抗血小板治疗' },
        { name: '甲钴胺片', spec: '0.5mg', dosage: '0.5mg', frequency: '每日 3 次', route: '口服', reason: '营养神经，辅助恢复' },
      ],
      low: [
        { name: '对乙酰氨基酚片', spec: '500mg', dosage: '500mg', frequency: '每日 1 次', route: '口服', reason: '对症止痛，患者无禁忌' },
      ],
    }
    const base = rxMap[p.risk] || rxMap.low
    // 规避过敏药
    const filtered = p.allergy ? base.filter(d => !d.name.includes(p.allergy.replace('过敏', '').trim())) : base
    aiRxDraft.value = filtered.map(d => ({ ...d, accepted: false, rejected: false }))
  }, delay)
}

function acceptAiRx(idx) { aiRxDraft.value[idx].accepted = true; drugs.value.push({ ...aiRxDraft.value[idx] }) }
function rejectAiRx(idx) { aiRxDraft.value[idx].rejected = true }
function acceptAllAiRx() {
  aiRxDraft.value.forEach((d, i) => { if (!d.accepted && !d.rejected) { d.accepted = true; drugs.value.push({ ...d }) } })
}
function rejectAllAiRx() {
  aiRxDraft.value.forEach(d => { d.accepted = false; d.rejected = true })
}

function submitPrescription() {
  const emptyIdx = drugs.value.findIndex(d => !d.name.trim())
  if (emptyIdx >= 0) { showToast('第 ' + (emptyIdx + 1) + ' 项药品名称不能为空', 'warning'); return }
  submittingRx.value = true
  showAiModal.value = true
  setTimeout(() => {
    showAiModal.value = false
    submittingRx.value = false
    activeTab.value = 'confirm'
  }, 1800)
}

// 完成就诊
const visitConfirmed = ref(false)
const summaryDiagnosis = computed(() => {
  const records = currentPatient.value ? getByPatient(currentPatient.value.id) : []
  return records[0]?.fields?.diagnosis || '待确定'
})
function confirmVisit() {
  visitConfirmed.value = true
  setTimeout(() => router.push('/queue'), 600)
}

function goLink(path) { router.push(path) }

onMounted(() => {
  // 从候诊页深链接时自动选中患者
  const pid = Number(route.query.patientId)
  if (pid && mockPatients.find(p => p.id === pid)) {
    selectedId.value = pid
  }
  setTimeout(() => { loading.value = false }, 400)
})
</script>

<style scoped>
/* ═══ 布局：左栏队列 + 右栏工作区 ═══ */
.workbench {
  display: grid;
  grid-template-columns: 320px 1fr;
  gap: 16px;
  height: calc(100vh - var(--header-h) - 32px);
  min-height: 600px;
}

/* ═══ 队列侧栏 ═══ */
.queue-pane {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.queue-header {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  padding: 16px 20px 8px;
  border-bottom: 1px solid var(--border);
}
.queue-header h3 { font: 600 14px/1 var(--font-display); margin: 0; }
.queue-count { font: 400 12px/1 var(--font-mono); color: var(--muted); }

.queue-filters { padding: 12px 16px; border-bottom: 1px solid var(--border); }
.search-wrap { position: relative; }
.search-icon { position: absolute; left: 10px; top: 50%; transform: translateY(-50%); color: var(--muted); pointer-events: none; }
.search-input { width: 100%; padding: 7px 10px 7px 30px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.4 var(--font-body); outline: none; background: var(--bg); }
.search-input:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.filter-chips { display: flex; gap: 6px; margin-top: 8px; }
.risk-filter { margin-top: 8px; }
.risk-filter-select { width: 100%; padding: 6px 10px; border: 1px solid var(--border); border-radius: 6px; font: 500 12px/1.3 var(--font-body); color: var(--fg); background: var(--surface); cursor: pointer; outline: none; appearance: none; -webkit-appearance: none; background-image: url("data:image/svg+xml,%3Csvg viewBox='0 0 16 16' xmlns='http://www.w3.org/2000/svg' fill='none' stroke='%236b7c7a' stroke-width='1.5'%3E%3Cpath d='M4 6l4 4 4-4'/%3E%3C/svg%3E"); background-repeat: no-repeat; background-position: right 8px center; background-size: 12px 12px; padding-right: 26px; }
.risk-filter-select:focus { border-color: var(--accent); }

.queue-list { list-style: none; padding: 6px 0; margin: 0; flex: 1; overflow-y: auto; }
.queue-item { display: flex; gap: 10px; padding: 10px 16px; cursor: pointer; border-left: 3px solid transparent; transition: background 0.12s; }
.queue-item:hover { background: var(--fg-soft); }
.queue-item.active { background: var(--accent-soft); border-left-color: var(--accent); }
.queue-item.risk-high { border-left-color: transparent; }
.queue-item.risk-high.active { border-left-color: var(--danger); }
.queue-avatar { width: 34px; height: 34px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 600 13px/1 var(--font-display); flex-shrink: 0; }
.queue-avatar.risk-high { background: var(--danger-soft); color: var(--danger); }
.queue-avatar.risk-mid { background: var(--warning-soft); color: var(--warning); }
.queue-info { flex: 1; min-width: 0; }
.queue-name { display: flex; justify-content: space-between; align-items: baseline; gap: 6px; }
.queue-name span:first-child { font: 600 13px/1.3 var(--font-body); }
.queue-no { font: 400 11px/1 var(--font-mono); color: var(--muted); }
.queue-detail { font: 400 12px/1.4 var(--font-body); color: var(--muted); margin-top: 2px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.queue-meta { display: flex; gap: 6px; margin-top: 4px; align-items: center; }
.risk-pill { padding: 1px 6px; border-radius: 999px; font: 500 10px/1.3 var(--font-body); }
.risk-pill.high { background: var(--danger-soft); color: var(--danger); }
.draft-pill { padding: 1px 6px; border-radius: 999px; font: 500 10px/1.3 var(--font-body); background: var(--info-soft); color: var(--info); }

/* ═══ 工作区（右栏） ═══ */
.work-pane { overflow-y: auto; padding-right: 4px; }
.state-empty { padding-top: 80px; }

/* ═══ 1. 患者识别 + 风险 — 顶部强锚点 ═══ */
.patient-id { display: flex; justify-content: space-between; align-items: center; gap: 16px; padding: 18px 20px; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); margin-bottom: 12px; }
.patient-id-main { display: flex; align-items: center; gap: 16px; flex: 1; min-width: 0; }
.overview-avatar { width: 52px; height: 52px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 700 20px/1 var(--font-display); flex-shrink: 0; }
.overview-avatar.risk-high { background: var(--danger-soft); color: var(--danger); }
.overview-avatar.risk-mid { background: var(--warning-soft); color: var(--warning); }
.overview-avatar.risk-low { background: var(--success-soft); color: var(--success); }
.patient-id-text { flex: 1; min-width: 0; }
.patient-id-line1 { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.patient-id-line1 h2 { font: 700 22px/1.2 var(--font-display); color: var(--fg); margin: 0; letter-spacing: -0.01em; }
.patient-id-line2 { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; margin-top: 6px; font: 400 12px/1.4 var(--font-body); color: var(--muted); }
.dot-sep { color: var(--border); }
.risk-pill { display: inline-flex; align-items: center; gap: 5px; padding: 3px 10px; border-radius: 999px; font: 600 11px/1.2 var(--font-mono); letter-spacing: 0.04em; }
.risk-pill.risk-high { background: var(--danger-soft); color: var(--danger); }
.risk-pill.risk-mid { background: var(--warning-soft); color: var(--warning); }
.risk-pill.risk-low { background: var(--success-soft); color: var(--success); }
.risk-dot { width: 6px; height: 6px; border-radius: 50%; background: currentColor; }
.allergy-chip { display: inline-flex; align-items: center; gap: 4px; padding: 2px 8px; border-radius: 6px; font: 500 11px/1.3 var(--font-body); color: var(--danger); background: var(--danger-soft); margin-left: 4px; }
.patient-id-actions { display: flex; align-items: center; gap: 8px; flex-shrink: 0; }
.record-pill { display: inline-flex; align-items: center; gap: 4px; padding: 4px 10px; font: 500 11px/1.3 var(--font-body); color: var(--accent); background: var(--accent-soft); border-radius: 999px; }

/* AI 风险提醒 — 强 label */
.ai-alert { display: flex; align-items: center; gap: 12px; padding: 12px 16px; background: var(--danger-soft); border: none; border-left: 4px solid var(--danger); border-radius: 0 var(--radius-md) var(--radius-md) 0; margin-bottom: 16px; }
.ai-alert-label { font: 600 11px/1 var(--font-mono); color: var(--danger); letter-spacing: 0.04em; flex-shrink: 0; padding: 3px 10px; background: var(--surface); border: 1px solid color-mix(in oklch, var(--danger) 25%, transparent); border-radius: 999px; }
.ai-alert-text { font: 500 13px/1.5 var(--font-body); color: var(--fg); }

/* ═══ 2. 主诉 — 大字诊断核心, 视觉焦点 ═══ */
.chief-zone { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); padding: 24px 28px; margin-bottom: 12px; }
.chief-label { font: 500 10px/1 var(--font-mono); color: var(--muted); text-transform: uppercase; letter-spacing: 0.1em; margin-bottom: 10px; }
.chief-text { font: 600 26px/1.35 var(--font-display); color: var(--fg); margin: 0 0 14px; letter-spacing: -0.015em; }
.chief-ai { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; font: 400 12px/1.5 var(--font-body); color: var(--muted); padding-top: 12px; border-top: 1px solid var(--border); }
.chief-ai-label { font: 500 10px/1 var(--font-mono); color: var(--accent); text-transform: uppercase; letter-spacing: 0.1em; padding: 2px 6px; background: var(--accent-soft); border-radius: 4px; }
.chief-ai-dept { color: var(--fg); font-weight: 500; }
.chief-ai-reason { color: var(--muted); }

/* ═══ 3. 上下文 (检查/检验 + 历史) — 紧凑 + 折叠 ═══ */
.context-zone { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); margin-bottom: 16px; overflow: hidden; }
.context-toggle { width: 100%; display: flex; align-items: center; gap: 8px; padding: 10px 16px; border: 0; background: transparent; text-align: left; cursor: pointer; font: 500 12px/1.3 var(--font-body); color: var(--muted); transition: background 0.15s, color 0.15s; }
.context-toggle:hover { background: var(--fg-soft); color: var(--fg); }
.context-chevron { transition: transform 0.15s var(--ease-out); flex-shrink: 0; }
.context-chevron.open { transform: rotate(180deg); }
.context-toggle-text { flex: 1; }
.context-count { font: 400 11px/1 var(--font-mono); color: var(--muted); }
.context-body { display: grid; grid-template-columns: 1fr 1fr; gap: 20px; padding: 14px 20px 18px; border-top: 1px solid var(--border); }
.context-col h6 { font: 500 10px/1 var(--font-mono); color: var(--muted); text-transform: uppercase; letter-spacing: 0.1em; margin: 0 0 8px; }
.context-list { list-style: none; padding: 0; margin: 0; }
.context-item { display: flex; align-items: center; gap: 8px; padding: 5px 0; font: 400 12px/1.4 var(--font-body); }
.context-item-name { flex: 1; color: var(--fg); min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.context-item-date { font: 400 11px/1 var(--font-mono); color: var(--muted); flex-shrink: 0; }
.empty-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); padding: 8px 0; text-align: center; }
.muted { color: var(--muted); }

/* ═══ Tab ═══ */
.work-tabs { display: flex; gap: 0; background: transparent; border: 0; border-bottom: 1px solid var(--border); border-radius: 0; padding: 0; margin-bottom: 12px; }
.tab { flex: 1; padding: 10px 12px 12px; border: 0; background: transparent; font: 500 13px/1 var(--font-body); color: var(--muted); cursor: pointer; border-radius: 0; transition: color 0.15s; position: relative; }
.tab:hover { color: var(--fg); }
.tab.active { color: var(--accent); font-weight: 600; }
.tab.active::after { content: ''; position: absolute; left: 12px; right: 12px; bottom: -1px; height: 2px; background: var(--accent); border-radius: 1px; }

.work-tab-pane { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); padding: 18px 20px; }
.tab-section { display: flex; flex-direction: column; gap: 12px; }
.section-desc { font: 400 12px/1.4 var(--font-body); color: var(--muted); margin: 0 0 4px; }

.form-row { display: flex; flex-direction: column; gap: 4px; }
.form-row.two-col, .form-row.three-col { display: grid; gap: 12px; }
.form-row.two-col { grid-template-columns: 1fr 1fr; }
.form-row.three-col { grid-template-columns: 1fr 1fr 1fr; }
.form-row label, label.required { font: 500 12px/1.3 var(--font-body); color: var(--fg); }
.form-row input, .form-row textarea, .form-row select { padding: 7px 10px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.4 var(--font-body); outline: none; background: var(--bg); resize: vertical; }
.form-row input:focus, .form-row textarea:focus, .form-row select:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.form-row textarea { font-family: var(--font-body); }

.tab-actions { display: flex; gap: 8px; justify-content: flex-end; align-items: center; margin-top: 8px; padding-top: 12px; border-top: 1px solid var(--border); }
.tab-actions .muted { margin-right: auto; font: 400 12px/1 var(--font-body); }

/* 开单 — Step 1(检查/检验) → Step 2(选项目) */
.orders-tab { display: flex; flex-direction: column; gap: 12px; }
.order-type-tabs { display: flex; gap: 8px; }
.order-type-btn { flex: 1; display: flex; flex-direction: column; align-items: center; gap: 4px; padding: 14px 16px; border: 1px solid var(--border); border-radius: var(--radius-md); background: var(--surface); cursor: pointer; transition: all 0.15s; }
.order-type-btn:hover { border-color: var(--accent); }
.order-type-btn.active { border-color: var(--accent); background: var(--accent-soft); }
.order-type-name { font: 600 14px/1.3 var(--font-display); color: var(--fg); }
.order-type-count { font: 400 11px/1 var(--font-mono); color: var(--muted); }

.order-search { position: relative; }
.order-search .search-icon { position: absolute; left: 10px; top: 50%; transform: translateY(-50%); color: var(--muted); pointer-events: none; }
.order-search-input { width: 100%; padding: 7px 10px 7px 30px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.4 var(--font-body); outline: none; background: var(--bg); }
.order-search-input:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }

.order-groups { display: flex; flex-direction: column; gap: 12px; }

.order-summary { display: flex; gap: 8px; align-items: flex-end; flex-wrap: wrap; padding-top: 10px; border-top: 1px solid var(--border); }
.order-summary-top { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 8px; }
.selected-list { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.selected-label { font: 400 11px/1.3 var(--font-mono); color: var(--muted); white-space: nowrap; }
.selected-chip { display: inline-flex; align-items: center; gap: 3px; padding: 1px 8px; background: var(--accent-soft); color: var(--accent); border-radius: 999px; font: 500 11px/1.3 var(--font-body); cursor: pointer; transition: background 0.1s; }
.selected-chip:hover { background: var(--danger-soft); color: var(--danger); }
.chip-remove { font-size: 14px; line-height: 1; opacity: 0.6; }

.order-group h5 { font: 500 12px/1 var(--font-body); margin: 0 0 6px; padding-bottom: 4px; border-bottom: 1px solid var(--border); }
.order-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(180px, 1fr)); gap: 6px; margin-bottom: 6px; }
.order-checkbox { display: flex; align-items: center; gap: 6px; padding: 5px 8px; border: 1px solid var(--border); border-radius: 6px; font: 400 12px/1.3 var(--font-body); cursor: pointer; }
.order-checkbox:has(input:checked) { background: var(--accent-soft); border-color: var(--accent); }
.order-checkbox input { margin: 0; }

/* 处方 — AI 智能开方 + 人工审核 */
.rx-tab { display: flex; flex-direction: column; gap: 14px; }
.rx-ai-bar { display: flex; align-items: center; gap: 12px; padding: 12px 16px; background: var(--accent-bg); border: 1px solid color-mix(in oklch, var(--accent) 18%, transparent); border-radius: var(--radius-md); }
.rx-ai-btn { white-space: nowrap; flex-shrink: 0; }
.rx-ai-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); }

.rx-review-panel { background: var(--surface); border: 1px solid var(--accent); border-radius: var(--radius-md); overflow: hidden; }
.rx-review-header { display: flex; justify-content: space-between; align-items: center; padding: 12px 16px; background: var(--accent-soft); border-bottom: 1px solid color-mix(in oklch, var(--accent) 18%, transparent); }
.rx-review-header h5 { font: 600 14px/1.3 var(--font-display); margin: 0; }
.rx-review-actions { display: flex; gap: 6px; }
.rx-review-item { display: flex; justify-content: space-between; align-items: center; gap: 12px; padding: 10px 16px; border-bottom: 1px solid var(--border); transition: background 0.15s; }
.rx-review-item:last-child { border-bottom: 0; }
.rx-review-item.accepted { background: var(--success-soft); }
.rx-review-item.rejected { background: var(--fg-soft); opacity: 0.6; }
.rx-review-main { flex: 1; min-width: 0; }
.rx-review-name { font: 600 13px/1.3 var(--font-body); }
.rx-review-spec { font-weight: 400; color: var(--muted); margin-left: 6px; }
.rx-review-meta { font: 400 12px/1.3 var(--font-body); color: var(--muted); margin-top: 3px; }
.rx-review-reason { font: 400 11px/1.4 var(--font-body); color: var(--accent); margin-top: 4px; padding: 4px 8px; background: var(--accent-soft); border-radius: 4px; }
.rx-review-btns { display: flex; gap: 6px; align-items: center; flex-shrink: 0; }
.rx-status { font: 500 11px/1 var(--font-mono); padding: 3px 8px; border-radius: 999px; }
.rx-status.accepted { background: var(--success-soft); color: var(--success); }
.rx-status.rejected { background: var(--fg-soft); color: var(--muted); }

.drug-entry { background: var(--bg); border: 1px solid var(--border); border-radius: 8px; padding: 12px; position: relative; }
.drug-remove { position: absolute; top: 6px; right: 6px; width: 22px; height: 22px; border: 0; background: transparent; cursor: pointer; color: var(--muted); border-radius: 50%; font-size: 16px; }
.drug-remove:hover { background: var(--danger-soft); color: var(--danger); }

.verdict { display: flex; gap: 12px; padding: 14px 16px; border-radius: var(--radius-md); margin-bottom: 12px; align-items: flex-start; }
.verdict-mid { background: var(--warning-soft); }
.verdict-icon { font-size: 22px; }
.verdict strong { font: 600 14px/1.3 var(--font-body); display: block; }
.verdict p { font: 400 12px/1.5 var(--font-body); margin: 4px 0 0; }

.interaction-list { list-style: none; padding: 0; margin: 0; }
.interaction-list li { padding: 8px 0; border-bottom: 1px solid var(--border); }
.interaction-list li:last-child { border-bottom: 0; }
.interaction-tags { display: flex; gap: 4px; flex-wrap: wrap; margin-top: 4px; }
.interaction-tag { padding: 2px 8px; border-radius: 999px; font: 500 11px/1.2 var(--font-body); }
.intx-mid { background: var(--warning-soft); color: var(--warning); }
.intx-high { background: var(--danger-soft); color: var(--danger); }

.confirm-summary { display: flex; flex-direction: column; gap: 0; }
.confirm-summary .info-row { padding: 8px 0; border-bottom: 1px solid var(--border); }
.confirm-summary .info-row:last-child { border-bottom: 0; }

/* ═══ AI Modal（保留 Mock 节奏的最小弹窗） ═══ */
.ai-modal-mask { position: fixed; inset: 0; background: rgba(0,0,0,0.4); display: grid; place-items: center; z-index: 1000; }
.ai-modal { background: var(--surface); border-radius: var(--radius-lg); padding: 32px 40px; text-align: center; min-width: 280px; }
.ai-modal-title { font: 600 14px/1.4 var(--font-body); margin: 16px 0 4px; }
.ai-modal-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); margin: 0; }

.state-box { display: flex; flex-direction: column; align-items: center; justify-content: center; padding: 40px 20px; gap: 8px; text-align: center; }
.state-box h3 { font: 600 14px/1.3 var(--font-body); margin: 0; }
.state-box p { font: 400 12px/1.4 var(--font-body); color: var(--muted); margin: 0; }

.visually-hidden { position: absolute; width: 1px; height: 1px; padding: 0; margin: -1px; overflow: hidden; clip: rect(0,0,0,0); border: 0; }

/* 接诊 Tab — 聊天 + AI 抽屉 */
.consultation-tab { padding: 0; }
.consultation-grid { display: grid; grid-template-columns: 1.4fr 1fr; gap: 12px; min-height: 480px; }
.consultation-chat { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); padding: 16px 18px; }
.consultation-context { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); padding: 14px 18px; }
.consultation-context h5 { font: 600 13px/1 var(--font-body); margin: 0 0 10px; padding-bottom: 8px; border-bottom: 1px solid var(--border); }
.consulting-grid { display: grid; grid-template-columns: 1.4fr 1fr; gap: 12px; min-height: 480px; }
.consulting-chat { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); padding: 16px 18px; }
.consulting-context { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); padding: 14px 18px; }
.consulting-context h5 { font: 600 13px/1 var(--font-body); margin: 0 0 10px; padding-bottom: 8px; border-bottom: 1px solid var(--border); }
.record-list { list-style: none; padding: 0; margin: 0; }
.record-item { padding: 8px 0; border-bottom: 1px solid var(--border); }
.record-item:last-child { border-bottom: 0; }
.record-date { font: 400 11px/1 var(--font-mono); color: var(--muted); }
.record-diagnosis { font: 500 12px/1.4 var(--font-body); margin-top: 3px; }
.empty-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); padding: 12px 0; text-align: center; }

/* Toast */
.toast { position: fixed; top: 80px; right: 24px; z-index: 2000; padding: 10px 16px; background: var(--surface); border: 1px solid var(--border); border-radius: 8px; font: 500 13px/1.4 var(--font-body); box-shadow: 0 4px 16px rgba(0,0,0,0.1); opacity: 0; transform: translateY(-8px); transition: opacity 0.2s, transform 0.2s; pointer-events: none; }
.toast.show { opacity: 1; transform: translateY(0); }
.toast.success { border-left: 3px solid var(--success); }
.toast.info { border-left: 3px solid var(--info); }
.toast.warning { border-left: 3px solid var(--warning); }
.toast.danger { border-left: 3px solid var(--danger); }
</style>
