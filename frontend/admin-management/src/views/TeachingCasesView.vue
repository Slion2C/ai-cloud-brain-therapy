<template>
  <div>
    <div class="content-header fade-in">
      <h2>实训案例</h2>
      <p>案例内容与答案键只在医生工作站可见。管理端可以下线有问题的已发布案例，下线原因会记入审计日志。</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <el-input v-model="searchQuery" placeholder="搜索编号或标题…" clearable style="width:220px" />
        <el-select v-model="statusFilter" style="width:130px" aria-label="按状态筛选">
          <el-option value="all" label="全部状态" />
          <el-option v-for="(label, key) in statusLabels" :key="key" :value="key" :label="label" />
        </el-select>
        <el-select v-model="typeFilter" style="width:150px" aria-label="按类型筛选">
          <el-option value="all" label="全部类型" />
          <el-option v-for="(label, key) in typeLabels" :key="key" :value="key" :label="label" />
        </el-select>
        <span class="record-count">共 {{ filtered.length }} 个案例</span>
      </div>

      <div class="table-wrapper">
        <el-table v-loading="loading" :data="filtered" stripe style="width:100%" empty-text="还没有实训案例">
          <el-table-column prop="caseCode" label="编号" width="150" />
          <el-table-column prop="title" label="标题" min-width="180">
            <template #default="{ row }"><strong>{{ row.title }}</strong></template>
          </el-table-column>
          <el-table-column label="类型" width="110">
            <template #default="{ row }">{{ typeLabels[row.caseType as keyof typeof typeLabels] || row.caseType }}</template>
          </el-table-column>
          <el-table-column label="数据来源" width="110">
            <template #default="{ row }">{{ provenanceLabels[row.provenanceType] || row.provenanceType || '—' }}</template>
          </el-table-column>
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag :type="statusTag[row.status as keyof typeof statusTag]" size="small">{{ statusLabels[row.status as keyof typeof statusLabels] }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="创建人" width="100">
            <template #default="{ row }">{{ row.createdByName || '—' }}</template>
          </el-table-column>
          <el-table-column label="隐私确认" min-width="160">
            <template #default="{ row }">
              <span v-if="row.privacyConfirmedAt">{{ row.privacyConfirmedByName || '—' }} · {{ formatTime(row.privacyConfirmedAt) }}</span>
              <span v-else class="muted">未确认</span>
            </template>
          </el-table-column>
          <el-table-column label="发布时间" width="140">
            <template #default="{ row }">{{ formatTime(row.publishedAt) }}</template>
          </el-table-column>
          <el-table-column label="作答" width="120">
            <template #default="{ row }">{{ row.submittedCount }} / {{ row.startedCount }}</template>
          </el-table-column>
          <el-table-column label="操作" width="90" fixed="right">
            <template #default="{ row }">
              <el-button v-if="canManage && row.status === 'PUBLISHED'" size="small" type="danger" plain @click="openRetire(row)">下线</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="retireOpen" title="下线案例" width="460px">
      <p class="dialog-note">下线后学生不能再开始这个案例，已有作答记录保留。案例：<strong>{{ retiring?.title }}</strong></p>
      <el-form label-position="top">
        <el-form-item label="下线原因" required>
          <el-input v-model="retireReason" type="textarea" :rows="3" maxlength="500" show-word-limit placeholder="例如：答案键有误，待带教医生修订" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="retireOpen = false">取消</el-button>
        <el-button type="danger" :loading="submitting" :disabled="!retireReason.trim()" @click="confirmRetire">确认下线</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useTrainingCases, type TrainingCase } from '@/composables/useTraining'
import { hasAdminPermission } from '@/auth/access'

const statusLabels = { DRAFT: '草稿', PUBLISHED: '已发布', RETIRED: '已下线' } as const
const statusTag = { DRAFT: 'info', PUBLISHED: 'success', RETIRED: 'warning' } as const
const typeLabels = { EXAM_FINDINGS: '单检查判读', STAGED: '分阶段病例' } as const
const provenanceLabels: Record<string, string> = { FICTIONAL: '虚构', PUBLIC_DATASET: '公开数据集', AUTHORIZED_DEIDENTIFIED: '授权脱敏' }

const { cases, loading, fetchCases, retireCase } = useTrainingCases()
const canManage = hasAdminPermission('admin:training:manage', true)
const searchQuery = ref('')
const statusFilter = ref('all')
const typeFilter = ref('all')
const retireOpen = ref(false)
const retiring = ref<TrainingCase | null>(null)
const retireReason = ref('')
const submitting = ref(false)

onMounted(load)

async function load() {
  try { await fetchCases() } catch (e) { ElMessage.error((e as Error).message || '案例列表加载失败') }
}

const filtered = computed(() => {
  const q = searchQuery.value.trim().toLowerCase()
  return cases.value.filter(c =>
    (!q || c.caseCode.toLowerCase().includes(q) || c.title.toLowerCase().includes(q))
    && (statusFilter.value === 'all' || c.status === statusFilter.value)
    && (typeFilter.value === 'all' || c.caseType === typeFilter.value))
})

function formatTime(value: string | null) {
  return value ? value.replace('T', ' ').slice(0, 16) : '—'
}

function openRetire(row: TrainingCase) {
  retiring.value = row
  retireReason.value = ''
  retireOpen.value = true
}

async function confirmRetire() {
  if (!retiring.value) return
  submitting.value = true
  try {
    await retireCase(retiring.value.id, retireReason.value.trim())
    retiring.value.status = 'RETIRED'
    retireOpen.value = false
    ElMessage.success('案例已下线')
  } catch (e) { ElMessage.error((e as Error).message || '下线失败') } finally { submitting.value = false }
}
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
.muted { color: var(--muted); }
.dialog-note { margin-bottom: 12px; color: var(--muted); font-size: 13px; }
</style>
