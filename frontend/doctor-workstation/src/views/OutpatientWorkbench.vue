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
      <!-- 快捷键提示 -->
      <div v-if="currentPatient" class="kb-hint">
        <kbd>⌘</kbd><kbd>K</kbd> 命令面板 · <kbd>⌘</kbd><kbd>1-4</kbd> 跳段 · <kbd>Esc</kbd> 关闭
      </div>
      <div v-if="!currentPatient" class="state-box state-empty">
        <svg viewBox="0 0 24 24" width="40" height="40" fill="none" stroke="var(--muted)" stroke-width="1.4"><rect x="3" y="3" width="18" height="18" rx="2"/><path d="M3 9h18"/><path d="M9 21V9"/></svg>
        <h3>从左侧选择患者</h3>
        <p>查看候诊队列并选择患者开始接诊</p>
      </div>

      <template v-else>
        <!-- 患者概览（始终可见） -->
        <header class="patient-overview">
          <div class="overview-main">
            <div class="overview-avatar" aria-hidden="true">{{ currentPatient.name[0] }}</div>
            <div class="overview-info">
              <h2>
                {{ currentPatient.name }}
                <span v-if="currentPatient.risk === 'high'" class="badge badge-danger">高风险</span>
                <span v-else-if="currentPatient.risk === 'mid'" class="badge badge-warning">中风险</span>
                <span v-else class="badge badge-success">低风险</span>
              </h2>
              <div class="overview-meta">
                {{ currentPatient.gender }} · {{ currentPatient.age }} 岁 · 排队号 {{ currentPatient.queNo }} 号
              </div>
              <div v-if="currentPatient.allergy" class="overview-allergy">
                过敏：<strong>{{ currentPatient.allergy }}</strong>
              </div>
            </div>
          </div>
          <div class="overview-actions">
            <span v-if="currentPatient && getByPatient(currentPatient.id).length > 0" class="overview-record-badge" :title="'该患者有 ' + getByPatient(currentPatient.id).length + ' 条病历'">
              <svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="12" height="12" aria-hidden="true"><path d="M4 2h6l2 2v10a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V3a1 1 0 0 1 1-1z"/><path d="M6 7h4M6 10h4M6 13h2"/></svg>
              最近病历 {{ getByPatient(currentPatient.id).length }} 条
            </span>
            <button class="btn btn-secondary" @click="goLink('/outpatient-confirm?patientId=' + currentPatient.id)">门诊确认</button>
            <button class="btn btn-primary" @click="goLink('/prescription?patientId=' + currentPatient.id)">开具处方</button>
          </div>
        </header>

        <!-- AI 风险提醒（仅高风险显示）— 强色条带，最优先视觉权重 -->
        <div v-if="aiRiskAlert" class="ai-alert" role="alert">
          <span class="ai-alert-label">AI 风险</span>
          <span class="ai-alert-text">{{ aiRiskAlert }}</span>
        </div>

        <!-- 主诉 + 分诊 + 结果 三段式 -->
        <div class="work-grid">
          <div class="info-card">
            <h4>主诉</h4>
            <p class="chief-complaint">{{ currentPatient.complaint }}</p>
            <p class="chief-detail">{{ currentPatient.complaintDetail || '患者主诉详细描述（Mock 数据）。' }}</p>
          </div>
          <div class="info-card">
            <h4>AI 分诊</h4>
            <div class="info-row"><span>分诊科室</span><span>神经内科</span></div>
            <div class="info-row"><span>推荐医生</span><span>张明远 主任医师</span></div>
            <div class="info-row"><span>分诊依据</span><span class="muted">突发性剧烈头痛 + 呕吐 + 高龄</span></div>
          </div>
        </div>

        <div class="info-card results-card">
          <h4>检查 / 检验结果 <span class="muted">({{ patientOrders.length }} 项)</span></h4>
          <div v-if="patientOrders.length === 0" class="empty-hint">本次就诊尚无检查/检验</div>
          <ul v-else class="order-list">
            <li v-for="o in patientOrders" :key="o.id" class="order-row">
              <span class="badge" :class="o.type === 'lab' ? 'badge-info' : 'badge-accent'">{{ o.type === 'lab' ? '检验' : '检查' }}</span>
              <strong>{{ o.category }}</strong>
              <span class="status-tag" :class="o.status === 'completed' ? 'done' : 'wait'">{{ o.status === 'completed' ? '已完成' : '待结果' }}</span>
              <div v-if="o.status === 'completed' && o.result" class="order-result">{{ o.result }}</div>
            </li>
          </ul>
        </div>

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
          <!-- 接诊 — 问诊+开单+处方+AI 审核 分段流 -->
          <div v-if="activeTab === 'consulting'" class="consulting-tab">
            <!-- 1. 问诊对话 + AI 风险提醒 -->
            <section class="consulting-section">
              <h4>1. 问诊对话</h4>
              <div class="consulting-grid">
                <div class="consulting-chat">
                  <ChatPanel
                    :patient-id="currentPatient?.id"
                    :patient-name="currentPatient?.name"
                    :messages="localMessages"
                    :loading="generating"
                    @send-message="onSendMessage"
                    @generate="onGenerate"
                  />
                </div>
                <div class="consulting-context">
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
            </section>

            <!-- 2. 开单 -->
            <section class="consulting-section">
              <h4>2. 开单</h4>
              <p class="section-desc">影像、功能、内镜、专科操作</p>
              <div class="quick-tools">
                <button
                  v-for="tpl in quickOrderTemplates"
                  :key="tpl.id"
                  type="button"
                  class="tpl-btn"
                  :title="tpl.note"
                  @click="applyTemplate(tpl)"
                >
                  <span class="tpl-icon">{{ tpl.icon }}</span>
                  <span class="tpl-label">{{ tpl.label }}</span>
                </button>
                <button
                  v-if="hasPreviousOrders"
                  type="button"
                  class="tpl-btn copy-last"
                  title="复制该患者上次的开单"
                  @click="copyLastOrders"
                >
                  <span class="tpl-icon">↻</span>
                  <span class="tpl-label">复用上次开单</span>
                </button>
              </div>
              <div v-for="(group, gKey) in examGroups" :key="gKey" class="order-group">
                <h5>{{ group.label }} <span class="muted">{{ group.items.length }} 项</span></h5>
                <div class="order-grid">
                  <label v-for="item in group.items" :key="item.id" class="order-checkbox">
                    <input type="checkbox" :value="item.id" v-model="selectedOrders" />
                    <span>{{ item.name }}</span>
                  </label>
                </div>
              </div>
              <div class="form-row">
                <label>检查目的</label>
                <input v-model="orderNotes" type="text" placeholder="如：急诊头颅 CT 排除脑出血" />
              </div>
              <div class="tab-actions">
                <button class="btn btn-secondary" @click="selectedOrders = []">清空</button>
                <button class="btn btn-primary" :disabled="selectedOrders.length === 0" @click="submitOrders">
                  确认开单 ({{ selectedOrders.length }})
                </button>
              </div>
            </section>

            <!-- 3. 处方 -->
            <section class="consulting-section">
              <h4>3. 处方</h4>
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
                      <option>每 12 小时</option>
                      <option>每 8 小时</option>
                      <option>每 6 小时</option>
                      <option>每 4 小时</option>
                      <option>餐前 30 分钟</option>
                      <option>餐后 30 分钟</option>
                      <option>睡前 1 次</option>
                    </select>
                  </div>
                  <div>
                    <label class="required">用法</label>
                    <select v-model="drug.route">
                      <option>口服</option>
                      <option>含服</option>
                      <option>静脉滴注</option>
                      <option>静脉注射</option>
                      <option>肌肉注射</option>
                      <option>皮下注射</option>
                      <option>皮内注射</option>
                      <option>雾化吸入</option>
                      <option>肛塞</option>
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
                  {{ submittingRx ? '提交中…' : '提交并触发 AI 审核' }}
                </button>
              </div>
            </section>

            <!-- 4. AI 审核 -->
            <section class="consulting-section">
              <h4>4. AI 审核</h4>
              <div v-if="!reviewVerdict" class="empty-hint">尚未触发 AI 审核 — 提交处方后这里显示结果</div>
              <div v-else>
                <div class="verdict" :class="'verdict-' + reviewVerdict.level">
                  <div class="verdict-icon">{{ reviewVerdict.icon }}</div>
                  <div>
                    <strong>{{ reviewVerdict.title }}</strong>
                    <p>{{ reviewVerdict.desc }}</p>
                  </div>
                </div>
                <h5>药物交互分析</h5>
                <ul class="interaction-list">
                  <li v-for="(drug, i) in reviewDrugs" :key="i">
                    <strong>{{ drug.name }}</strong>
                    <div v-if="drug.interactions.length === 0" class="muted">无已知相互作用</div>
                    <div v-else class="interaction-tags">
                      <span v-for="(intx, j) in drug.interactions" :key="j" class="interaction-tag" :class="'intx-' + intx.level">{{ intx.text }}</span>
                    </div>
                  </li>
                </ul>
                <div class="tab-actions">
                  <button class="btn btn-secondary" @click="confirmReview">返回修改处方</button>
                  <button class="btn btn-primary" @click="confirmReview">确认处方</button>
                </div>
              </div>
            </section>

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

    <!-- 命令面板 Cmd+K -->
    <Teleport to="body">
      <div v-if="commandPaletteOpen" class="cmd-palette-mask" @click.self="commandPaletteOpen = false">
        <div class="cmd-palette" role="dialog" aria-modal="true" aria-label="命令面板">
          <input
            v-model="cmdQuery"
            type="text"
            class="cmd-input"
            placeholder="输入命令 (AI 生成 / 开单 / 保存 / 切换 Tab)..."
            @keydown.enter="runCommand"
            @keydown.down.prevent="cmdIndex = (cmdIndex + 1) % filteredCommands.length"
            @keydown.up.prevent="cmdIndex = (cmdIndex - 1 + filteredCommands.length) % filteredCommands.length"
            ref="cmdInput"
            autofocus
          />
          <ul class="cmd-list">
            <li
              v-for="(cmd, i) in filteredCommands"
              :key="cmd.id"
              class="cmd-item"
              :class="{ active: i === cmdIndex }"
              @click="runCmdById(cmd.id)"
              @mouseover="cmdIndex = i"
            >
              <span class="cmd-shortcut" v-if="cmd.shortcut">{{ cmd.shortcut }}</span>
              <span v-else class="cmd-shortcut"></span>
              <span class="cmd-label">{{ cmd.label }}</span>
              <span class="cmd-desc">{{ cmd.desc }}</span>
            </li>
            <li v-if="filteredCommands.length === 0" class="cmd-empty">无匹配命令</li>
          </ul>
        </div>
      </div>
    </Teleport>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted, nextTick, watch } from 'vue'
