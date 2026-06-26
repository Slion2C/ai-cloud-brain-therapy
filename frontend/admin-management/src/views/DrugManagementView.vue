<template>
  <div>
    <div class="content-header fade-in">
      <h2>药品管理</h2>
      <p>管理医院药品目录与库存信息</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <el-input v-model="searchQuery" placeholder="搜索药品名称…" clearable style="width:240px" />
        <el-select v-model="statusFilter" style="width:130px">
          <el-option value="all" label="全部状态" />
          <el-option :value="true" label="在售" />
          <el-option :value="false" label="停用" />
        </el-select>
        <span class="record-count">共 {{ filteredDrugs.length }} 种药品</span>
        <el-button type="primary" size="small" @click="openAddModal">+ 新增药品</el-button>
      </div>

      <div class="table-wrapper">
        <el-table :data="filteredDrugs" stripe style="width:100%">
          <el-table-column prop="drugName" label="药品名称" width="200">
            <template #default="{ row }"><strong>{{ row.drugName }}</strong></template>
          </el-table-column>
          <el-table-column prop="category" label="分类" width="120" />
          <el-table-column prop="specification" label="规格" width="140" />
          <el-table-column label="价格" width="80">
            <template #default="{ row }">￥{{ row.price }}</template>
          </el-table-column>
          <el-table-column prop="stockQuantity" label="库存" width="70" />
          <el-table-column prop="manufacturer" label="生产商" min-width="160" />
          <el-table-column label="状态" width="80">
            <template #default="{ row }">
              <el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '在售' : '停用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="120" fixed="right">
            <template #default="{ row }">
              <el-button size="small" @click="openEditModal(row)">编辑</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="modalOpen" :title="editingDrug ? '编辑药品' : '新增药品'" width="600px">
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="药品名称" required>
              <el-input v-model="form.drugName" placeholder="药品名称" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="分类">
              <el-input v-model="form.category" placeholder="如：抗生素" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="规格">
              <el-input v-model="form.specification" placeholder="如：0.25g*12片" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="价格">
              <el-input-number v-model="form.price" :min="0" :precision="2" style="width:100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="生产商">
          <el-input v-model="form.manufacturer" placeholder="生产厂家" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="closeModal">取消</el-button>
        <el-button type="primary" @click="saveDrug">{{ editingDrug ? '保存' : '创建' }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useDrugs } from '@/composables/useDrugs'

const { items, fetch } = useDrugs()
onMounted(() => fetch())

const searchQuery = ref('')
const statusFilter = ref('all')
const modalOpen = ref(false)
const editingDrug = ref<any>(null)

const form = ref({ drugName: '', category: '', specification: '', manufacturer: '', price: 0 })

const filteredDrugs = computed(() => {
  return items.value.filter((d: any) => {
    if (searchQuery.value && !d.drugName.includes(searchQuery.value)) return false
    if (statusFilter.value !== 'all' && d.enabled !== statusFilter.value) return false
    return true
  })
})

function openAddModal() {
  editingDrug.value = null
  form.value = { drugName: '', category: '', specification: '', manufacturer: '', price: 0 }
  modalOpen.value = true
}

function openEditModal(drug: any) {
  editingDrug.value = drug
  form.value = { drugName: drug.drugName, category: drug.category, specification: drug.specification, manufacturer: drug.manufacturer, price: drug.price }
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
    items.value.unshift({ drugId: 'drug-' + Date.now(), ...form.value, stockQuantity: 0, enabled: true })
  }
  closeModal()
}
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
</style>
