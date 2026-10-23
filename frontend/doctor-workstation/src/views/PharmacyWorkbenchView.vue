<template>
  <div class="pharmacy-workbench">
    <header class="workbench-header">
      <div>
        <div class="eyebrow">药房工作</div>
        <h2>药房统一工作台</h2>
        <p>按处方完成核药、批次追溯和发药退药。</p>
      </div>
      <div class="header-actions">
        <span class="sync-state" :class="{ error: state.error }">
          <span class="sync-dot"></span>
          {{ state.error ? '数据同步失败' : state.loading ? '同步中' : '服务端数据' }}
        </span>
        <button type="button" class="btn btn-secondary" :disabled="state.loading" @click="refreshAll">
          <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" aria-hidden="true"><path d="M16 6v4h-4M4 14v-4h4M5.2 7.6A6 6 0 0 1 16 10M4 10a6 6 0 0 0 10.8 2.4"/></svg>
          刷新
        </button>
      </div>
    </header>

    <div class="summary-grid" aria-label="药房工作概览">
      <div class="summary-item"><span>待发药</span><strong>{{ pendingItems.length }}</strong><small>处方</small></div>
      <div class="summary-item"><span>待退药</span><strong>{{ returnItems.length }}</strong><small>处方</small></div>
      <div class="summary-item" :class="{ danger: lowStockCount > 0 }"><span>库存预警</span><strong>{{ lowStockCount }}</strong><small>种药品</small></div>
      <div class="summary-item"><span>最近流水</span><strong>{{ transactions.items.length }}</strong><small>最多 100 条</small></div>
    </div>

    <div class="workbench-tabs" role="tablist" aria-label="药房功能">
      <button type="button" role="tab" :aria-selected="activeView === 'queue'" :class="{ active: activeView === 'queue' }" @click="setView('queue')">处方队列</button>
      <button type="button" role="tab" :aria-selected="activeView === 'inventory'" :class="{ active: activeView === 'inventory' }" @click="setView('inventory')">库存与批次</button>
      <button type="button" role="tab" :aria-selected="activeView === 'transactions'" :class="{ active: activeView === 'transactions' }" @click="setView('transactions')">交易记录</button>
    </div>

    <div v-if="state.error" class="page-error" role="alert">
      <span>{{ state.error }}</span>
      <button type="button" class="btn btn-sm btn-secondary" @click="refreshAll">重试</button>
    </div>

    <section v-if="activeView === 'queue'" class="queue-workspace">
      <aside class="queue-panel section-card" aria-label="处方队列">
        <div class="panel-heading">
          <div>
            <h3>待处理处方</h3>
            <span>{{ queueTotal }} 项</span>
          </div>
          <button type="button" class="icon-button" title="刷新队列" aria-label="刷新队列" :disabled="state.loading" @click="refreshAll">
            <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" aria-hidden="true"><path d="M16 6v4h-4M4 14v-4h4M5.2 7.6A6 6 0 0 1 16 10M4 10a6 6 0 0 0 10.8 2.4"/></svg>
          </button>
        </div>
        <div class="queue-tabs" role="tablist">
          <button type="button" :class="{ active: queueMode === 'dispense' }" @click="queueMode = 'dispense'; selectedId = null">待发药 <b>{{ pendingItems.length }}</b></button>
          <button type="button" :class="{ active: queueMode === 'return' }" @click="queueMode = 'return'; selectedId = null">待退药 <b>{{ returnItems.length }}</b></button>
        </div>
        <div class="queue-search">
          <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" aria-hidden="true"><circle cx="8.5" cy="8.5" r="5.5"/><path d="M13 13l4 4"/></svg>
          <input v-model="searchKeyword" type="search" placeholder="患者、门诊号或处方号" @keydown.enter="searchQueue" />
          <button v-if="searchKeyword" type="button" aria-label="清除搜索" @click="clearSearch">×</button>
        </div>

        <div v-if="state.loading && !queueItems.length" class="panel-state"><span class="spinner"></span><p>正在加载处方队列…</p></div>
        <div v-else-if="!queueItems.length" class="panel-state"><p>当前没有{{ queueMode === 'dispense' ? '待发药' : '待退药' }}处方</p><small>新的处方进入药房后会显示在这里。</small></div>
        <div v-else class="queue-list">
          <button v-for="row in queueItems" :key="row.prescriptionId" type="button" class="queue-row" :class="{ selected: selectedId === row.prescriptionId }" @click="selectPrescription(row)">
            <span class="patient-avatar">{{ (row.patientName || '?')[0] }}</span>
            <span class="queue-row-main">
              <span class="queue-row-title"><strong>{{ row.patientName || '未知患者' }}</strong><span class="status-chip" :class="statusClass(row.status)">{{ statusLabel(row.status) }}</span></span>
              <span class="queue-row-meta">{{ row.outpatientNo || '无门诊号' }} · {{ row.prescriptionNo }}</span>
              <span class="queue-row-meta">{{ row.items?.length || 0 }} 种药品 · {{ row.doctorName || '开单医生未记录' }}</span>
            </span>
            <span v-if="hasStockIssue(row)" class="stock-warning" title="存在库存不足项目" aria-label="存在库存不足项目">!</span>
          </button>
        </div>
      </aside>

      <main class="prescription-panel section-card" aria-live="polite">
        <div v-if="!selectedPrescription" class="empty-detail">
          <div class="empty-icon" aria-hidden="true">+</div>
          <h3>选择一张处方开始处理</h3>
          <p>左侧队列显示服务端实时处方，选中后可核对药品和批次。</p>
        </div>
        <template v-else>
          <div class="prescription-heading">
            <div>
              <div class="heading-overline">{{ queueMode === 'dispense' ? '发药核对' : '退药核对' }} · {{ selectedPrescription.prescriptionNo }}</div>
              <h3>{{ selectedPrescription.patientName }} <span class="heading-muted">{{ selectedPrescription.outpatientNo }}</span></h3>
              <p>{{ selectedPrescription.departmentName || '未记录科室' }} · {{ selectedPrescription.doctorName || '未记录开单医生' }} · {{ formatDateTime(selectedPrescription.createdAt) }}</p>
            </div>
            <span class="status-chip large" :class="statusClass(selectedPrescription.status)">{{ statusLabel(selectedPrescription.status) }}</span>
          </div>

          <div class="context-strip">
            <div><span>临床诊断</span><strong>{{ selectedPrescription.diagnosis || '未记录' }}</strong></div>
            <div><span>患者编号</span><strong>{{ selectedPrescription.patientId || '—' }}</strong></div>
            <div><span>药品数量</span><strong>{{ selectedPrescription.items?.length || 0 }} 种</strong></div>
          </div>

          <div class="medication-section">
            <div class="section-heading"><div><h4>药品明细</h4><span>默认按有效期优先分配，可展开调整批次</span></div><span class="section-count">{{ selectedPrescription.items?.length || 0 }} 项</span></div>
            <div class="medication-list">
              <article v-for="item in selectedPrescription.items" :key="item.itemId" class="medication-row" :class="{ blocked: item.stockEnough === false }">
                <div class="medication-main">
                  <div><strong>{{ item.drugName }}</strong><span>{{ item.specification }}</span></div>
                  <div class="medication-dose">{{ item.dosage || '—' }} · {{ item.frequency || '—' }} · {{ item.usageMethod || '—' }}</div>
                  <div v-if="item.notes" class="medication-note">备注：{{ item.notes }}</div>
                </div>
                <div class="medication-stock"><strong>×{{ item.quantity }}</strong><span :class="item.stockEnough === false ? 'danger-text' : 'success-text'">{{ item.stockEnough === false ? '库存不足' : `库存 ${item.stockQuantity ?? '—'}` }}</span></div>
                <button type="button" class="expand-button" :aria-expanded="expandedItemId === item.itemId" @click="toggleBatches(item)">{{ expandedItemId === item.itemId ? '收起批次' : '查看批次' }} <span aria-hidden="true">{{ expandedItemId === item.itemId ? '⌃' : '⌄' }}</span></button>
                <div v-if="expandedItemId === item.itemId" class="batch-panel">
                  <div v-if="batchLoading[item.itemId]" class="batch-state">正在加载批次…</div>
                  <div v-else-if="!batchesFor(item).length" class="batch-state">没有找到可匹配的批次记录。</div>
                  <template v-else>
                    <div class="batch-help">系统默认自动分配。填写数量后将使用手工分配，数量必须等于 {{ item.quantity }}。</div>
                    <div class="batch-table-wrap">
                      <table class="batch-table">
                        <thead><tr><th>批号</th><th>效期</th><th>可用 / 锁定</th><th>库位</th><th>手工数量</th></tr></thead>
                        <tbody><tr v-for="batch in batchesFor(item)" :key="batch.batchId" :class="{ expired: batch.expireStatus === 'EXPIRED' || !batch.enabled }">
                          <td><strong>{{ batch.batchNo }}</strong><small>{{ batch.manufacturer || '厂家未记录' }}</small></td>
                          <td :class="expireClass(batch)">{{ batch.expireDate || '—' }}<small>{{ expireLabel(batch) }}</small></td>
                          <td>{{ availableBatchQuantity(batch) }} / {{ batch.lockedMinUnitQuantity || 0 }}</td>
                          <td>{{ batch.location || '未设置' }}</td>
                          <td><input v-model.number="manualAllocations[allocationKey(item, batch)]" type="number" min="0" :max="availableBatchQuantity(batch)" :disabled="batch.expireStatus === 'EXPIRED' || !batch.enabled" :placeholder="String(autoAllocationFor(item, batch))" :aria-label="`${batch.batchNo} 手工数量`" @input="markManual(item)" /></td>
                        </tr></tbody>
                      </table>
                    </div>
                    <p v-if="allocationError(item)" class="inline-error">{{ allocationError(item) }}</p>
                  </template>
                </div>
              </article>
            </div>
          </div>

          <div v-if="queueMode === 'dispense'" class="review-section">
            <div class="section-heading">
              <div>
                <h4>AI 处方复核</h4>
                <span>复用门诊审核，并叠加药房库存与批次实时校验</span>
              </div>
              <span v-if="review.item" class="status-chip large" :class="reviewStatusClass(review.item.status)">{{ reviewStatusLabel(review.item.status) }}</span>
            </div>
            <div v-if="review.loading" class="review-state"><span class="spinner"></span><p>正在加载药房复核…</p></div>
            <div v-else-if="review.error" class="review-error" role="alert">
              <span>{{ review.error }}</span>
              <button type="button" class="btn btn-sm btn-secondary" @click="loadSelectedReview">重试</button>
            </div>
            <div v-else-if="review.item" class="review-card" :class="reviewStatusClass(review.item.status)">
              <div class="review-summary">
                <div>
                  <span>风险等级</span>
                  <strong :class="riskClass(review.item.riskLevel)">{{ review.item.riskLevel || '未标注' }}</strong>
                </div>
                <div>
                  <span>审核结论</span>
                  <strong>{{ review.item.reviewResult || '未记录结论' }}</strong>
                </div>
                <div>
                  <span>资料完整性</span>
                  <strong>{{ review.item.structuredDetailAvailable ? '结构化明细完整' : '历史摘要，资料不完整' }}</strong>
                </div>
              </div>

              <div class="review-tags">
                <span v-for="label in review.item.sourceLabels || []" :key="label">{{ label }}</span>
              </div>

              <p v-if="review.item.reviewSuggestion" class="review-suggestion">{{ review.item.reviewSuggestion }}</p>

              <div class="review-findings">
                <div v-if="review.item.interactions?.length" class="finding-group">
                  <h5>相互作用</h5>
                  <ul><li v-for="(item, index) in review.item.interactions" :key="`interaction-${index}`" :class="findingClass(item.level)">{{ item.text }}</li></ul>
                </div>
                <div v-if="review.item.allergyRisks?.length" class="finding-group">
                  <h5>过敏风险</h5>
                  <ul><li v-for="(item, index) in review.item.allergyRisks" :key="`allergy-${index}`" class="high">{{ [item.drugName, item.allergen, item.description].filter(Boolean).join(' · ') }}</li></ul>
                </div>
                <div v-if="review.item.ruleFindings?.length" class="finding-group">
                  <h5>库存与批次</h5>
                  <ul><li v-for="(item, index) in review.item.ruleFindings" :key="`rule-${index}`" :class="findingClass(item.level, item.hardBlocked)">{{ item.message }}</li></ul>
                </div>
                <div v-if="!review.item.interactions?.length && !review.item.allergyRisks?.length && !review.item.ruleFindings?.length" class="finding-empty">未发现需要药师确认的复核提示。</div>
              </div>

              <div v-if="review.item.hardBlocked" class="review-blocked">
                存在硬拦截项，需先处理库存或批次问题后才能发药。
              </div>
              <div v-else-if="review.item.requiresAcknowledgement" class="review-ack">
                <label class="ack-check"><input v-model="reviewAcknowledged" type="checkbox" /> 已阅读复核提示</label>
                <label class="ack-note">药师处理说明 <span>*</span><textarea v-model="reviewNote" rows="2" placeholder="请说明复核后的处理意见"></textarea></label>
              </div>
              <div v-else class="review-ready">复核状态正常，可继续发药。</div>
            </div>
          </div>

          <div v-if="queueMode === 'return'" class="return-reason">
            <label for="return-reason">退药原因 <span>*</span></label>
            <textarea id="return-reason" v-model="returnReason" rows="2" placeholder="请填写退药原因，便于追溯"></textarea>
          </div>
          <div class="operation-footer">
            <div><span class="audit-hint">操作人：{{ doctorName }} · 提交后写入药房交易记录</span><p v-if="actionError" class="inline-error">{{ actionError }}</p></div>
            <div class="operation-actions">
              <button type="button" class="btn btn-secondary" @click="selectedId = null">取消选择</button>
              <button type="button" class="btn" :class="queueMode === 'dispense' ? 'btn-primary' : 'btn-warning'" :disabled="!canSubmit || actionLoading" @click="submitCurrent">
                <span v-if="actionLoading" class="spinner spinner-sm"></span>
                {{ actionLoading ? '提交中…' : queueMode === 'dispense' ? '确认发药' : '确认退药' }}
              </button>
            </div>
          </div>
        </template>
      </main>
    </section>

    <section v-else-if="activeView === 'inventory'" class="section-card inventory-view">
      <div class="view-toolbar"><div><h3>库存与批次</h3><p>按批次管理库存、效期和库位，库存调整会写入交易记录。</p></div><div class="toolbar-actions"><input v-model="batchKeyword" class="toolbar-input" type="search" placeholder="搜索药品、批号或厂家" @keydown.enter="loadBatchList" /><select v-model="batchFilter" class="toolbar-select" @change="loadBatchList"><option value="">全部状态</option><option value="NORMAL">正常</option><option value="EXPIRING">临期</option><option value="EXPIRED">过期</option></select><button type="button" class="btn btn-primary" @click="openNewBatch">新增批次</button></div></div>
      <div v-if="batchError" class="page-error" role="alert">{{ batchError }} <button type="button" class="btn btn-sm btn-secondary" @click="loadBatchList">重试</button></div>
      <div v-if="batchLoadingAll" class="table-state">正在加载批次…</div>
      <div v-else-if="!filteredBatches.length" class="table-state">没有匹配的批次记录。</div>
      <div v-else class="responsive-table"><table class="inventory-table"><thead><tr><th>药品 / 规格</th><th>批号 / 厂家</th><th>生产日期</th><th>失效日期</th><th>可用库存</th><th>库位</th><th>状态</th><th>操作</th></tr></thead><tbody><tr v-for="batch in filteredBatches" :key="batch.batchId"><td><strong>{{ batch.drugName }}</strong><small>{{ batch.specification }}</small></td><td><strong>{{ batch.batchNo }}</strong><small>{{ batch.manufacturer || '—' }}</small></td><td>{{ batch.productionDate || '—' }}</td><td :class="expireClass(batch)">{{ batch.expireDate || '—' }}</td><td><strong>{{ availableBatchQuantity(batch) }}</strong><small>锁定 {{ batch.lockedMinUnitQuantity || 0 }}</small></td><td>{{ batch.location || '未设置' }}</td><td><span class="status-chip" :class="batch.enabled ? expireClass(batch) : 'disabled'">{{ batch.enabled ? expireLabel(batch) : '已停用' }}</span></td><td><div class="table-actions"><button type="button" class="link-button" @click="openAdjust(batch)">调整库存</button><button type="button" class="link-button" @click="toggleBatch(batch)">{{ batch.enabled ? '停用' : '启用' }}</button></div></td></tr></tbody></table></div>
      <p class="table-footnote">共 {{ batchTotal }} 个批次 · 数据来自服务端库存批次接口</p>
    </section>

    <section v-else class="section-card transactions-view">
      <div class="view-toolbar"><div><h3>交易记录</h3><p>展示最近 100 条发药、退药和库存调整流水。</p></div><div class="toolbar-actions"><input v-model="transactionKeyword" class="toolbar-input" type="search" placeholder="搜索处方号、患者或批号" /><select v-model="transactionType" class="toolbar-select" @change="loadTransactionsView"><option value="ALL">全部类型</option><option value="DISPENSE">发药</option><option value="RETURN">退药</option><option value="INVENTORY_ADJUST">库存调整</option></select><button type="button" class="btn btn-secondary" @click="loadTransactionsView">刷新</button></div></div>
      <div v-if="!filteredTransactions.length" class="table-state">没有匹配的交易记录。</div>
      <div v-else class="responsive-table"><table class="inventory-table"><thead><tr><th>时间</th><th>类型</th><th>处方 / 患者</th><th>药品 / 批次</th><th>数量</th><th>库存变化</th><th>操作人 / 原因</th></tr></thead><tbody><tr v-for="tx in filteredTransactions" :key="tx.transactionId"><td>{{ formatDateTime(tx.createdAt) }}</td><td><span class="status-chip" :class="transactionClass(tx.transactionType)">{{ transactionLabel(tx.transactionType) }}</span></td><td><strong>{{ tx.prescriptionNo || '库存调整' }}</strong><small>{{ tx.patientName || '—' }}</small></td><td><strong>{{ tx.drugName }}</strong><small>{{ tx.batchNo || tx.specification || '—' }}</small></td><td>{{ tx.quantity }}</td><td>{{ tx.beforeStock }} → {{ tx.afterStock }}</td><td><strong>{{ tx.operatorName }}</strong><small>{{ tx.remark || '—' }}</small></td></tr></tbody></table></div>
    </section>

    <el-dialog v-model="adjustDialogVisible" title="调整批次库存" width="420px">
      <div v-if="adjustingBatch" class="dialog-context"><strong>{{ adjustingBatch.drugName }}</strong><span>{{ adjustingBatch.batchNo }} · 当前可用 {{ availableBatchQuantity(adjustingBatch) }}</span></div>
      <div class="dialog-form"><label>调整方式<select v-model="adjustForm.adjustType"><option value="IN">入库增加</option><option value="OUT">损耗扣减</option><option value="SET">直接设置</option></select></label><label>数量<input v-model.number="adjustForm.quantity" type="number" min="0" /></label><label>原因<textarea v-model="adjustForm.reason" rows="3" placeholder="填写库存调整原因"></textarea></label></div>
      <template #footer><button type="button" class="btn btn-secondary" @click="adjustDialogVisible = false">取消</button><button type="button" class="btn btn-primary" :disabled="adjustSaving || !adjustForm.reason.trim() || adjustForm.quantity < 0" @click="saveAdjustment">{{ adjustSaving ? '保存中…' : '确认调整' }}</button></template>
    </el-dialog>

    <el-dialog v-model="batchDialogVisible" title="新增库存批次" width="520px">
      <div class="dialog-form"><label>药品<select v-model.number="batchForm.drugId"><option :value="0">请选择药品</option><option v-for="item in inventory.items" :key="item.inventoryId" :value="item.inventoryId">{{ item.drugName }} · {{ item.specification }}</option></select></label><label>批号<input v-model="batchForm.batchNo" type="text" /></label><label>厂家<input v-model="batchForm.manufacturer" type="text" /></label><div class="form-grid"><label>生产日期<input v-model="batchForm.productionDate" type="date" /></label><label>失效日期<input v-model="batchForm.expireDate" type="date" /></label></div><div class="form-grid"><label>包装数量<input v-model.number="batchForm.packageQuantity" type="number" min="1" /></label><label>库位<input v-model="batchForm.location" type="text" /></label></div></div>
      <template #footer><button type="button" class="btn btn-secondary" @click="batchDialogVisible = false">取消</button><button type="button" class="btn btn-primary" :disabled="batchSaving || !batchForm.drugId || !batchForm.batchNo.trim()" @click="saveNewBatch">{{ batchSaving ? '保存中…' : '保存批次' }}</button></template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useRoute, useRouter } from 'vue-router'