import { useRouter } from 'vue-router'
import { mockPatients, mockOrders, EXAM_CATEGORIES, getConversationByPatient } from '@/data/mockData'
import { useAiRecord } from '@/composables/useAiRecord'
import { useMedicalRecord } from '@/composables/useMedicalRecord'
import ChatPanel from '@/components/consultation/ChatPanel.vue'
import AiRecordDrawer from '@/components/consultation/AiRecordDrawer.vue'

const router = useRouter()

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
  activeTab.value = 'consulting'
}

// ═══ 工作区 Tab ═══
const activeTab = ref('consultation')
const tabs = [
  { id: 'consulting', label: '接诊' },
  { id: 'confirm', label: '完成就诊' },
]

// 问诊聊天 + AI 生成 + 抽屉
const { generating, draft, generate: runGenerate, reset: resetAi } = useAiRecord()
const { create: createRecord, getByPatient } = useMedicalRecord()

const localMessages = ref([])
const drawerOpen = ref(false)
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
}, { immediate: true })

// 开单
const examGroups = computed(() => ({
  imaging: { label: '一、影像类检查', items: EXAM_CATEGORIES.imaging },
  functional: { label: '二、功能检查', items: EXAM_CATEGORIES.functional },
  endoscopy: { label: '三、内镜微创', items: EXAM_CATEGORIES.endoscopy },
  procedure: { label: '四、专科操作', items: EXAM_CATEGORIES.procedure },
}))
const selectedOrders = ref([])
const orderNotes = ref('')
function submitOrders() {
  selectedOrders.value = []
  orderNotes.value = ''
  // 滚动到下一段（处方）让用户看到自己提交的开单
  nextTick(() => {
    const sections = document.querySelectorAll('.consulting-section')
    sections[2]?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  })
}

