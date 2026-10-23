<template>
  <div>
    <div class="page-header">
      <div>
        <h2>检验危急值规则</h2>
        <p class="hint">
          阈值由检验科依据本院危急值管理制度录入，系统不预置数值，也不由 AI 生成。检验医生提交结果时逐项比对：
          只比对已核对、单位与规则一致的数值指标，单位不同不换算。命中后通知开单医生，由开单医生在医生工作站确认处置。
        </p>
      </div>
      <span class="header-actions">
        <router-link to="/lab-items" class="el-button el-button--default">返回检验项目</router-link>
        <el-button type="primary" @click="openAdd">新增规则</el-button>
      </span>
    </div>

    <el-alert v-if="!loading && !rules.length" type="warning" :closable="false" show-icon
      title="尚未配置任何危急值规则，检验结果不会触发危急值提醒。请检验科按本院制度录入。" />
    <p v-if="error" class="error" role="alert">{{ error }}</p>

    <el-table v-if="rules.length" :data="rules" stripe style="width:100%" v-loading="loading">
      <el-table-column label="检验类型" width="110"><template #default="{ row }">{{ row.profileCode ? PROFILE_LABEL[row.profileCode] || row.profileCode : '不限' }}</template></el-table-column>
      <el-table-column label="指标" min-width="140"><template #default="{ row }">{{ row.indicatorCode || '' }} {{ row.indicatorName || '' }}</template></el-table-column>
      <el-table-column prop="unit" label="单位" width="100" />
      <el-table-column label="危急值下限（≤）" width="130"><template #default="{ row }">{{ row.criticalLow ?? '—' }}</template></el-table-column>
      <el-table-column label="危急值上限（≥）" width="130"><template #default="{ row }">{{ row.criticalHigh ?? '—' }}</template></el-table-column>
      <el-table-column label="适用人群" width="140"><template #default="{ row }">{{ population(row) }}</template></el-table-column>
      <el-table-column prop="basis" label="制度依据" min-width="180" show-overflow-tooltip />
      <el-table-column label="状态" width="80"><template #default="{ row }"><el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '启用' : '停用' }}</el-tag></template></el-table-column>
      <el-table-column label="操作" width="90" fixed="right"><template #default="{ row }"><el-button size="small" @click="openEdit(row)">编辑</el-button></template></el-table-column>
    </el-table>

    <el-dialog v-model="dialogOpen" :title="form.id ? '编辑危急值规则' : '新增危急值规则'" width="560px">
      <el-form label-width="120px" @submit.prevent>
        <el-form-item label="检验类型">
          <el-select v-model="form.profileCode" clearable placeholder="不限（按指标名称匹配手工指标）" style="width:100%">
            <el-option v-for="(label, code) in PROFILE_LABEL" :key="code" :value="code" :label="label" />
          </el-select>
        </el-form-item>
        <el-form-item label="标准指标编码"><el-input v-model="form.indicatorCode" placeholder="如 GLU、WBC；与指标名称至少填一个" /></el-form-item>
        <el-form-item label="指标名称"><el-input v-model="form.indicatorName" placeholder="未映射编码的手工指标按名称匹配" /></el-form-item>
        <el-form-item label="单位" required><el-input v-model="form.unit" placeholder="须与报告单位完全一致" /></el-form-item>
        <el-form-item label="危急值下限（≤）"><el-input v-model="form.criticalLow" placeholder="留空表示无下限" /></el-form-item>
        <el-form-item label="危急值上限（≥）"><el-input v-model="form.criticalHigh" placeholder="留空表示无上限" /></el-form-item>
        <el-form-item label="适用年龄">
          <el-input v-model="form.ageMin" placeholder="最小" style="width:90px" /> <span class="sep">至</span>
          <el-input v-model="form.ageMax" placeholder="最大" style="width:90px" /> <span class="sep">岁，留空不限</span>
        </el-form-item>
        <el-form-item label="适用性别">
          <el-radio-group v-model="form.gender"><el-radio value="">不限</el-radio><el-radio value="男">男</el-radio><el-radio value="女">女</el-radio></el-radio-group>
        </el-form-item>
        <el-form-item label="制度依据" required><el-input v-model="form.basis" maxlength="255" placeholder="如 本院检验危急值管理制度（2026 版）第 3 条" /></el-form-item>
        <el-form-item label="启用"><el-switch v-model="form.enabled" /></el-form-item>
      </el-form>
      <p v-if="formError" class="error" role="alert">{{ formError }}</p>
      <template #footer>
        <el-button @click="dialogOpen = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { get, post } from '@/api/client'

