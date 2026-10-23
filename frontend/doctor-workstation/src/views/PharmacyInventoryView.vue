<template>
  <div>
    <div class="content-header fade-in">
      <h2>药库管理</h2>
      <p>药品库存查看与管理</p>
    </div>

    <div class="section-card mb-md">
      <div class="filter-bar">
        <div class="search-wrap">
          <svg class="search-icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14"><circle cx="7" cy="7" r="5"/><path d="M11 11l3.5 3.5"/></svg>
          <input type="text" class="search-input" v-model="searchQuery" placeholder="搜索药品名称…" />
        </div>
        <span class="inv-count">共 {{ filteredInventory.length }} 种药品</span>
      </div>
    </div>

    <div v-for="item in filteredInventory" :key="item.inventoryId" class="section-card mb-sm">
      <div class="inv-header">
        <div class="inv-info">
          <strong>{{ item.drugName }}</strong>
          <span class="inv-meta">{{ item.specification }}</span>
        </div>
        <div class="inv-stock" :class="{ low: item.stockQuantity <= 10, mid: item.stockQuantity > 10 && item.stockQuantity <= 50 }">
          <span class="inv-num">{{ item.stockQuantity }}</span>
          <span class="inv-unit">件</span>
        </div>
      </div>
      <div class="inv-footer">
        <span v-if="item.warning" class="inv-low-warn">库存不足（阈值: {{ item.warningThreshold }}）</span>
        <span class="inv-supplier">规格: {{ item.specification }}</span>
      </div>
    </div>

    <div v-if="!loading && filteredInventory.length === 0" class="state-box">
      <svg viewBox="0 0 24 24" width="36" height="36" fill="none" stroke="var(--muted)" stroke-width="1.5"><rect x="3" y="3" width="14" height="14" rx="2"/><path d="M3 9h14M9 3v14"/></svg>
      <h3>暂无匹配药品</h3>
      <p>尝试其他搜索关键词</p>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useDoctorPharmacy } from '@/composables/useDoctorPharmacy'

const { fetchPharmacyInventory } = useDoctorPharmacy()

const searchQuery = ref('')
const inventory = ref([])
const loading = ref(true)

onMounted(async () => {
  try {
    inventory.value = await fetchPharmacyInventory()
  } catch (e) {
    console.error('Failed to load inventory', e)
  } finally {
    loading.value = false
  }
})

const filteredInventory = computed(() => {
  if (!searchQuery.value) return inventory.value
  const q = searchQuery.value
  return inventory.value.filter(item => item.drugName.includes(q))
})
</script>

<style scoped>
.mb-md { margin-bottom: 16px; }
.mb-sm { margin-bottom: 8px; }

.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; flex-wrap: wrap; }
.search-wrap { position: relative; flex: 1; min-width: 200px; }
.search-icon { position: absolute; left: 10px; top: 50%; transform: translateY(-50%); color: var(--muted); pointer-events: none; }
.search-input { width: 100%; padding: 7px 10px 7px 30px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.4 var(--font-body); outline: none; background: var(--bg); }
.search-input:focus { border-color: var(--accent); }
.inv-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }

.inv-header { display: flex; justify-content: space-between; align-items: center; padding: 14px 20px; }
.inv-info { flex: 1; }
.inv-info strong { font: 500 14px/1.3 var(--font-body); display: block; }
.inv-meta { font: 400 11px/1 var(--font-body); color: var(--muted); margin-top: 2px; display: block; }
.inv-stock { text-align: center; padding: 8px 16px; border-radius: 8px; background: var(--bg); }
.inv-stock.low { background: var(--danger-soft); }
.inv-stock.mid { background: var(--warning-soft); }
.inv-num { font: 700 22px/1 var(--font-display); display: block; }
.inv-stock.low .inv-num { color: var(--danger); }
.inv-stock.mid .inv-num { color: var(--warning); }
.inv-unit { font: 400 11px/1 var(--font-body); color: var(--muted); display: block; margin-top: 2px; }
.inv-footer { padding: 0 20px 12px; display: flex; gap: 16px; font: 400 11px/1 var(--font-body); color: var(--muted); }
.inv-supplier { color: var(--muted); }
.inv-low-warn { color: var(--danger); font-weight: 500; }
</style>
