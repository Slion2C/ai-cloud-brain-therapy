<template>
  <div>
    <div class="content-header fade-in">
      <h2>场次与邀请码</h2>
      <p>学生凭邀请码自助注册。明文邀请码只在新建时显示一次，系统只保存哈希；遗失后请停用并重新生成。</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <el-select v-model="sourceFilter" style="width:150px" aria-label="按创建来源筛选">
          <el-option value="all" label="全部来源" />
          <el-option value="DOCTOR" label="带教医生创建" />
          <el-option value="ADMIN" label="管理端创建" />
        </el-select>
        <span class="record-count">共 {{ filtered.length }} 个场次</span>
        <el-button v-if="canManage" type="primary" @click="openCreate">新建场次</el-button>
      </div>

      <div class="table-wrapper">
        <el-table v-loading="loading" :data="filtered" stripe style="width:100%" empty-text="还没有场次">
          <el-table-column prop="label" label="场次" min-width="180">
            <template #default="{ row }"><strong>{{ row.label }}</strong></template>
          </el-table-column>
          <el-table-column label="名额" width="110">
            <template #default="{ row }">{{ row.usedCount }} / {{ row.maxUses }}</template>
          </el-table-column>
          <el-table-column label="有效期至" width="150">
            <template #default="{ row }">{{ formatTime(row.expiresAt) }}</template>
          </el-table-column>
          <el-table-column label="来源" width="100">
            <template #default="{ row }">{{ row.creatorType === 'ADMIN' ? '管理端' : '带教医生' }}</template>
          </el-table-column>
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag :type="stateOf(row).tag" size="small">{{ stateOf(row).label }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="150">
            <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="160" fixed="right">
            <template #default="{ row }">
              <template v-if="canManage">
                <el-button size="small" plain @click="openExtend(row)">调整</el-button>
                <el-button v-if="row.enabled" size="small" type="warning" plain @click="setEnabled(row, false)">停用</el-button>
                <el-button v-else size="small" type="success" plain @click="setEnabled(row, true)">启用</el-button>
              </template>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="formOpen" :title="editing ? '调整场次' : '新建场次'" width="460px" @closed="clearCreatedInvite">
      <template v-if="createdCode">
        <el-alert type="success" :closable="false" show-icon title="场次已创建，请现在复制注册链接或邀请码，关闭后明文无法再次查看。" />
        <div class="code-box" aria-live="polite">{{ createdCode }}</div>
        <el-button style="width:100%" @click="copyCode">复制邀请码</el-button>
        <div class="link-box">
          <div>{{ studentRegisterLink }}</div>
          <el-button style="width:100%;margin-top:8px" @click="copyStudentLink">复制学生注册链接</el-button>
        </div>
      </template>
      <el-form v-else label-position="top">
        <el-form-item label="场次名称" required>
          <el-input v-model="form.label" maxlength="64" placeholder="例如：2026 秋季影像实训" />
        </el-form-item>
        <el-form-item label="名额（1–500）" required>
          <el-input-number v-model="form.maxUses" :min="editing ? Math.max(1, editing.usedCount) : 1" :max="500" />
        </el-form-item>
        <el-form-item label="有效期至" required>
          <el-date-picker v-model="form.expiresAt" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" placeholder="选择时间" style="width:100%" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formOpen = false">{{ createdCode ? '关闭' : '取消' }}</el-button>
        <el-button v-if="!createdCode" type="primary" :loading="submitting" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useTrainingInvites, type TrainingInvite } from '@/composables/useTraining'
import { hasAdminPermission } from '@/auth/access'
import { buildStudentRegisterLink } from '@/config'

const { invites, loading, fetchInvites, createInvite, updateInvite } = useTrainingInvites()
const canManage = hasAdminPermission('admin:training:manage', true)
const sourceFilter = ref('all')
const formOpen = ref(false)
const editing = ref<TrainingInvite | null>(null)
const createdCode = ref('')
const studentRegisterLink = ref('')
const submitting = ref(false)
const form = reactive({ label: '', maxUses: 40, expiresAt: '' })

function clearCreatedInvite() {
  createdCode.value = ''
  studentRegisterLink.value = ''
}

onMounted(load)

async function load() {
  try { await fetchInvites() } catch (e) { ElMessage.error((e as Error).message || '场次列表加载失败') }
}

const filtered = computed(() => invites.value.filter(i => sourceFilter.value === 'all' || i.creatorType === sourceFilter.value))

function stateOf(row: TrainingInvite): { label: string; tag: 'success' | 'info' | 'warning' } {
  if (!row.enabled) return { label: '已停用', tag: 'info' }
  if (new Date(row.expiresAt).getTime() <= Date.now()) return { label: '已过期', tag: 'warning' }
  if (row.usedCount >= row.maxUses) return { label: '已满', tag: 'warning' }
  return { label: '可用', tag: 'success' }
}

function formatTime(value: string | null) {
  return value ? value.replace('T', ' ').slice(0, 16) : '—'
}

function defaultExpiry() {
  const d = new Date(Date.now() + 30 * 86400000)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T23:59:00`
}

function openCreate() {
  editing.value = null
  createdCode.value = ''
  studentRegisterLink.value = ''
  Object.assign(form, { label: '', maxUses: 40, expiresAt: defaultExpiry() })
  formOpen.value = true
}

function openExtend(row: TrainingInvite) {
  editing.value = row
  createdCode.value = ''
  studentRegisterLink.value = ''
  Object.assign(form, { label: row.label, maxUses: row.maxUses, expiresAt: row.expiresAt.slice(0, 19) })
  formOpen.value = true
}

async function submit() {
  if (!form.label.trim() || !form.expiresAt) { ElMessage.warning('请填写场次名称和有效期'); return }
  submitting.value = true
  try {
    if (editing.value) {
      await updateInvite(editing.value.id, { label: form.label.trim(), maxUses: form.maxUses, expiresAt: form.expiresAt })
      formOpen.value = false
      ElMessage.success('场次已更新')
    } else {
      const created = await createInvite({ label: form.label.trim(), maxUses: form.maxUses, expiresAt: form.expiresAt })
      createdCode.value = created.code || ''
      studentRegisterLink.value = created.code ? buildStudentRegisterLink(created.code) : ''
    }
    await load()
  } catch (e) { ElMessage.error((e as Error).message || '保存失败') } finally { submitting.value = false }
}

async function setEnabled(row: TrainingInvite, enabled: boolean) {
  try {
    await updateInvite(row.id, { enabled })
    row.enabled = enabled
    ElMessage.success(enabled ? '场次已启用' : '场次已停用，邀请码不能再注册')
  } catch (e) { ElMessage.error((e as Error).message || '状态更新失败') }
}

async function copyCode() {
  try { await navigator.clipboard.writeText(createdCode.value); ElMessage.success('已复制') } catch { ElMessage.warning('无法访问剪贴板，请手动复制') }
}

async function copyStudentLink() {
  try { await navigator.clipboard.writeText(studentRegisterLink.value); ElMessage.success('学生注册链接已复制') } catch { ElMessage.warning('无法访问剪贴板，请手动复制') }
}
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
.code-box { margin: 16px 0; padding: 14px; border: 1px dashed var(--accent); border-radius: 8px; text-align: center; font: 600 22px/1.2 var(--font-mono, monospace); letter-spacing: .12em; user-select: all; }
.link-box { margin-top: 12px; padding: 10px; border-radius: 8px; background: var(--surface-muted, #f7faf8); color: var(--muted); font: 12px/1.5 var(--font-mono, monospace); overflow-wrap: anywhere; }
</style>
