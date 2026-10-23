<template>
  <div>
    <div class="page-header">
      <div>
        <h2>处方审核药品知识</h2>
        <p class="hint">
          由药师依据药品说明书和本院处方集录入，系统不预置剂量、禁忌或相互作用，也不由 AI 生成。处方审核先按这里的规则判断，
          不在库中的药品会在审核结果里注明“未核对”。修改内容后请重新确认审核状态。
        </p>
      </div>
      <router-link to="/drugs" class="el-button el-button--default">返回药品目录</router-link>
    </div>

    <el-alert v-if="!loading && !drugs.length" type="warning" :closable="false" show-icon
      title="药品知识库为空，处方审核目前只能检查过敏史字面匹配，剂量、禁忌和相互作用都未核对。" />
    <p v-if="error" class="error" role="alert">{{ error }}</p>

    <el-tabs v-model="tab">
      <el-tab-pane :label="`药品（${drugs.length}）`" name="drugs">
        <div class="bar"><el-button type="primary" @click="openDrug()">新增药品</el-button></div>
        <el-table :data="drugs" stripe v-loading="loading" style="width:100%">
          <el-table-column prop="genericName" label="通用名" min-width="120" />
          <el-table-column prop="drugClass" label="类别" width="110" />
          <el-table-column label="单次 / 每日上限" width="150"><template #default="{ row }">{{ dose(row) }}</template></el-table-column>
          <el-table-column prop="contraindications" label="禁忌" min-width="160" show-overflow-tooltip />
          <el-table-column prop="source" label="依据" min-width="160" show-overflow-tooltip />
          <el-table-column label="审核" width="130"><template #default="{ row }"><el-tag :type="row.reviewStatus === 'REVIEWED' ? 'success' : 'warning'" size="small">{{ REVIEW[row.reviewStatus] }}</el-tag><span v-if="row.reviewedBy" class="by">{{ row.reviewedBy }}</span></template></el-table-column>
          <el-table-column label="状态" width="70"><template #default="{ row }">{{ row.enabled ? '启用' : '停用' }}</template></el-table-column>
          <el-table-column label="操作" width="80" fixed="right"><template #default="{ row }"><el-button size="small" @click="openDrug(row)">编辑</el-button></template></el-table-column>
        </el-table>
      </el-tab-pane>
      <el-tab-pane :label="`相互作用（${interactions.length}）`" name="interactions">
        <div class="bar"><el-button type="primary" @click="openInteraction()">新增相互作用</el-button></div>
        <el-table :data="interactions" stripe v-loading="loading" style="width:100%">
          <el-table-column label="药品 / 类别" min-width="180"><template #default="{ row }">{{ row.subjectA }} + {{ row.subjectB }}</template></el-table-column>
          <el-table-column label="严重程度" width="100"><template #default="{ row }">{{ SEVERITY[row.severity] }}</template></el-table-column>
          <el-table-column prop="description" label="说明" min-width="200" show-overflow-tooltip />
          <el-table-column prop="source" label="依据" min-width="150" show-overflow-tooltip />
          <el-table-column label="审核" width="110"><template #default="{ row }"><el-tag :type="row.reviewStatus === 'REVIEWED' ? 'success' : 'warning'" size="small">{{ REVIEW[row.reviewStatus] }}</el-tag></template></el-table-column>
          <el-table-column label="操作" width="80" fixed="right"><template #default="{ row }"><el-button size="small" @click="openInteraction(row)">编辑</el-button></template></el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="drugOpen" :title="drug.id ? '编辑药品知识' : '新增药品知识'" width="640px">
      <el-form label-width="130px" @submit.prevent>
        <el-form-item label="通用名" required><el-input v-model="drug.genericName" /></el-form-item>
        <el-form-item label="别名 / 商品名"><el-input v-model="drug.aliases" placeholder="逗号分隔；处方药名包含任一名称即匹配" /></el-form-item>
        <el-form-item label="药物类别"><el-input v-model="drug.drugClass" placeholder="如 青霉素类；用于类别过敏和相互作用匹配" /></el-form-item>
        <el-form-item label="ATC / 医保编码"><el-input v-model="drug.atcCode" placeholder="ATC" style="width:48%" /> <el-input v-model="drug.nhsaCode" placeholder="国家医保编码" style="width:48%;margin-left:4%" /></el-form-item>
        <el-form-item label="剂量单位"><el-input v-model="drug.doseUnit" placeholder="如 mg；处方单位不同不比较" /></el-form-item>
        <el-form-item label="成人单次上限"><el-input v-model="drug.maxSingleDose" placeholder="留空不检查" /></el-form-item>
        <el-form-item label="成人每日上限"><el-input v-model="drug.maxDailyDose" placeholder="留空不检查" /></el-form-item>
        <el-form-item label="禁忌"><el-input v-model="drug.contraindications" type="textarea" :rows="2" placeholder="逐条以分号分隔，与诊断和过敏史文字匹配" /></el-form-item>
        <el-form-item label="妊娠 / 哺乳"><el-input v-model="drug.pregnancyNote" placeholder="妊娠期提示" style="width:48%" /> <el-input v-model="drug.lactationNote" placeholder="哺乳期提示" style="width:48%;margin-left:4%" /></el-form-item>
        <el-form-item label="肾 / 肝功能不全"><el-input v-model="drug.renalNote" placeholder="肾功能不全调整" style="width:48%" /> <el-input v-model="drug.hepaticNote" placeholder="肝功能不全调整" style="width:48%;margin-left:4%" /></el-form-item>
        <el-form-item label="儿童用药"><el-input v-model="drug.pediatricNote" /></el-form-item>
        <el-form-item label="依据" required><el-input v-model="drug.source" placeholder="如 药品说明书（厂家，修订日期）或本院处方集版本" /></el-form-item>
        <el-form-item label="审核状态">
          <el-radio-group v-model="drug.reviewStatus"><el-radio value="UNREVIEWED">未审核</el-radio><el-radio value="REVIEWED">已审核</el-radio><el-radio value="EXPIRED">待复审</el-radio></el-radio-group>
        </el-form-item>
        <el-form-item v-if="drug.reviewStatus === 'REVIEWED'" label="审核药师" required><el-input v-model="drug.reviewedBy" /></el-form-item>
        <el-form-item label="启用"><el-switch v-model="drug.enabled" /></el-form-item>
      </el-form>
      <p v-if="formError" class="error" role="alert">{{ formError }}</p>
      <template #footer><el-button @click="drugOpen = false">取消</el-button><el-button type="primary" :loading="saving" @click="saveDrug">保存</el-button></template>
    </el-dialog>

    <el-dialog v-model="interactionOpen" :title="interaction.id ? '编辑相互作用' : '新增相互作用'" width="560px">
      <el-form label-width="110px" @submit.prevent>
        <el-form-item label="药品或类别 A" required><el-input v-model="interaction.subjectA" placeholder="通用名或药物类别" /></el-form-item>
        <el-form-item label="药品或类别 B" required><el-input v-model="interaction.subjectB" placeholder="通用名或药物类别" /></el-form-item>
        <el-form-item label="严重程度" required>
          <el-radio-group v-model="interaction.severity"><el-radio value="HIGH">禁止合用</el-radio><el-radio value="MID">慎用需监测</el-radio><el-radio value="LOW">提示</el-radio></el-radio-group>
        </el-form-item>
        <el-form-item label="说明" required><el-input v-model="interaction.description" type="textarea" :rows="2" /></el-form-item>
        <el-form-item label="依据" required><el-input v-model="interaction.source" /></el-form-item>
        <el-form-item label="审核状态">
          <el-radio-group v-model="interaction.reviewStatus"><el-radio value="UNREVIEWED">未审核</el-radio><el-radio value="REVIEWED">已审核</el-radio><el-radio value="EXPIRED">待复审</el-radio></el-radio-group>
        </el-form-item>
        <el-form-item v-if="interaction.reviewStatus === 'REVIEWED'" label="审核药师" required><el-input v-model="interaction.reviewedBy" /></el-form-item>
        <el-form-item label="启用"><el-switch v-model="interaction.enabled" /></el-form-item>
      </el-form>
      <p v-if="formError" class="error" role="alert">{{ formError }}</p>
      <template #footer><el-button @click="interactionOpen = false">取消</el-button><el-button type="primary" :loading="saving" @click="saveInteraction">保存</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { get, post } from '@/api/client'

