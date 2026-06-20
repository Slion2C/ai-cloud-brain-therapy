<template>
  <div>
    <div class="content-header fade-in">
      <h2>药品管理</h2>
      <p>管理全院药品信息、用法用量与库存数量</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <div class="search-wrap">
          <svg class="search-icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14"><circle cx="7" cy="7" r="5"/><path d="M11 11l3.5 3.5"/></svg>
          <input type="text" class="search-input" v-model="searchQuery" placeholder="搜索药品名称…" />
        </div>
        <select class="form-control filter-select" v-model="stockFilter">
          <option value="all">全部库存</option>
          <option value="normal">库存正常（&gt;10）</option>
          <option value="low">库存不足（≤10）</option>
        </select>
        <span class="record-count">共 {{ filteredDrugs.length }} 种药品</span>
        <button class="btn btn-primary btn-sm" @click="openAddModal">+ 新增药品</button>
      </div>

      <div class="table-wrapper">
        <table>
          <thead>
            <tr>
              <th>药品 ID</th>
              <th>药品名称</th>
              <th>规格</th>
              <th>用法</th>
              <th>禁忌</th>
              <th>注意事项</th>
              <th>库存数量</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="drug in filteredDrugs" :key="drug.id">
              <td>{{ drug.id }}</td>
              <td><strong>{{ drug.name }}</strong></td>
              <td>{{ drug.spec }}</td>
              <td class="truncate" :title="drug.usage" style="max-width:160px;">{{ drug.usage }}</td>
              <td class="truncate" :title="drug.taboo" style="max-width:130px;">{{ drug.taboo }}</td>
              <td class="truncate" :title="drug.note" style="max-width:130px;">{{ drug.note }}</td>
              <td>
                <div class="stock-cell" :class="stockStatusClass(drug.stock)">
                  <span class="stock-num">{{ drug.stock }}</span>
                  <span class="stock-unit">{{ drug.unit }}</span>
                  <span class="stock-label">{{ stockStatusLabel(drug.stock) }}</span>
                </div>
              </td>
              <td>
                <div class="table-actions">
                  <button class="btn btn-sm btn-ghost" @click="openEditModal(drug)">编辑</button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>

    <!-- Add/Edit Modal -->
    <div class="modal-overlay" :class="modalOpen ? 'open' : ''" @click.self="closeModal">
      <div class="modal">
        <div class="modal-header">
          <h3>{{ editingDrug ? '编辑药品' : '新增药品' }}</h3>
          <button class="modal-close" @click="closeModal">&times;</button>
        </div>
        <div class="modal-body">
          <div class="form-group">
            <label class="required">药品名称</label>
            <input type="text" class="form-control" v-model="form.name" placeholder="如：甘露醇注射液" />
          </div>
          <div class="form-row">
            <div class="form-group">
              <label>规格</label>
              <input type="text" class="form-control" v-model="form.spec" placeholder="如：250ml:50g" />
            </div>
            <div class="form-group">
              <label>库存数量</label>
              <input type="number" class="form-control" v-model.number="form.stock" min="0" placeholder="当前库存量" />
            </div>
          </div>
          <div class="form-row">
            <div class="form-group">
              <label>计量单位</label>
              <select class="form-control" v-model="form.unit">
                <option value="瓶">瓶</option>
                <option value="支">支</option>
                <option value="盒">盒</option>
                <option value="袋">袋</option>
                <option value="片">片</option>
              </select>
            </div>
            <div class="form-group">
              <label>&nbsp;</label>
              <div class="stock-hint">
                <span class="badge badge-success">＞10 库存正常</span>
                <span class="badge badge-danger">≤10 库存不足</span>
              </div>
            </div>
          </div>
          <div class="form-group">
            <label>用法</label>
            <textarea class="form-control" v-model="form.usage" placeholder="如：静脉滴注，按病情调整剂量" rows="2"></textarea>
          </div>
          <div class="form-group">
            <label>禁忌</label>
            <textarea class="form-control" v-model="form.taboo" placeholder="禁忌症" rows="2"></textarea>
          </div>
          <div class="form-group">
            <label>注意事项</label>
            <textarea class="form-control" v-model="form.note" placeholder="注意事项" rows="2"></textarea>
          </div>
        </div>
        <div class="modal-footer">
          <button class="btn btn-secondary" @click="closeModal">取消</button>
          <button class="btn btn-primary" @click="saveDrug">{{ editingDrug ? '保存' : '创建' }}</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed } from 'vue'
import { mockDrugs } from '@/data/mockData'

const LOW_STOCK_THRESHOLD = 10
const searchQuery = ref('')
const stockFilter = ref('all')
const modalOpen = ref(false)
const editingDrug = ref(null)

const form = ref({ name: '', spec: '', usage: '', taboo: '', note: '', stock: 0, unit: '盒' })

function stockStatusClass(stock: any) {
  return stock <= LOW_STOCK_THRESHOLD ? 'low' : 'normal'
}

function stockStatusLabel(stock: any) {
  return stock <= LOW_STOCK_THRESHOLD ? '库存不足' : '库存正常'
}

const filteredDrugs = computed(() => {
  return mockDrugs.filter((d: any) => {
    if (searchQuery.value && !d.name.includes(searchQuery.value)) return false
    if (stockFilter.value === 'normal' && d.stock <= LOW_STOCK_THRESHOLD) return false
    if (stockFilter.value === 'low' && d.stock > LOW_STOCK_THRESHOLD) return false
    return true
  })
})

function openAddModal() {
  editingDrug.value = null
  form.value = { name: '', spec: '', usage: '', taboo: '', note: '', stock: 0, unit: '盒' }
  modalOpen.value = true
}

function openEditModal(drug: any) {
  editingDrug.value = drug
  form.value = {
    name: drug.name, spec: drug.spec, usage: drug.usage,
    taboo: drug.taboo, note: drug.note, stock: drug.stock, unit: drug.unit,
  }
  modalOpen.value = true
}

function closeModal() {
  modalOpen.value = false
  editingDrug.value = null
}

function saveDrug() {
  if (!form.value.name) return
  if (editingDrug.value) {
    Object.assign(editingDrug.value, form.value)
  } else {
    // @ts-expect-error spread type mismatch
    mockDrugs.unshift({
      id: 'drug-' + String(mockDrugs.length + 1).padStart(3, '0'),
      ...form.value,
    })
  }
  closeModal()
}
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.search-wrap { position: relative; flex: 1; min-width: 180px; }
.search-icon { position: absolute; left: 12px; top: 50%; transform: translateY(-50%); color: var(--muted); pointer-events: none; }
.search-input { width: 100%; padding: 8px 12px 8px 34px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.4 var(--font-body); outline: none; background: var(--bg); }
.search-input:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.filter-select { width: auto; min-width: 130px; padding: 7px 28px 7px 10px; font-size: 13px; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
.table-actions { display: flex; gap: 4px; }

/* Stock cell */
.stock-cell { display: flex; align-items: baseline; gap: 4px; flex-wrap: wrap; }
.stock-num { font: 700 16px/1 var(--font-display); }
.stock-unit { font: 400 11px/1 var(--font-body); color: var(--muted); }
.stock-label { font: 500 11px/1; padding: 2px 6px; border-radius: 4px; }
.stock-cell.normal .stock-num { color: var(--success); }
.stock-cell.normal .stock-label { color: var(--success); background: var(--success-soft); }
.stock-cell.low .stock-num { color: var(--danger); }
.stock-cell.low .stock-label { color: var(--danger); background: var(--danger-soft); }

.stock-hint { display: flex; gap: 6px; align-items: center; padding-top: 4px; }
</style>