// 处方
const drugs = ref([{ name: '甘露醇注射液', spec: '250ml:50g', dosage: '250ml', frequency: '每日 2 次', route: '静脉滴注' }])
const submittingRx = ref(false)
const showAiModal = ref(false)
const reviewVerdict = ref(null)
const reviewDrugs = ref([])

function addDrug() {
  drugs.value.push({ name: '', spec: '', dosage: '', frequency: '每日 1 次', route: '口服' })
}
function removeDrug(idx) {
  if (drugs.value.length > 1) drugs.value.splice(idx, 1)
}
function savePrescriptionDraft() { /* mock */ }
function submitPrescription() {
  submittingRx.value = true
  showAiModal.value = true
  setTimeout(() => {
    showAiModal.value = false
    submittingRx.value = false
    reviewVerdict.value = {
      level: 'mid',
      icon: '⚠',
      title: '审核通过，有注意事项',
      desc: '处方整体合理。AI 提示关注药物相互作用与肾功能监测。',
    }
    reviewDrugs.value = drugs.value.map(d => ({
      name: d.name || '未命名',
      interactions: d.name?.includes('甘露醇') ? [{ text: '与利尿剂联用增加肾损伤风险', level: 'mid' }] : [],
    }))
    // 滚动到 AI 审核段
    nextTick(() => {
      const sections = document.querySelectorAll('.consulting-section')
      sections[3]?.scrollIntoView({ behavior: 'smooth', block: 'start' })
    })
  }, 1800)
}