interface CriticalRule {
  id: number | null; profileCode: string | null; indicatorCode: string | null; indicatorName: string | null; unit: string
  criticalLow: number | null; criticalHigh: number | null; ageMin: number | null; ageMax: number | null; gender: string | null
  basis: string; enabled: boolean; updatedAt?: string
}
const PROFILE_LABEL: Record<string, string> = { CBC: '血常规', URINALYSIS: '尿常规', LIVER_FUNCTION: '肝功能', RENAL_FUNCTION: '肾功能', GLUCOSE: '血糖' }

const rules = ref<CriticalRule[]>([])
const loading = ref(false), error = ref(''), dialogOpen = ref(false), saving = ref(false), formError = ref('')
const empty = () => ({ id: null as number | null, profileCode: '', indicatorCode: '', indicatorName: '', unit: '', criticalLow: '', criticalHigh: '',
  ageMin: '', ageMax: '', gender: '', basis: '', enabled: true })
const form = reactive(empty())

function population(r: CriticalRule) {
  const age = r.ageMin != null || r.ageMax != null ? `${r.ageMin ?? 0}–${r.ageMax ?? '∞'} 岁` : ''
  return [age, r.gender || ''].filter(Boolean).join(' · ') || '不限'
}
/** Empty input means "no limit"; anything else must be a plain number. */
function num(v: string | number | null, label: string): number | null {
  const s = String(v ?? '').trim()
  if (!s) return null
  if (!/^-?\d+(\.\d+)?$/.test(s)) throw new Error(`${label}须为数字`)
  return Number(s)
}

async function load() {
  loading.value = true; error.value = ''
  try { const r = await get<CriticalRule[]>('/api/admin/lab-items/critical-rules'); rules.value = (r.data as CriticalRule[]) ?? [] }
  catch (e) { error.value = (e as Error).message } finally { loading.value = false }
}
function openAdd() { Object.assign(form, empty()); formError.value = ''; dialogOpen.value = true }
function openEdit(r: CriticalRule) {
  Object.assign(form, { ...r, profileCode: r.profileCode ?? '', indicatorCode: r.indicatorCode ?? '', indicatorName: r.indicatorName ?? '',
    criticalLow: r.criticalLow ?? '', criticalHigh: r.criticalHigh ?? '', ageMin: r.ageMin ?? '', ageMax: r.ageMax ?? '', gender: r.gender ?? '' })
  formError.value = ''; dialogOpen.value = true
}
async function save() {
  formError.value = ''
  try {
    const body = { id: form.id, profileCode: form.profileCode || null, indicatorCode: form.indicatorCode.trim() || null, indicatorName: form.indicatorName.trim() || null,
      unit: form.unit.trim(), criticalLow: num(form.criticalLow, '下限'), criticalHigh: num(form.criticalHigh, '上限'),
      ageMin: num(form.ageMin, '最小年龄'), ageMax: num(form.ageMax, '最大年龄'), gender: form.gender || null, basis: form.basis.trim(), enabled: form.enabled }
    saving.value = true
    await post('/api/admin/lab-items/critical-rules', body)
    dialogOpen.value = false
    await load()
  } catch (e) { formError.value = (e as Error).message } finally { saving.value = false }
}
onMounted(load)
</script>

<style scoped>
.page-header { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; margin-bottom: 16px; }
.page-header h2 { font: 600 18px/1.3 var(--font-heading, system-ui, sans-serif); margin: 0 0 6px; }
.hint { margin: 0; max-width: 720px; font-size: 13px; line-height: 1.6; color: var(--el-text-color-secondary, #606266); }
.header-actions { display: flex; gap: 8px; flex-shrink: 0; }
.header-actions a { text-decoration: none; }
.sep { margin: 0 6px; color: var(--el-text-color-secondary, #909399); font-size: 13px; }
.error { color: var(--el-color-danger, #c45656); margin: 8px 0 0; font-size: 13px; }
</style>