import { getDoctorInfo } from '@/api/client'
import { usePharmacyWorkbench } from '@/composables/usePharmacyWorkbench'
import type { PharmacyBatch, PharmacyBatchSaveRequest, PharmacyConfirmItemRequest, PharmacyConfirmRequest, PharmacyDispenseItem, PharmacyPrescriptionContext } from '@/types'

const route = useRoute()
const router = useRouter()
const { state, pending, returns, inventory, transactions, review, lowStockCount, loadOverview, loadBatches, loadTransactions, loadReview, clearReview, dispense, returnPrescription, saveBatch, setBatchStatus, adjustBatch } = usePharmacyWorkbench()
const doctorName = getDoctorInfo()?.name || '当前药房管理员'
const activeView = ref<'queue' | 'inventory' | 'transactions'>((route.query.view as any) || 'queue')
const queueMode = ref<'dispense' | 'return'>((route.query.queue as any) === 'return' ? 'return' : 'dispense')
const searchKeyword = ref('')
const selectedId = ref<number | null>(null)
const expandedItemId = ref<number | null>(null)
const batchCache = reactive<Record<number, PharmacyBatch[]>>({})
const batchLoading = reactive<Record<number, boolean>>({})
const manualAllocations = reactive<Record<string, number>>({})
const manualItems = reactive<Record<number, boolean>>({})
const returnReason = ref('')
const reviewAcknowledged = ref(false)
const reviewNote = ref('')
const actionLoading = ref(false)
const actionError = ref('')
const batchKeyword = ref('')
const batchFilter = ref('')
const batchLoadingAll = ref(false)
const batchError = ref('')
const allBatches = ref<PharmacyBatch[]>([])
const transactionKeyword = ref('')
const transactionType = ref('ALL')
const adjustDialogVisible = ref(false)
const adjustSaving = ref(false)
const adjustingBatch = ref<PharmacyBatch | null>(null)
const adjustForm = reactive({ adjustType: 'IN', quantity: 0, reason: '' })
const batchDialogVisible = ref(false)
const batchSaving = ref(false)
const batchForm = reactive<PharmacyBatchSaveRequest>({ drugId: 0, batchNo: '', manufacturer: '', productionDate: '', expireDate: '', packageUnit: 'box', minUnit: 'piece', conversionRate: 1, packageQuantity: 1, location: '', enabled: true })