function confirmReview() {
  activeTab.value = 'confirm'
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
  setTimeout(() => { loading.value = false }, 400)
})

// ═══ 键盘快捷键 (Power User) ═══
const commandPaletteOpen = ref(false)

function handleKeydown(e) {
  // Cmd+K / Ctrl+K → 打开命令面板
  if ((e.metaKey || e.ctrlKey) && e.key === 'k') {
    e.preventDefault()
    commandPaletteOpen.value = true
    return
  }
  // Cmd+1-4 / Ctrl+1-4 → 跳到接诊 Tab 的 4 段 (仅当 currentPatient 已选)
  if ((e.metaKey || e.ctrlKey) && currentPatient.value && activeTab.value === 'consulting' && ['1','2','3','4'].includes(e.key)) {
    e.preventDefault()
    const sections = document.querySelectorAll('.consulting-section')
    const idx = parseInt(e.key) - 1
    if (sections[idx]) {
      sections[idx].scrollIntoView({ behavior: 'smooth', block: 'start' })
    }
  }
  // Esc → 关闭命令面板或抽屉
  if (e.key === 'Escape') {
    if (commandPaletteOpen.value) {
      commandPaletteOpen.value = false
    } else if (drawerOpen.value) {
      onDrawerClose()
    }
  }
}

