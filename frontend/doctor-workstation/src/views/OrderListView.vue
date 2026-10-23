<template>
  <div>
    <div class="section-card">
      <div class="filter-bar">
        <div class="filter-tabs">
          <button v-for="tab in tabs" :key="tab.key" class="filter-tab" :class="{ active: activeTab === tab.key }"
            @click="activeTab = tab.key">{{ tab.label }}</button>
        </div>
        <span class="patient-count">共 {{ filteredOrders.length }} 项</span>
      </div>

      <div v-if="filteredOrders.length === 0" class="state-box">
        <svg viewBox="0 0 24 24" width="36" height="36" fill="none" stroke="var(--muted)" stroke-width="1.5"><circle cx="12" cy="12" r="9"/><path d="M12 8v4M12 16h.01"/></svg>
        <h3>暂无待处理项目</h3>
        <p>当前没有待处理的检查或检验申请</p>
      </div>

      <div v-else class="table-wrapper">
        <table>
          <thead>
            <tr>
              <th>患者</th>
              <th>项目</th>
              <th>类型</th>
              <th>开单时间</th>
              <th>状态</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="o in filteredOrders" :key="o.id">
              <td><strong>{{ o.patientName }}</strong></td>
              <td>{{ o.category }}</td>
              <td><span class="badge" :class="o.type === 'lab' ? 'badge-info' : 'badge-accent'">{{ o.type === 'lab' ? '检验' : '影像' }}</span></td>
              <td>{{ o.createdAt }}</td>
              <td><span class="status-tag" :class="orderStatusClass(o.status)">{{ orderStatusLabel(o.status) }}</span></td>
              <td>
                <div class="table-actions">
                  <router-link v-if="o.status === 'pending' && (isRole('lab') || isRole('exam'))"
                    :to="'/orders/' + o.id + '/result'" class="btn btn-sm btn-primary">上传结果</router-link>
                  <span v-else class="btn btn-sm btn-ghost" style="color:var(--muted);cursor:default;">已完成</span>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useRole } from '@/composables/useRole'
import { useDoctorOrder } from '@/composables/useDoctorOrder'
import type { ExamDoctorOrder, ExamOrderItem, LabDoctorOrder, LabOrderItem } from '@/types'

const { isRole } = useRole()
const {
  fetchDoctorExamOrders,
  fetchDoctorLabOrders,
  fetchExamDoctorOrders,
  fetchLabDoctorOrders,
} = useDoctorOrder()

interface OrderItem {
  id: number
  patientName: string
  category: string
  type: 'lab' | 'imaging'
  status: string
  createdAt: string
}

const orders = ref<OrderItem[]>([])
const loading = ref(false)

const tabs = computed(() => {
  if (isRole('lab') || isRole('exam')) {
    return [{ key: 'all', label: '全部' }, { key: 'pending', label: '待处理' }]
  }
  return [{ key: 'all', label: '全部' }, { key: 'pending', label: '待处理' }, { key: 'completed', label: '已完成' }]
})

const activeTab = ref('pending')

const filteredOrders = computed(() => {
  let list = orders.value
  if (isRole('lab')) list = list.filter(o => o.type === 'lab')
  if (isRole('exam')) list = list.filter(o => o.type === 'imaging')
  if (activeTab.value !== 'all') {
    list = list.filter(o => o.status === activeTab.value)
  }
  return list
})

function orderStatusClass(s: string): string {
  const map: Record<string, string> = { pending: 'wait', processing: 'treating', completed: 'done' }
  return map[s] || ''
}
function orderStatusLabel(s: string): string {
  const map: Record<string, string> = { pending: '待处理', processing: '处理中', completed: '已完成' }
  return map[s] || s
}

function normalizeStatus(s: string): string {
  if (s === 'PENDING' || s === 'PROCESSING') return 'pending'
  if (s === 'COMPLETED') return 'completed'
  return s
}

async function loadOrders() {
  loading.value = true
  try {
    // The gateway intentionally protects the exam/lab-doctor endpoints from
    // outpatient doctors. Select the list API that belongs to the active role
    // so opening this shared route never creates expected 403 requests.
    let examOrders: Array<ExamDoctorOrder | ExamOrderItem> = []
    let labOrders: Array<LabDoctorOrder | LabOrderItem> = []

    if (isRole('doctor')) {
      const [doctorExamOrders, doctorLabOrders] = await Promise.all([
        fetchDoctorExamOrders().catch(() => [] as ExamOrderItem[]),
        fetchDoctorLabOrders().catch(() => [] as LabOrderItem[]),
      ])
      examOrders = doctorExamOrders
      labOrders = doctorLabOrders
    } else if (isRole('exam')) {
      examOrders = await fetchExamDoctorOrders().catch(() => [] as ExamDoctorOrder[])
    } else if (isRole('lab')) {
      labOrders = await fetchLabDoctorOrders().catch(() => [] as LabDoctorOrder[])
    }

    orders.value = [
      ...(examOrders || []).map((o) => ({
        id: o.orderId,
        patientName: o.patientName,
        category: o.itemName,
        type: 'imaging' as const,
        status: normalizeStatus(o.status),
        createdAt: o.createdAt,
      })),
      ...(labOrders || []).map((o) => ({
        id: o.orderId,
        patientName: o.patientName,
        category: o.itemName,
        type: 'lab' as const,
        status: normalizeStatus(o.status),
        createdAt: o.createdAt,
      })),
    ]
  } catch (e) {
    console.error('Failed to load orders', e)
  } finally {
    loading.value = false
  }
}

onMounted(loadOrders)
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.filter-tabs { display: flex; gap: 4px; }
.filter-tab { padding: 5px 14px; border-radius: 999px; font: 500 12px/1 var(--font-body); border: 1px solid var(--border); background: transparent; color: var(--muted); cursor: pointer; transition: all 0.15s; }
.filter-tab.active { background: var(--accent-soft); color: var(--accent); border-color: transparent; }
.filter-tab:hover:not(.active) { background: var(--fg-soft); }
.patient-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
.table-actions { display: flex; gap: 6px; }
</style>
