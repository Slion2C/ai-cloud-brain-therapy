<template>
  <div>
    <div class="content-header fade-in">
      <h2>药品管理</h2>
      <p>管理医院药品目录与库存信息。剂量、禁忌和相互作用在 <router-link to="/drugs/knowledge">处方审核药品知识</router-link> 中由药师维护。</p>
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
          <el-table-column prop="specification" label="规格" width="140" />
          <el-table-column prop="stockQuantity" label="库存" width="70" />
          <el-table-column prop="warningThreshold" label="预警阈值" width="100" />
          <el-table-column label="库存提醒" width="120"><template #default="{ row }"><el-tag v-if="row.enabled && row.warningThreshold != null && row.stockQuantity <= row.warningThreshold" type="warning">需核查补货</el-tag><span v-else>—</span></template></el-table-column>
          <el-table-column label="状态" width="80">
            <template #default="{ row }">
              <el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '在售' : '停用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="180" fixed="right">
            <template #default="{ row }">
              <el-button size="small" @click="openEditModal(row)">编辑</el-button>
              <el-button v-if="row.enabled" size="small" type="warning" plain @click="toggleDrugStatus(row)">停用</el-button>
              <el-button v-else size="small" type="success" plain @click="toggleDrugStatus(row)">启用</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <AnalysisPanel :scope="analysisScope" />

    <el-dialog v-model="modalOpen" :title="editingDrug ? '编辑药品' : '新增药品'" width="600px">
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="药品名称" required>
              <el-input v-model="form.drugName" placeholder="药品名称" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="规格">
              <el-input v-model="form.specification" placeholder="如：0.25g*12片" />
            </el-form-item>
          </el-col>
        </el-row>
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
import { ElMessage } from 'element-plus'
import AnalysisPanel from '@/components/AnalysisPanel.vue'
import { defaultScope } from '@/api/intelligence'
import { useDrugs } from '@/composables/useDrugs'

const analysisScope = defaultScope('DRUGS')
const { items, fetch, save, toggleStatus } = useDrugs()
onMounted(() => fetch())

const searchQuery = ref('')
const statusFilter = ref('all')
const modalOpen = ref(false)
const editingDrug = ref<any>(null)

const form = ref({ drugName: '', specification: '' })

const filteredDrugs = computed(() => {
  return items.value.filter((d: any) => {
    if (searchQuery.value && !d.drugName.includes(searchQuery.value)) return false
    if (statusFilter.value !== 'all' && d.enabled !== statusFilter.value) return false
    return true
  })
})

function openAddModal() {
  editingDrug.value = null
  form.value = { drugName: '', specification: '' }
  modalOpen.value = true
}

function openEditModal(drug: any) {
  editingDrug.value = drug
  form.value = { drugName: drug.drugName, specification: drug.specification }
  modalOpen.value = true
}

function closeModal() {
  modalOpen.value = false
  editingDrug.value = null
}

async function saveDrug() {
  if (!form.value.drugName) return
  try {
    const data: any = { ...form.value }
    if (editingDrug.value) {
      data.drugId = editingDrug.value.drugId
    }
    const editing = !!editingDrug.value
    const result = await save(data)
    if (result.code !== 200) throw new Error(result.message || '保存失败')
    await fetch()
    closeModal()
    ElMessage.success(editing ? '药品已更新' : '药品已创建')
  } catch {
    ElMessage.error('保存失败')
  }
}

function toggleDrugStatus(drug: any) {
  const newEnabled = !drug.enabled
  toggleStatus({ drugId: drug.drugId, enabled: newEnabled }).then(() => {
    drug.enabled = newEnabled
    ElMessage.success(`药品已${newEnabled ? '启用' : '停用'}`)
  }).catch((err: any) => {
    ElMessage.error(err.message || '操作失败')
  })
}
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
</style>