onMounted(() => {
  document.addEventListener('keydown', handleKeydown)
})

onUnmounted(() => {
  document.removeEventListener('keydown', handleKeydown)
})

// ═══ 快速开单模板 ═══
const quickOrderTemplates = [
  {
    id: 'headache-ct',
    label: '头痛急诊',
    icon: '🧠',
    orders: ['ct-head', 'cbc', 'bmp', 'coag'],
    note: '急诊头颅 CT 排查出血',
  },
  {
    id: 'fever-infection',
    label: '发热感染',
    icon: '🌡️',
    orders: ['cbc', 'crp', 'pct', 'bmp'],
    note: '血常规 + 感染指标',
  },
  {
    id: 'chest-pain',
    label: '胸痛初筛',
    icon: '❤️',
    orders: ['ecg', 'cxr', 'echo-cardiac', 'cbc', 'bmp'],
    note: '心电图 + 胸片 + 心脏彩超',
  },
  {
    id: 'neuro-check',
    label: '神经查体',
    icon: '⚡',
    orders: ['ct-head', 'mri-brain', 'eeg', 'ecg'],
    note: '头颅 CT + MRI + 脑电图',
  },
]

function applyTemplate(tpl) {
  selectedOrders.value = [...tpl.orders]
  orderNotes.value = tpl.note
  showToast(`已套用模板: ${tpl.label}`, 'info')
  // 滚动到开单段
  nextTick(() => {
    document.querySelectorAll('.consulting-section')[1]?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  })
}

// ═══ 复用上次开单 ═══
const hasPreviousOrders = computed(() => {
  if (!currentPatient.value) return false
  return mockOrders.some(o => o.patientId === currentPatient.value.id)
})

function copyLastOrders() {
  if (!hasPreviousOrders.value) return
  // 从历史工单中找 category 匹配的 exam id
  const previous = mockOrders.filter(o => o.patientId === currentPatient.value.id)
  const ids = []
  previous.forEach(o => {
    // 遍历 EXAM_CATEGORIES 找到名字匹配
    const all = [...EXAM_CATEGORIES.imaging, ...EXAM_CATEGORIES.functional, ...EXAM_CATEGORIES.endoscopy, ...EXAM_CATEGORIES.procedure]
    const match = all.find(it => it.name === o.category)
    if (match) ids.push(match.id)
  })
  if (ids.length === 0) {
    showToast('未找到可复用的检查项', 'warning')
    return
  }
  selectedOrders.value = ids
  orderNotes.value = `复用 ${currentPatient.value.name} 上次开单`
  showToast(`已复用 ${ids.length} 项上次开单`, 'success')
}

// ═══ 命令面板 (Cmd+K) ═══
const cmdQuery = ref('')
const cmdIndex = ref(0)
const cmdInput = ref(null)

function scrollToSection(idx) {
  nextTick(() => {
    document.querySelectorAll('.consulting-section')[idx]?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  })
}

const commandList = computed(() => {
  const cmds = [
    { id: 'go-1', label: '跳到问诊对话', desc: '接诊 Tab 第 1 段', shortcut: '⌘1', action: () => scrollToSection(0) },
    { id: 'go-2', label: '跳到开单', desc: '接诊 Tab 第 2 段', shortcut: '⌘2', action: () => scrollToSection(1) },
    { id: 'go-3', label: '跳到处方', desc: '接诊 Tab 第 3 段', shortcut: '⌘3', action: () => scrollToSection(2) },
    { id: 'go-4', label: '跳到 AI 审核', desc: '接诊 Tab 第 4 段', shortcut: '⌘4', action: () => scrollToSection(3) },
  ]
  if (currentPatient.value) {
    cmds.push(
      { id: 'ai-generate', label: 'AI 生成病历', desc: '从当前对话生成结构化病历', action: onGenerate },
      { id: 'complete-visit', label: '完成就诊', desc: '切到完成就诊 Tab', action: () => { activeTab.value = 'confirm' } },
    )
    if (hasPreviousOrders.value) {
      cmds.push({ id: 'copy-last', label: '复用上次开单', desc: '从上次就诊复制开单', action: copyLastOrders })
    }
  }
  return cmds
})