const pendingItems = computed(() => pending.items)
const returnItems = computed(() => returns.items)
const queueItems = computed(() => queueMode.value === 'dispense' ? pendingItems.value : returnItems.value)
const queueTotal = computed(() => queueItems.value.length)
const selectedPrescription = computed<PharmacyPrescriptionContext | null>(() => queueItems.value.find(item => item.prescriptionId === selectedId.value) || null)
const filteredBatches = computed(() => {
  const keyword = batchKeyword.value.trim().toLowerCase()
  return allBatches.value.filter(batch => {
    const text = [batch.drugName, batch.specification, batch.batchNo, batch.manufacturer, batch.location].join(' ').toLowerCase()
    return (!keyword || text.includes(keyword)) && (!batchFilter.value || batch.expireStatus === batchFilter.value)
  })
})
const batchTotal = computed(() => allBatches.value.length)
const filteredTransactions = computed(() => {
  const keyword = transactionKeyword.value.trim().toLowerCase()
  return transactions.items.filter(tx => !keyword || [tx.prescriptionNo, tx.patientName, tx.batchNo, tx.drugName].join(' ').toLowerCase().includes(keyword))
})
const canSubmit = computed(() => {
  if (!selectedPrescription.value || actionLoading.value) return false
  if (queueMode.value === 'return' && !returnReason.value.trim()) return false
  if (queueMode.value === 'dispense') {
    if (review.loading || review.error || !review.item) return false
    if (review.item.hardBlocked || review.item.status === 'BLOCKED') return false
    if (review.item.requiresAcknowledgement && (!reviewAcknowledged.value || !reviewNote.value.trim())) return false
  }
  return !selectedPrescription.value.items.some(item => item.stockEnough === false || allocationError(item))
})

