<template>
  <div>
    <div class="content-header fade-in">
      <h2>药库管理</h2>
      <p>查看药品库存、预警阈值，并支持药房管理员手工调整。</p>
    </div>

    <div class="section-card mb-md">
      <div class="filter-bar">
        <input v-model="searchQuery" type="text" class="search-input" placeholder="搜索药品名称或规格" />
        <button class="btn btn-secondary" :disabled="loading" @click="loadInventory">刷新</button>
        <span class="inv-count">共 {{ filteredInventory.length }} 种药品</span>
      </div>
    </div>

    <div v-if="error" class="state-box error-box">
      <h3>加载失败</h3>
      <p>{{ error }}</p>
    </div>

    <div v-for="item in filteredInventory" :key="item.inventoryId" class="section-card mb-sm">
      <div class="inv-header">
        <div class="inv-info">
          <strong>{{ item.drugName }}</strong>
          <span class="inv-meta">{{ item.specification }}</span>
        </div>
        <div class="inv-stock" :class="stockClass(item.stockStatus)">
          <span class="inv-num">{{ item.stockQuantity }}</span>
          <span class="inv-unit">库存</span>
        </div>
      </div>
      <div class="inv-footer">
        <span>预警阈值 {{ item.warningThreshold }}</span>
        <span>状态 {{ stockLabel(item.stockStatus) }}</span>
      </div>
      <div class="adjust-row">
        <input v-model.number="adjustForms[item.inventoryId].stockQuantity" class="form-control" type="number" min="0" />
        <input v-model.number="adjustForms[item.inventoryId].warningThreshold" class="form-control" type="number" min="0" />
        <input v-model="adjustForms[item.inventoryId].remark" class="form-control" placeholder="调整备注" />
        <button class="btn btn-primary" :disabled="submittingId === item.inventoryId" @click="adjustInventory(item.inventoryId)">
          {{ submittingId === item.inventoryId ? '保存中...' : '保存调整' }}
        </button>
      </div>
    </div>

    <div v-if="!loading && filteredInventory.length === 0" class="state-box">
      <h3>暂无匹配药品</h3>
      <p>请尝试其他搜索关键词。</p>
    </div>
  </div>
</template>

<script setup lang="ts">// @ts-nocheck
import { computed, onMounted, reactive, ref } from 'vue'
import { useDoctorPharmacy } from '@/composables/useDoctorPharmacy'
const { fetchPharmacyInventory, updatePharmacyInventory } = useDoctorPharmacy()

const searchQuery = ref('')
const inventory = ref([])
const loading = ref(false)
const submittingId = ref(null)
const error = ref('')
const adjustForms = reactive({})

const filteredInventory = computed(() => {
  const q = searchQuery.value.trim()
  if (!q) return inventory.value
  return inventory.value.filter(item => `${item.drugName} ${item.specification}`.includes(q))
})

async function loadInventory() {
  loading.value = true
  error.value = ''
  try {
    inventory.value = await fetchPharmacyInventory()
    inventory.value.forEach(item => {
      adjustForms[item.inventoryId] = {
        stockQuantity: item.stockQuantity,
        warningThreshold: item.warningThreshold,
        remark: '',
      }
    })
  } catch (err) {
    error.value = err.message || '库存加载失败'
  } finally {
    loading.value = false
  }
}

async function adjustInventory(inventoryId) {
  submittingId.value = inventoryId
  error.value = ''
  try {
    await updatePharmacyInventory({
      inventoryId,
      stockQuantity: adjustForms[inventoryId].stockQuantity,
      warningThreshold: adjustForms[inventoryId].warningThreshold,
      remark: adjustForms[inventoryId].remark || '药房库存调整',
    })
    await loadInventory()
  } catch (err) {
    error.value = err.message || '库存调整失败'
  } finally {
    submittingId.value = null
  }
}

function stockClass(status) {
  return { LOW: 'low', WARNING: 'mid' }[status] || ''
}

function stockLabel(status) {
  return { LOW: '库存不足', WARNING: '库存预警', NORMAL: '正常' }[status] || '正常'
}

onMounted(loadInventory)
</script>

<style scoped>
.mb-md { margin-bottom: 16px; }
.mb-sm { margin-bottom: 8px; }
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; flex-wrap: wrap; }
.search-input { flex: 1; min-width: 220px; padding: 8px 12px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.4 var(--font-body); outline: none; background: var(--bg); }
.search-input:focus { border-color: var(--accent); }
.inv-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
.error-box { border-color: var(--danger-soft); }
.inv-header { display: flex; justify-content: space-between; align-items: center; padding: 14px 20px; }
.inv-info { flex: 1; }
.inv-info strong { font: 500 14px/1.3 var(--font-body); display: block; }
.inv-meta { font: 400 12px/1 var(--font-body); color: var(--muted); margin-top: 4px; display: block; }
.inv-stock { text-align: center; padding: 8px 16px; border-radius: 8px; background: var(--bg); }
.inv-stock.low { background: var(--danger-soft); }
.inv-stock.mid { background: var(--warning-soft); }
.inv-num { font: 700 22px/1 var(--font-display); display: block; }
.inv-stock.low .inv-num { color: var(--danger); }
.inv-stock.mid .inv-num { color: var(--warning); }
.inv-unit { font: 400 11px/1 var(--font-body); color: var(--muted); display: block; margin-top: 2px; }
.inv-footer { padding: 0 20px 12px; display: flex; gap: 16px; font: 400 12px/1 var(--font-body); color: var(--muted); }
.adjust-row { display: grid; grid-template-columns: 120px 120px 1fr auto; gap: 10px; padding: 0 20px 14px; align-items: center; }
</style>