const filteredCommands = computed(() => {
  if (!cmdQuery.value) return commandList.value
  const q = cmdQuery.value.toLowerCase()
  return commandList.value.filter(c => c.label.toLowerCase().includes(q) || c.desc.toLowerCase().includes(q))
})

function runCmdById(id) {
  const cmd = commandList.value.find(c => c.id === id)
  if (cmd) {
    cmd.action()
    commandPaletteOpen.value = false
    cmdQuery.value = ''
  }
}

function runCommand() {
  if (filteredCommands.value[cmdIndex.value]) {
    runCmdById(filteredCommands.value[cmdIndex.value].id)
  }
}

// 打开面板时自动 focus
watch(commandPaletteOpen, (open) => {
  if (open) {
    cmdIndex.value = 0
    cmdQuery.value = ''
    nextTick(() => cmdInput.value?.focus())
  }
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

.patient-overview { display: flex; justify-content: space-between; align-items: flex-start; gap: 20px; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); padding: 20px; margin-bottom: 14px; }
.overview-main { display: flex; gap: 16px; flex: 1; min-width: 0; }
.overview-avatar { width: 56px; height: 56px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 700 20px/1 var(--font-display); flex-shrink: 0; }
.overview-info h2 { font: 600 18px/1.3 var(--font-display); display: flex; align-items: center; gap: 8px; margin: 0; }
.overview-meta { font: 400 12px/1.5 var(--font-body); color: var(--muted); margin-top: 4px; }
.overview-allergy { font: 400 12px/1.5 var(--font-body); margin-top: 4px; color: var(--danger); }
.overview-actions { display: flex; gap: 8px; align-items: center; flex-shrink: 0; }
.overview-record-badge { display: inline-flex; align-items: center; gap: 4px; padding: 4px 10px; font: 500 11px/1.3 var(--font-body); color: var(--accent); background: var(--accent-soft); border-radius: 999px; }

.ai-alert { display: flex; align-items: center; gap: 12px; padding: 10px 14px 10px 16px; background: var(--danger-soft); border: none; border-left: 4px solid var(--danger); border-radius: 0 var(--radius-md) var(--radius-md) 0; margin-bottom: 14px; }
.ai-alert-label { font: 600 11px/1 var(--font-mono); color: var(--danger); letter-spacing: 0.04em; flex-shrink: 0; padding: 2px 8px; background: var(--surface); border: 1px solid color-mix(in oklch, var(--danger) 25%, transparent); border-radius: 999px; }
.ai-alert-text { font: 500 13px/1.5 var(--font-body); color: var(--fg); }

.work-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; margin-bottom: 14px; }
.info-card { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); padding: 14px 18px; }
.info-card h4 { font: 600 13px/1 var(--font-body); color: var(--fg); margin: 0 0 8px; }
.info-row { display: flex; justify-content: space-between; padding: 4px 0; font: 400 12px/1.4 var(--font-body); }
.info-row > span:first-child { color: var(--muted); }
.info-row > span:last-child { color: var(--fg); }
.chief-complaint { font: 500 14px/1.4 var(--font-body); margin: 0 0 4px; }
.chief-detail { font: 400 12px/1.5 var(--font-body); color: var(--muted); margin: 0; }
.muted { color: var(--muted); }