const REVIEW: Record<string, string> = { UNREVIEWED: '未审核', REVIEWED: '已审核', EXPIRED: '待复审' }
const SEVERITY: Record<string, string> = { HIGH: '禁止合用', MID: '慎用需监测', LOW: '提示' }
const tab = ref('drugs')
const drugs = ref<any[]>([]), interactions = ref<any[]>([])
const loading = ref(false), saving = ref(false), error = ref(''), formError = ref('')
const drugOpen = ref(false), interactionOpen = ref(false)
const emptyDrug = () => ({ id: null as number | null, genericName: '', aliases: '', drugClass: '', atcCode: '', nhsaCode: '', doseUnit: '', maxSingleDose: '', maxDailyDose: '',
  contraindications: '', pregnancyNote: '', lactationNote: '', renalNote: '', hepaticNote: '', pediatricNote: '', source: '', reviewStatus: 'UNREVIEWED', reviewedBy: '', enabled: true })
const emptyInteraction = () => ({ id: null as number | null, subjectA: '', subjectB: '', severity: 'MID', description: '', source: '', reviewStatus: 'UNREVIEWED', reviewedBy: '', enabled: true })
const drug = reactive(emptyDrug()), interaction = reactive(emptyInteraction())

function dose(r: any) {
  if (r.maxSingleDose == null && r.maxDailyDose == null) return '未设置'
  return `${r.maxSingleDose ?? '—'} / ${r.maxDailyDose ?? '—'} ${r.doseUnit || ''}`
}
function num(v: unknown, label: string): number | null {
  const s = String(v ?? '').trim()
  if (!s) return null
  if (!/^\d+(\.\d+)?$/.test(s)) throw new Error(`${label}须为正数`)
  return Number(s)
}
async function load() {
  loading.value = true; error.value = ''
  try {
    const [d, i] = await Promise.all([get<any[]>('/api/admin/drugs/knowledge'), get<any[]>('/api/admin/drugs/knowledge/interactions')])
    drugs.value = (d.data as any[]) ?? []; interactions.value = (i.data as any[]) ?? []
  } catch (e) { error.value = (e as Error).message } finally { loading.value = false }
}
function openDrug(row?: any) {
  Object.assign(drug, emptyDrug(), row ? Object.fromEntries(Object.entries(row).map(([k, v]) => [k, v ?? ''])) : {})
  if (row) drug.enabled = !!row.enabled
  formError.value = ''; drugOpen.value = true
}
function openInteraction(row?: any) {
  Object.assign(interaction, emptyInteraction(), row ? Object.fromEntries(Object.entries(row).map(([k, v]) => [k, v ?? ''])) : {})
  if (row) interaction.enabled = !!row.enabled
  formError.value = ''; interactionOpen.value = true
}
async function saveDrug() {
  formError.value = ''
  try {
    const body = { ...drug, maxSingleDose: num(drug.maxSingleDose, '单次上限'), maxDailyDose: num(drug.maxDailyDose, '每日上限') }
    saving.value = true
    await post('/api/admin/drugs/knowledge', body)
    drugOpen.value = false; await load()
  } catch (e) { formError.value = (e as Error).message } finally { saving.value = false }
}
async function saveInteraction() {
  formError.value = ''; saving.value = true
  try { await post('/api/admin/drugs/knowledge/interactions', { ...interaction }); interactionOpen.value = false; await load() }
  catch (e) { formError.value = (e as Error).message } finally { saving.value = false }
}
onMounted(load)
</script>

<style scoped>
.page-header { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; margin-bottom: 16px; }
.page-header h2 { font: 600 18px/1.3 var(--font-heading, system-ui, sans-serif); margin: 0 0 6px; }
.page-header a { text-decoration: none; flex-shrink: 0; }
.hint { margin: 0; max-width: 760px; font-size: 13px; line-height: 1.6; color: var(--el-text-color-secondary, #606266); }
.bar { display: flex; justify-content: flex-end; margin-bottom: 10px; }
.by { margin-left: 6px; font-size: 12px; color: var(--el-text-color-secondary, #909399); }
.error { color: var(--el-color-danger, #c45656); margin: 8px 0 0; font-size: 13px; }
</style>
