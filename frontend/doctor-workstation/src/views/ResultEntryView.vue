<template>
  <div>
    <div class="content-header fade-in">
      <h2>结果录入</h2>
      <p>录入检查与检验结果</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <div class="filter-tabs">
          <button v-for="tab in tabs" :key="tab.key" class="filter-tab" :class="{ active: activeTab === tab.key }"
            @click="activeTab = tab.key">{{ tab.label }}</button>
        </div>
        <span class="order-count">共 {{ filteredOrders.length }} 项</span>
      </div>

      <div v-if="filteredOrders.length === 0" class="state-box">
        <svg viewBox="0 0 24 24" width="36" height="36" fill="none" stroke="var(--muted)" stroke-width="1.5"><circle cx="12" cy="12" r="9"/><path d="M12 8v4M12 16h.01"/></svg>
        <h3>暂无待录入项目</h3>
        <p>所有申请均已处理完成</p>
      </div>

      <div v-else class="table-wrapper">
        <table>
          <thead>
            <tr>
              <th>患者</th>
              <th>项目</th>
              <th>类型</th>
              <th>开单时间</th>
              <th>备注</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="o in filteredOrders" :key="o.id">
              <td><strong>{{ o.patientName }}</strong></td>
              <td>{{ o.category }}</td>
              <td><span class="badge" :class="o.type === 'lab' ? 'badge-info' : 'badge-accent'">{{ o.type === 'lab' ? '检验' : '影像' }}</span></td>
              <td class="time-cell">{{ formatTime(o.createdAt) }}</td>
              <td class="notes-cell">{{ o.notes || '—' }}</td>
              <td>
                <router-link v-if="o.status === 'pending'" :to="'/orders/' + o.id + '/result'" class="btn btn-sm btn-primary">录入结果</router-link>
                <span v-else class="done-label">已录入</span>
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
import { useDoctorOrder } from '@/composables/useDoctorOrder'
import type { ExamDoctorOrder, LabDoctorOrder } from '@/types'

const { fetchExamDoctorOrders, fetchLabDoctorOrders } = useDoctorOrder()

interface OrderItem {
  id: number
  patientName: string
  category: string
  type: 'lab' | 'imaging'
  status: string
  createdAt: string
  notes: string
}

const orders = ref<OrderItem[]>([])
const loading = ref(false)

const activeTab = ref('pending')

const tabs = [
  { key: 'pending', label: '待录入' },
  { key: 'completed', label: '已录入' },
  { key: 'all', label: '全部' },
]

const filteredOrders = computed(() => {
  let list = orders.value
  if (activeTab.value !== 'all') {
    list = list.filter(o => o.status === activeTab.value)
  }
  return list
})

function normalizeStatus(s: string): string {
  if (s === 'PENDING' || s === 'PROCESSING') return 'pending'
  if (s === 'COMPLETED') return 'completed'
  return s
}

async function loadOrders() {
  loading.value = true
  try {
    const [examOrders, labOrders] = await Promise.all([
      fetchExamDoctorOrders().catch(() => [] as ExamDoctorOrder[]),
      fetchLabDoctorOrders().catch(() => [] as LabDoctorOrder[]),
    ])
    orders.value = [
      ...(examOrders || []).map((o: ExamDoctorOrder) => ({
        id: o.orderId,
        patientName: o.patientName,
        category: o.examItemName,
        type: 'imaging' as const,
        status: normalizeStatus(o.status),
        createdAt: o.createdAt,
        notes: o.clinicalDiagnosis || '',
      })),
      ...(labOrders || []).map((o: LabDoctorOrder) => ({
        id: o.orderId,
        patientName: o.patientName,
        category: o.labItemName,
        type: 'lab' as const,
        status: normalizeStatus(o.status),
        createdAt: o.createdAt,
        notes: o.clinicalDiagnosis || '',
      })),
    ]
  } catch (e) {
    console.error('Failed to load orders', e)
  } finally {
    loading.value = false
  }
}

onMounted(loadOrders)

function formatTime(t: string): string {
  if (!t) return ''
  const d = new Date(t)
  return `${d.getMonth()+1}/${d.getDate()} ${String(d.getHours()).padStart(2,'0')}:${String(d.getMinutes()).padStart(2,'0')}`
}
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.filter-tabs { display: flex; gap: 4px; }
.filter-tab { padding: 5px 14px; border-radius: 999px; font: 500 12px/1 var(--font-body); border: 1px solid var(--border); background: transparent; color: var(--muted); cursor: pointer; transition: all 0.15s; }
.filter-tab.active { background: var(--accent-soft); color: var(--accent); border-color: transparent; }
.filter-tab:hover:not(.active) { background: var(--fg-soft); }
.order-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
.time-cell { font: 400 12px/1.3 var(--font-mono, monospace); color: var(--muted); }
.notes-cell { font: 400 12px/1.3 var(--font-body); color: var(--muted); max-width: 120px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.done-label { font: 400 12px/1 var(--font-body); color: var(--muted); padding: 5px 12px; }
</style>