.results-card { margin-bottom: 14px; }
.order-list { list-style: none; padding: 0; margin: 8px 0 0; }
.order-row { display: flex; align-items: center; gap: 8px; padding: 6px 0; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.order-row:last-child { border-bottom: 0; }
.order-row strong { font: 500 13px/1 var(--font-body); flex: 1; }
.order-row .status-tag { margin-left: auto; }
.order-result { width: 100%; font: 400 12px/1.4 var(--font-body); color: var(--muted); background: var(--bg); padding: 6px 10px; border-radius: 6px; margin-top: 4px; }
.empty-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); padding: 12px 0; text-align: center; }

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

.order-group h5 { font: 500 12px/1 var(--font-body); margin: 0 0 6px; padding-bottom: 4px; border-bottom: 1px solid var(--border); }
.order-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(180px, 1fr)); gap: 6px; margin-bottom: 6px; }
.order-checkbox { display: flex; align-items: center; gap: 6px; padding: 5px 8px; border: 1px solid var(--border); border-radius: 6px; font: 400 12px/1.3 var(--font-body); cursor: pointer; }
.order-checkbox:has(input:checked) { background: var(--accent-soft); border-color: var(--accent); }
.order-checkbox input { margin: 0; }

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

/* 接诊 Tab — 分段流 */
.consulting-tab { display: flex; flex-direction: column; gap: 28px; }
.consulting-section { display: flex; flex-direction: column; gap: 12px; }
.consulting-section h4 { font: 600 15px/1.3 var(--font-display); color: var(--fg); margin: 0 0 4px; padding-bottom: 8px; border-bottom: 1px solid var(--border); letter-spacing: -0.01em; }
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

/* 快速开单模板 */
.quick-tools { display: flex; flex-wrap: wrap; gap: 6px; margin-bottom: 12px; }
.tpl-btn { display: inline-flex; align-items: center; gap: 4px; padding: 6px 10px; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-sm); font: 500 11px/1 var(--font-body); color: var(--fg); cursor: pointer; transition: border-color 0.15s, background 0.15s; }
.tpl-btn:hover { border-color: var(--accent); background: var(--accent-soft); }
.tpl-icon { font-size: 13px; line-height: 1; }
.copy-last { border-color: color-mix(in oklch, var(--accent) 30%, var(--border)); color: var(--accent); }

/* 命令面板 Cmd+K */
.cmd-palette-mask { position: fixed; inset: 0; background: rgba(0,0,0,0.5); z-index: 1500; display: flex; justify-content: center; padding-top: 12vh; }
.cmd-palette { width: 560px; max-width: 90vw; background: var(--surface); border-radius: var(--radius-md); box-shadow: var(--shadow-lg); overflow: hidden; }
.cmd-input { width: 100%; padding: 16px 20px; border: 0; border-bottom: 1px solid var(--border); font: 500 14px/1.4 var(--font-body); color: var(--fg); background: transparent; outline: none; }
.cmd-list { list-style: none; margin: 0; padding: 6px 0; max-height: 50vh; overflow-y: auto; }
.cmd-item { display: grid; grid-template-columns: 60px 1fr; gap: 8px; align-items: center; padding: 10px 20px; cursor: pointer; }
.cmd-item.active { background: var(--accent-soft); }
.cmd-shortcut { font: 500 11px/1 var(--font-mono); color: var(--accent); padding: 2px 6px; background: var(--surface); border: 1px solid var(--border); border-radius: 4px; text-align: center; }
.cmd-label { font: 500 13px/1.3 var(--font-body); }
.cmd-desc { grid-column: 2; font: 400 11px/1.3 var(--font-body); color: var(--muted); }
.cmd-empty { padding: 20px; text-align: center; color: var(--muted); font: 400 12px/1.4 var(--font-body); }

/* 快捷键提示 */
.kb-hint { padding: 6px 16px; font: 400 11px/1.4 var(--font-mono); color: var(--muted); display: flex; align-items: center; gap: 6px; }
.kb-hint kbd { display: inline-block; padding: 1px 5px; background: var(--surface); border: 1px solid var(--border); border-radius: 3px; font: 500 10px/1 var(--font-mono); color: var(--fg); }
</style>