async function refreshAll() {
  try {
    await loadOverview(searchKeyword.value.trim())
  } catch { /* state.error is rendered in the page */ }
}

async function searchQueue() {
  selectedId.value = null
  resetReviewState()
  await refreshAll()
}

function clearSearch() { searchKeyword.value = ''; void searchQueue() }
function setView(view: 'queue' | 'inventory' | 'transactions') {
  activeView.value = view
  void router.replace({ query: { ...route.query, view } })
  if (view === 'inventory' && !allBatches.value.length) void loadBatchList()
  if (view === 'transactions') void loadTransactionsView()
}

function selectPrescription(row: PharmacyPrescriptionContext) {
  selectedId.value = row.prescriptionId
  expandedItemId.value = null
  actionError.value = ''
  returnReason.value = ''
  resetReviewState()
  if (queueMode.value === 'dispense') void loadSelectedReview()
}

function resetReviewState() {
  reviewAcknowledged.value = false
  reviewNote.value = ''
  clearReview()
}

async function loadSelectedReview() {
  if (!selectedPrescription.value || queueMode.value !== 'dispense') return
  const prescriptionId = selectedPrescription.value.prescriptionId
  try {
    await loadReview(prescriptionId)
  } catch {
    /* review.error is rendered in the panel */
  }
}

async function toggleBatches(item: PharmacyDispenseItem) {
  if (expandedItemId.value === item.itemId) { expandedItemId.value = null; return }
  expandedItemId.value = item.itemId
  if (batchCache[item.itemId]) return
  batchLoading[item.itemId] = true
  try {
    const result = await loadBatches({ keyword: item.drugName, page: 1, pageSize: 50 })
    batchCache[item.itemId] = result.items.filter(batch => batch.specification === item.specification)
  } catch (error) {
    actionError.value = error instanceof Error ? error.message : '批次加载失败'
  } finally {
    batchLoading[item.itemId] = false
  }
}

