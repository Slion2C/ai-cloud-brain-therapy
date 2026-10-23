<template>
  <div>
    <div class="content-header fade-in">
      <h2>实训学生</h2>
      <p>学生凭教师或管理员发放的邀请码自助注册。登录账号由学生自行设置，可使用便于记忆的匿名账号，不要求使用学号或编号；排行榜显示名可在学生端另行设置。禁用后学生无法登录实训。</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <el-input v-model="searchQuery" placeholder="搜索登录账号…" clearable style="width:200px" />
        <el-select v-model="inviteFilter" style="width:180px" aria-label="按场次筛选">
          <el-option value="all" label="全部场次" />
          <el-option v-for="label in inviteLabels" :key="label" :value="label" :label="label" />
        </el-select>
        <el-select v-model="statusFilter" style="width:120px" aria-label="按状态筛选">
          <el-option :value="'all'" label="全部状态" />
          <el-option :value="true" label="启用" />
          <el-option :value="false" label="禁用" />
        </el-select>
        <span class="record-count">共 {{ filtered.length }} 名学生</span>
      </div>

      <div class="table-wrapper">
        <el-table v-loading="loading" :data="filtered" stripe style="width:100%" empty-text="还没有学生注册">
          <el-table-column prop="doctorAccountId" label="ID" width="70" />
          <el-table-column prop="username" label="登录账号" width="140">
            <template #default="{ row }"><strong>{{ row.username }}</strong></template>
          </el-table-column>
          <el-table-column label="注册场次" min-width="160">
            <template #default="{ row }">{{ row.inviteLabel || '—' }}</template>
          </el-table-column>
          <el-table-column label="注册时间" width="160">
            <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
          </el-table-column>
          <el-table-column label="案例进度" width="140">
            <template #default="{ row }">已完成 {{ row.submittedCount }} / 已开始 {{ row.startedCount }}</template>
          </el-table-column>
          <el-table-column label="状态" width="80">
            <template #default="{ row }">
              <el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '启用' : '禁用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="100" fixed="right">
            <template #default="{ row }">
              <template v-if="canManage">
                <el-button v-if="row.enabled" size="small" type="warning" plain @click="toggleStatus(row)">禁用</el-button>
                <el-button v-else size="small" type="success" plain @click="toggleStatus(row)">启用</el-button>
              </template>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useTrainingStudents, type StudentAccount } from '@/composables/useTraining'
import { hasAdminPermission } from '@/auth/access'

const { students, loading, fetchStudents, toggleStudentStatus } = useTrainingStudents()
const searchQuery = ref('')
const inviteFilter = ref('all')
const statusFilter = ref<string | boolean>('all')
const canManage = hasAdminPermission('admin:training:manage', true)

onMounted(async () => {
  try { await fetchStudents() } catch (error) { ElMessage.error((error as Error).message || '学生列表加载失败') }
})

const inviteLabels = computed(() => [...new Set(students.value.map(s => s.inviteLabel).filter((l): l is string => !!l))])

const filtered = computed(() => {
  const q = searchQuery.value.trim().toLowerCase()
  return students.value.filter(s =>
    (!q || s.username.toLowerCase().includes(q))
    && (inviteFilter.value === 'all' || s.inviteLabel === inviteFilter.value)
    && (statusFilter.value === 'all' || s.enabled === statusFilter.value))
})

function formatTime(value: string | null) {
  return value ? value.replace('T', ' ').slice(0, 16) : '—'
}

async function toggleStatus(row: StudentAccount) {
  try {
    await toggleStudentStatus(row.doctorAccountId, !row.enabled)
    row.enabled = !row.enabled
    ElMessage.success(row.enabled ? '已启用该学生账号' : '已禁用该学生账号')
  } catch (error) { ElMessage.error((error as Error).message || '状态更新失败') }
}
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
</style>