function batchesFor(item: PharmacyDispenseItem) { return batchCache[item.itemId] || [] }
function allocationKey(item: PharmacyDispenseItem, batch: PharmacyBatch) { return `${item.itemId}:${batch.batchId}` }
function markManual(item: PharmacyDispenseItem) { manualItems[item.itemId] = true }
function availableBatchQuantity(batch: PharmacyBatch) { return Math.max(0, (batch.minUnitQuantity || 0) - (batch.lockedMinUnitQuantity || 0)) }
function quantityOf(item: PharmacyDispenseItem) { const match = String(item.quantity || '').match(/\d+(?:\.\d+)?/); return Number(match?.[0] || 0) }
function autoAllocationFor(item: PharmacyDispenseItem, batch: PharmacyBatch) {
  let remaining = quantityOf(item)
  for (const candidate of batchesFor(item).slice().sort((a, b) => String(a.expireDate).localeCompare(String(b.expireDate)))) {
    if (candidate.expireStatus === 'EXPIRED' || !candidate.enabled) continue
    const used = Math.min(remaining, availableBatchQuantity(candidate))
    if (candidate.batchId === batch.batchId) return used
    remaining -= used
    if (remaining <= 0) break
  }
  return 0
}
function allocationError(item: PharmacyDispenseItem) {
  if (!manualItems[item.itemId]) return ''
  const batches = batchesFor(item)
  const expected = quantityOf(item)
  const actual = batches.reduce((sum, batch) => sum + Math.max(0, Number(manualAllocations[allocationKey(item, batch)] || 0)), 0)
  if (actual !== expected) return `${item.drugName} 批次分配为 ${actual}，应为 ${expected}`
  const over = batches.find(batch => Number(manualAllocations[allocationKey(item, batch)] || 0) > availableBatchQuantity(batch))
  return over ? `${over.batchNo} 可用库存不足` : ''
}
function buildConfirmItems(items: PharmacyDispenseItem[]): PharmacyConfirmItemRequest[] | undefined {
  const selected = items.filter(item => manualItems[item.itemId])
  if (!selected.length) return undefined
  return selected.map(item => {
    const allocations = batchesFor(item).map(batch => ({ batchId: batch.batchId, quantity: Number(manualAllocations[allocationKey(item, batch)] || 0), unit: batch.minUnit || 'piece' })).filter(item => item.quantity > 0)
    return queueMode.value === 'dispense'
      ? { prescriptionItemId: item.itemId, quantity: quantityOf(item), batchAllocations: allocations }
      : { prescriptionItemId: item.itemId, quantity: quantityOf(item), batchReturns: allocations }
  })
}

async function submitCurrent() {
  if (!selectedPrescription.value || !canSubmit.value) return
  const action = queueMode.value === 'dispense' ? '发药' : '退药'
  try {
    await ElMessageBox.confirm(`确认${action} ${selectedPrescription.value.patientName} 的处方 ${selectedPrescription.value.prescriptionNo}？`, `确认${action}`, { type: queueMode.value === 'dispense' ? 'info' : 'warning', confirmButtonText: `确认${action}`, cancelButtonText: '取消' })
  } catch { return }
  actionLoading.value = true
  actionError.value = ''
  try {
    const items = buildConfirmItems(selectedPrescription.value.items)
    const request: PharmacyConfirmRequest = { prescriptionId: selectedPrescription.value.prescriptionId, items, allocationMode: items ? 'MANUAL' : 'AUTO', returnMode: queueMode.value === 'return' ? (items ? 'PARTIAL' : 'FULL') : undefined, reason: queueMode.value === 'return' ? returnReason.value.trim() : undefined, remark: queueMode.value === 'return' ? returnReason.value.trim() : '窗口发药' }
    if (queueMode.value === 'dispense') {
      request.reviewSnapshotId = review.item?.snapshotId
      request.reviewAcknowledged = reviewAcknowledged.value
      request.reviewNote = reviewNote.value.trim() || undefined
    }
    if (queueMode.value === 'dispense') await dispense(request)
    else await returnPrescription(request)
    ElMessage.success(`${action}成功，已写入交易记录`)
    selectedId.value = null
    resetReviewState()
    await refreshAll()
  } catch (error) {
    actionError.value = error instanceof Error ? error.message : `${action}失败，请重试`
  } finally {
    actionLoading.value = false
  }
}

async function loadBatchList() {
  batchLoadingAll.value = true
  batchError.value = ''
  try {
    const result = await loadBatches({ keyword: batchKeyword.value.trim() || undefined, expireStatus: batchFilter.value || undefined, page: 1, pageSize: 200 })
    allBatches.value = result.items || []
  } catch (error) {
    batchError.value = error instanceof Error ? error.message : '批次加载失败'
  } finally { batchLoadingAll.value = false }
}

async function loadTransactionsView() {
  try { await loadTransactions(transactionType.value) } catch (error) { state.error = error instanceof Error ? error.message : '交易记录加载失败' }
}

function openAdjust(batch: PharmacyBatch) { adjustingBatch.value = batch; adjustForm.adjustType = 'IN'; adjustForm.quantity = 0; adjustForm.reason = ''; adjustDialogVisible.value = true }
async function saveAdjustment() {
  if (!adjustingBatch.value || !adjustForm.reason.trim()) return
  adjustSaving.value = true
  try {
    await adjustBatch({ batchId: adjustingBatch.value.batchId, adjustType: adjustForm.adjustType, quantity: adjustForm.quantity, reason: adjustForm.reason.trim() })
    ElMessage.success('库存调整已保存'); adjustDialogVisible.value = false; await loadBatchList(); await loadTransactionsView()
  } catch (error) { ElMessage.error(error instanceof Error ? error.message : '库存调整失败') } finally { adjustSaving.value = false }
}
async function toggleBatch(batch: PharmacyBatch) {
  try { await setBatchStatus({ batchId: batch.batchId, enabled: !batch.enabled, remark: batch.enabled ? '药房停用批次' : '药房启用批次' }); ElMessage.success(batch.enabled ? '批次已停用' : '批次已启用'); await loadBatchList() } catch (error) { ElMessage.error(error instanceof Error ? error.message : '批次状态更新失败') }
}
function openNewBatch() { Object.assign(batchForm, { batchId: undefined, drugId: 0, batchNo: '', manufacturer: '', productionDate: '', expireDate: '', packageUnit: 'box', minUnit: 'piece', conversionRate: 1, packageQuantity: 1, location: '', enabled: true, remark: '' }); batchDialogVisible.value = true }
async function saveNewBatch() {
  batchSaving.value = true
  try { await saveBatch(batchForm); ElMessage.success('批次已保存'); batchDialogVisible.value = false; await loadBatchList() } catch (error) { ElMessage.error(error instanceof Error ? error.message : '批次保存失败') } finally { batchSaving.value = false }
}

function hasStockIssue(row: PharmacyPrescriptionContext) { return row.items?.some(item => item.stockEnough === false) }
function statusClass(status: string) { return status === 'PENDING_DISPENSE' ? 'warning' : status === 'DISPENSED' ? 'success' : status.includes('RETURNED') ? 'info' : 'muted' }
function statusLabel(status: string) { return ({ PENDING_DISPENSE: '待发药', DISPENSED: '已发药', RETURNED: '已退药', RETURNED_PARTIAL: '部分退药' } as Record<string, string>)[status] || status || '未知状态' }
function reviewStatusClass(status: string) { return status === 'BLOCKED' ? 'danger' : status === 'WARNING' ? 'warning' : status === 'READY' ? 'success' : 'muted' }
function reviewStatusLabel(status: string) { return ({ READY: '可发药', WARNING: '需确认', BLOCKED: '硬拦截' } as Record<string, string>)[status] || status || '未复核' }
function riskClass(value?: string) { return !value ? '' : value.includes('高') || value.toLowerCase().includes('high') ? 'danger-text' : value.includes('中') || value.toLowerCase().includes('mid') ? 'warning-text' : 'success-text' }
function findingClass(level?: string, hardBlocked?: boolean) { return hardBlocked ? 'high' : level === 'high' ? 'high' : level === 'mid' || level === 'medium' ? 'mid' : 'low' }
function expireClass(batch: PharmacyBatch) { return batch.expireStatus === 'EXPIRED' ? 'danger-text' : batch.expireStatus === 'EXPIRING' ? 'warning-text' : 'success-text' }
function expireLabel(batch: PharmacyBatch) { return ({ NORMAL: '正常', EXPIRING: '临期', EXPIRED: '已过期' } as Record<string, string>)[batch.expireStatus] || batch.expireStatus }
function transactionClass(type: string) { return type === 'DISPENSE' ? 'success' : type === 'RETURN' ? 'warning' : 'info' }
function transactionLabel(type: string) { return ({ DISPENSE: '发药', RETURN: '退药', INVENTORY_ADJUST: '库存调整', ADJUST: '库存调整' } as Record<string, string>)[type] || type }
function formatDateTime(value?: string) { return value ? value.replace('T', ' ').slice(0, 16) : '时间未记录' }

watch(() => route.query.view, value => { if (value === 'inventory' || value === 'transactions' || value === 'queue') activeView.value = value })
watch(() => route.query.queue, value => { if (value === 'dispense' || value === 'return') { queueMode.value = value; selectedId.value = null; resetReviewState() } })
onMounted(async () => { await refreshAll(); if (activeView.value === 'inventory') await loadBatchList(); if (activeView.value === 'transactions') await loadTransactionsView() })
</script>

<style scoped>
.pharmacy-workbench{min-height:calc(100dvh - 112px);color:var(--fg)}
.workbench-header,.view-toolbar,.prescription-heading,.operation-footer,.panel-heading,.section-heading{display:flex;align-items:flex-start;justify-content:space-between;gap:16px}
.workbench-header{margin-bottom:18px}.eyebrow,.heading-overline{font:600 11px/1.2 var(--font-mono);letter-spacing:.04em;color:var(--accent);text-transform:uppercase}.workbench-header h2{margin:4px 0 4px;font:650 24px/1.25 var(--font-display)}.workbench-header p,.view-toolbar p{margin:0;color:var(--muted);font-size:13px;line-height:1.5}.header-actions,.toolbar-actions,.operation-actions,.table-actions{display:flex;align-items:center;gap:8px;flex-wrap:wrap}.sync-state{display:inline-flex;align-items:center;gap:7px;color:var(--muted);font-size:12px}.sync-state.error{color:var(--danger)}.sync-dot{width:7px;height:7px;border-radius:50%;background:var(--success)}.sync-state.error .sync-dot{background:var(--danger)}.header-actions svg,.icon-button svg{width:15px;height:15px}
.summary-grid{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:10px;margin-bottom:18px}.summary-item{padding:13px 16px;border:1px solid var(--border);border-radius:9px;background:var(--surface);display:grid;grid-template-columns:1fr auto;align-items:center;box-shadow:var(--shadow-sm)}.summary-item span,.summary-item small{color:var(--muted);font-size:12px}.summary-item strong{grid-row:1 / span 2;grid-column:2;font:650 24px/1 var(--font-display);color:var(--fg)}.summary-item small{grid-column:1}.summary-item.danger strong{color:var(--danger)}
.workbench-tabs{display:flex;gap:4px;border-bottom:1px solid var(--border);margin-bottom:16px}.workbench-tabs button{border:0;border-bottom:2px solid transparent;background:transparent;color:var(--muted);padding:10px 16px;font:600 13px/1.2 var(--font-body);cursor:pointer}.workbench-tabs button:hover,.workbench-tabs button.active{color:var(--accent);border-bottom-color:var(--accent)}.page-error{display:flex;align-items:center;justify-content:space-between;gap:12px;margin-bottom:16px;padding:11px 14px;border:1px solid color-mix(in oklch,var(--danger) 25%,var(--border));border-radius:8px;background:var(--danger-soft);color:var(--danger);font-size:13px}
.queue-workspace{display:grid;grid-template-columns:minmax(320px,380px) minmax(0,1fr);gap:16px;align-items:start}.section-card{margin:0}.queue-panel{min-height:620px;overflow:hidden}.panel-heading{align-items:center;padding:16px 18px 12px;border-bottom:1px solid var(--border)}.panel-heading h3,.prescription-heading h3,.view-toolbar h3{margin:0;font:650 16px/1.3 var(--font-display)}.panel-heading span,.view-toolbar p{display:block;margin-top:4px;color:var(--muted);font-size:12px}.icon-button{border:0;background:transparent;color:var(--muted);padding:6px;cursor:pointer;border-radius:6px}.icon-button:hover{background:var(--fg-soft);color:var(--accent)}.queue-tabs{display:grid;grid-template-columns:1fr 1fr;padding:12px 14px 0;gap:4px}.queue-tabs button{border:1px solid var(--border);border-radius:6px 6px 0 0;background:var(--bg);padding:9px 8px;color:var(--muted);font-size:12px;cursor:pointer}.queue-tabs button.active{border-color:var(--accent);background:var(--accent-soft);color:var(--accent)}.queue-tabs b{margin-left:4px;font:600 11px/1 var(--font-mono)}.queue-search{display:flex;align-items:center;gap:7px;margin:12px 14px;border:1px solid var(--border);border-radius:7px;padding:7px 9px;background:var(--bg)}.queue-search:focus-within{border-color:var(--accent)}.queue-search svg{width:15px;height:15px;color:var(--muted);flex-shrink:0}.queue-search input{min-width:0;flex:1;border:0;outline:0;background:transparent;color:var(--fg);font-size:13px}.queue-search button{border:0;background:transparent;color:var(--muted);font-size:18px;line-height:1;cursor:pointer}.queue-list{display:flex;flex-direction:column;max-height:calc(100dvh - 365px);overflow:auto}.queue-row{display:flex;align-items:flex-start;gap:10px;width:100%;padding:12px 14px;border:0;border-top:1px solid var(--border);background:var(--surface);text-align:left;color:var(--fg);cursor:pointer}.queue-row:hover,.queue-row.selected{background:var(--accent-soft)}.queue-row.selected{box-shadow:inset 3px 0 var(--accent)}.patient-avatar{display:grid;place-items:center;width:30px;height:30px;flex:0 0 30px;border-radius:50%;background:var(--accent-light);color:var(--accent);font:650 12px/1 var(--font-display)}.queue-row-main{min-width:0;display:flex;flex:1;flex-direction:column;gap:4px}.queue-row-title{display:flex;align-items:center;gap:7px;min-width:0}.queue-row-title strong{overflow:hidden;text-overflow:ellipsis;white-space:nowrap;font-size:13px}.queue-row-meta{overflow:hidden;text-overflow:ellipsis;white-space:nowrap;color:var(--muted);font-size:11px}.stock-warning{display:grid;place-items:center;width:17px;height:17px;border-radius:50%;background:var(--danger-soft);color:var(--danger);font:700 11px/1 var(--font-mono)}.status-chip{display:inline-flex;align-items:center;white-space:nowrap;padding:3px 7px;border-radius:999px;font:600 10px/1 var(--font-body)}.status-chip.large{padding:6px 10px;font-size:11px}.status-chip.warning{background:var(--warning-soft);color:var(--warning)}.status-chip.success{background:var(--success-soft);color:var(--success)}.status-chip.info{background:var(--info-soft);color:var(--info)}.status-chip.muted,.status-chip.disabled{background:var(--fg-soft);color:var(--muted)}
.prescription-panel{min-height:620px;overflow:hidden}.empty-detail,.panel-state,.table-state{display:grid;place-items:center;text-align:center;min-height:260px;padding:28px;color:var(--muted)}.empty-detail h3{margin:12px 0 5px;color:var(--fg);font:600 16px/1.3 var(--font-display)}.empty-detail p,.panel-state p{margin:0;font-size:13px}.empty-detail small,.panel-state small{margin-top:6px;font-size:12px}.empty-icon{display:grid;place-items:center;width:48px;height:48px;border:1px dashed var(--accent);border-radius:12px;color:var(--accent);font-size:26px}.prescription-heading{padding:18px 20px;border-bottom:1px solid var(--border)}.prescription-heading h3{margin-top:6px;font-size:20px}.heading-muted{margin-left:7px;color:var(--muted);font:400 12px/1 var(--font-mono)}.prescription-heading p{margin:6px 0 0;color:var(--muted);font-size:12px}.context-strip{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:1px;margin:0 20px;border-bottom:1px solid var(--border)}.context-strip div{display:flex;flex-direction:column;gap:5px;padding:13px 0}.context-strip span{color:var(--muted);font-size:11px}.context-strip strong{font-size:13px}.medication-section{padding:18px 20px}.section-heading{align-items:center;margin-bottom:10px}.section-heading h4{margin:0;font:650 14px/1.3 var(--font-display)}.section-heading span{color:var(--muted);font-size:11px}.section-count{font:600 12px/1 var(--font-mono);color:var(--accent)!important}.medication-list{display:flex;flex-direction:column;gap:8px}.medication-row{display:grid;grid-template-columns:minmax(0,1fr) auto auto;gap:12px;align-items:center;padding:13px 14px;border:1px solid var(--border);border-radius:8px;background:var(--bg)}.medication-row.blocked{border-color:color-mix(in oklch,var(--danger) 35%,var(--border))}.medication-main{min-width:0}.medication-main>div:first-child{display:flex;align-items:baseline;gap:8px;flex-wrap:wrap}.medication-main strong{font-size:14px}.medication-main span,.medication-dose,.medication-note{color:var(--muted);font-size:12px}.medication-dose{margin-top:6px}.medication-note{margin-top:4px;color:var(--warning)}.medication-stock{display:flex;flex-direction:column;align-items:flex-end;gap:4px;font-size:12px}.medication-stock strong{font:650 15px/1 var(--font-mono)}.success-text{color:var(--success)}.warning-text{color:var(--warning)}.danger-text{color:var(--danger)}.expand-button,.link-button{border:0;background:transparent;color:var(--accent);font-size:11px;cursor:pointer}.expand-button:hover,.link-button:hover{text-decoration:underline}.batch-panel{grid-column:1/-1;padding:11px 0 0;border-top:1px solid var(--border)}.batch-help{margin-bottom:8px;color:var(--muted);font-size:11px}.batch-table-wrap,.responsive-table{overflow-x:auto}.batch-table,.inventory-table{width:100%;border-collapse:collapse;font-size:12px}.batch-table th,.batch-table td,.inventory-table th,.inventory-table td{padding:9px 8px;border-bottom:1px solid var(--border);text-align:left;vertical-align:top}.batch-table th,.inventory-table th{color:var(--muted);font-size:11px;font-weight:500;white-space:nowrap}.batch-table td strong,.inventory-table td strong{display:block}.batch-table td small,.inventory-table td small{display:block;margin-top:3px;color:var(--muted);font-size:10px}.batch-table tr.expired{opacity:.55}.batch-table input{width:74px;border:1px solid var(--border);border-radius:5px;padding:5px;background:var(--surface);color:var(--fg);font-size:12px}.batch-state{padding:16px 4px;color:var(--muted);font-size:12px}.inline-error{margin:7px 0 0;color:var(--danger);font-size:12px}.return-reason{padding:0 20px 14px}.return-reason label,.dialog-form label{display:flex;flex-direction:column;gap:5px;color:var(--muted);font-size:12px}.return-reason label span{color:var(--danger)}.return-reason textarea,.dialog-form textarea,.dialog-form input,.dialog-form select{width:100%;box-sizing:border-box;border:1px solid var(--border);border-radius:6px;background:var(--surface);color:var(--fg);padding:8px;font:13px/1.5 var(--font-body)}.return-reason textarea{margin-top:6px;resize:vertical}.operation-footer{align-items:center;padding:14px 20px;border-top:1px solid var(--border);background:var(--surface)}.audit-hint{color:var(--muted);font-size:11px}.operation-footer .inline-error{margin-bottom:0}.spinner{display:inline-block;width:15px;height:15px;border:2px solid currentColor;border-right-color:transparent;border-radius:50%;animation:pharmacy-spin .75s linear infinite}.spinner-sm{width:12px;height:12px;border-width:1.5px}@keyframes pharmacy-spin{to{transform:rotate(360deg)}}
.view-toolbar{align-items:center;padding:18px 20px;border-bottom:1px solid var(--border)}.toolbar-input,.toolbar-select{height:34px;border:1px solid var(--border);border-radius:6px;background:var(--surface);color:var(--fg);padding:0 10px;font:12px/1 var(--font-body)}.toolbar-input{width:220px}.toolbar-select{min-width:110px}.inventory-table td,.batch-table td{white-space:nowrap}.table-footnote{padding:12px 20px;margin:0;color:var(--muted);font-size:11px}.dialog-context{display:flex;flex-direction:column;gap:5px;padding:10px 12px;margin-bottom:14px;border-radius:7px;background:var(--bg);font-size:13px}.dialog-context span{color:var(--muted);font-size:12px}.dialog-form{display:grid;gap:12px}.form-grid{display:grid;grid-template-columns:1fr 1fr;gap:12px}.table-actions{gap:10px}.table-actions .link-button{padding:0}.view-toolbar+.page-error{margin:14px 20px}.inventory-view,.transactions-view{overflow:hidden}
.btn-warning{background:var(--warning);border-color:var(--warning);color:#fff}.btn-warning:hover{filter:brightness(.95)}.btn-warning:disabled{opacity:.5;cursor:not-allowed}
.status-chip.danger{background:var(--danger-soft);color:var(--danger)}
.review-section{padding:0 20px 18px}
.review-card{border:1px solid var(--border);border-radius:8px;background:var(--surface);padding:13px 14px}
.review-card.danger{border-color:color-mix(in oklch,var(--danger) 35%,var(--border))}
.review-card.warning{border-color:color-mix(in oklch,var(--warning) 35%,var(--border))}
.review-card.success{border-color:color-mix(in oklch,var(--success) 25%,var(--border))}
.review-summary{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:10px}
.review-summary div{display:flex;flex-direction:column;gap:4px;min-width:0}
.review-summary span,.review-tags span,.finding-empty,.review-state,.review-ready,.review-blocked{font-size:12px;color:var(--muted)}
.review-summary strong{font-size:13px;line-height:1.4}
.review-tags{display:flex;flex-wrap:wrap;gap:6px;margin-top:11px}
.review-tags span{padding:3px 7px;border-radius:999px;background:var(--accent-soft);color:var(--accent)}
.review-suggestion{margin:11px 0 0;color:var(--fg);font-size:13px;line-height:1.55}
.review-findings{display:grid;gap:10px;margin-top:12px}
.finding-group h5{margin:0 0 6px;font:650 12px/1.3 var(--font-display)}
.finding-group ul{margin:0;padding-left:18px}
.finding-group li{margin:3px 0;font-size:12px;line-height:1.45}
.finding-group li.high{color:var(--danger)}
.finding-group li.mid{color:var(--warning)}
.finding-group li.low{color:var(--muted)}
.review-error,.review-state{display:flex;align-items:center;justify-content:space-between;gap:10px;border:1px solid var(--border);border-radius:8px;padding:12px 14px;background:var(--bg)}
.review-error{border-color:color-mix(in oklch,var(--danger) 25%,var(--border));color:var(--danger);background:var(--danger-soft);font-size:12px}
.review-state{justify-content:flex-start}
.review-state p{margin:0}
.review-blocked,.review-ready{margin-top:12px;padding:9px 10px;border-radius:7px}
.review-blocked{background:var(--danger-soft);color:var(--danger)}
.review-ready{background:var(--success-soft);color:var(--success)}
.review-ack{display:grid;gap:9px;margin-top:12px}
.ack-check{display:flex;align-items:center;gap:7px;color:var(--fg);font-size:13px}
.ack-note{display:flex;flex-direction:column;gap:5px;color:var(--muted);font-size:12px}
.ack-note span{color:var(--danger)}
.ack-note textarea{width:100%;box-sizing:border-box;border:1px solid var(--border);border-radius:6px;background:var(--surface);color:var(--fg);padding:8px;font:13px/1.5 var(--font-body);resize:vertical}
@media(max-width:1100px){.queue-workspace{grid-template-columns:300px minmax(0,1fr)}.summary-grid{grid-template-columns:repeat(2,1fr)}.view-toolbar{align-items:flex-start;flex-direction:column}.toolbar-actions{width:100%}.toolbar-input{flex:1}}
@media(max-width:760px){.workbench-header{flex-direction:column}.header-actions{width:100%;justify-content:space-between}.summary-grid{grid-template-columns:repeat(2,1fr)}.queue-workspace{grid-template-columns:1fr}.queue-panel,.prescription-panel{min-height:0}.queue-list{max-height:360px}.prescription-heading{flex-direction:column}.context-strip{grid-template-columns:1fr 1fr}.medication-row{grid-template-columns:minmax(0,1fr) auto}.expand-button{grid-column:1/-1;text-align:left}.operation-footer{align-items:flex-start;flex-direction:column}.operation-actions{width:100%}.operation-actions .btn{flex:1}.toolbar-actions{display:grid;grid-template-columns:1fr 1fr}.toolbar-input{width:auto;grid-column:1/-1}.toolbar-actions .btn{width:100%}.form-grid{grid-template-columns:1fr}}
@media(max-width:480px){.summary-grid{gap:7px}.summary-item{padding:11px}.summary-item strong{font-size:20px}.workbench-tabs button{padding:9px 10px}.medication-section,.prescription-heading{padding-left:14px;padding-right:14px}.context-strip{margin:0 14px}.return-reason{padding-left:14px;padding-right:14px}.operation-footer{padding-left:14px;padding-right:14px}}

/* 与门诊工作台保持同一层级：页面先成为一个工作区，再在工作区内切换队列、库存和流水。 */
.pharmacy-workbench {
  min-height: calc(100dvh - 104px);
  margin: -4px -8px -8px;
  border: 1px solid var(--border);
  border-radius: 14px;
  overflow: hidden;
  background: var(--surface);
  box-shadow: var(--shadow-sm);
}
.workbench-header {
  margin: 0;
  padding: 18px 20px 15px;
  border-bottom: 1px solid var(--border);
  background: var(--surface);
}
.workbench-header h2 { font-size: 20px; font-weight: 700; }
.workbench-header p { margin-top: 5px; }
.summary-grid {
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 1px;
  margin: 0;
  padding: 12px 16px;
  border-bottom: 1px solid var(--border);
  background: var(--border);
}
.summary-item {
  min-height: 54px;
  padding: 10px 14px;
  border: 0;
  border-radius: 0;
  box-shadow: none;
  background: var(--surface);
}
.summary-item:hover { box-shadow: none; background: var(--accent-light); }
.summary-item strong { font-size: 22px; }
.workbench-tabs {
  gap: 0;
  margin: 0;
  padding: 0 16px;
  border-bottom: 1px solid var(--border);
  background: var(--surface);
}
.workbench-tabs button { padding: 12px 16px; }
.page-error { margin: 12px 16px; }
.queue-workspace {
  padding: 16px;
  background: var(--bg);
}
.queue-panel,
.prescription-panel { min-height: calc(100dvh - 330px); }
.queue-panel,
.prescription-panel,
.inventory-view,
.transactions-view { border-radius: 10px; box-shadow: var(--shadow-sm); }
.inventory-view,
.transactions-view { margin: 16px; background: var(--surface); }
.view-toolbar { padding: 16px 18px; }
.view-toolbar h3 { font-size: 15px; }
.context-strip { background: var(--bg); }
.medication-row { background: var(--surface); }
.medication-row:hover { border-color: color-mix(in oklch, var(--accent) 30%, var(--border)); }
.operation-footer { background: var(--bg); }
.inventory-table tr:nth-child(even) td,
.batch-table tr:nth-child(even) td { background: var(--accent-light); }
.inventory-table tr:hover td,
.batch-table tr:hover td { background: var(--accent-bg); }
.toolbar-input:focus,
.toolbar-select:focus,
.return-reason textarea:focus,
.dialog-form input:focus,
.dialog-form select:focus,
.dialog-form textarea:focus,
.batch-table input:focus {
  outline: none;
  border-color: var(--accent);
  box-shadow: 0 0 0 3px var(--accent-soft);
}

@media (max-width: 760px) {
  .pharmacy-workbench { margin: -4px -8px -8px; border-radius: 10px; }
  .summary-grid { padding: 8px; }
  .queue-workspace { padding: 10px; }
  .inventory-view,
  .transactions-view { margin: 10px; }
}
</style>
