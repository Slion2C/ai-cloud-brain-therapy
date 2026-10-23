<template>
  <!-- ICD-10 dictionary import. Only the official file goes in; nothing is preset. -->
  <div class="section-card">
    <div class="section-title">诊断编码字典（ICD-10）</div>
    <div class="section-body">
      <p class="hint">
        请导入国家卫生健康委发布的 ICD-10 国家临床版官方文件，另存为两列 CSV：编码,名称（UTF-8 或 GBK）。
        同一编码再次导入时更新名称；文件中有任何一行格式错误，整份文件都不导入。医生在门诊病历中可选填编码，书写的诊断文字仍以医生为准。
      </p>
      <p v-if="!summary.length" class="empty">尚未导入编码字典，门诊病历的编码检索为空。</p>
      <ul v-else class="summary">
        <li v-for="s in summary" :key="s.codeSystem">{{ s.codeSystem }}：{{ s.count }} 条<template v-if="s.sourceFile">，来源 {{ s.sourceFile }}，导入于 {{ fmt(s.importedAt) }}</template></li>
      </ul>
      <form class="form-row" @submit.prevent="upload">
        <div class="form-group">
          <label for="dx-system">编码体系</label>
          <select id="dx-system" v-model="codeSystem" class="form-control">
            <option value="ICD10_CN_CLINICAL_2.0">ICD-10 国家临床版 2.0</option>
            <option value="ICD10_CN_CLINICAL_1.1">ICD-10 国家临床版 1.1</option>
          </select>
        </div>
        <div class="form-group">
          <label for="dx-source">官方文件名称与版本</label>
          <input id="dx-source" v-model="sourceFile" class="form-control" placeholder="如 疾病分类与代码国家临床版2.0（发布日期）" />
        </div>
        <div class="form-group">
          <label for="dx-file">CSV 文件</label>
          <input id="dx-file" ref="fileEl" type="file" accept=".csv,.txt" class="form-control" />
        </div>
        <button type="submit" class="btn btn-primary" :disabled="busy">{{ busy ? '导入中…' : '导入' }}</button>
      </form>
      <p v-if="message" :class="error ? 'error' : 'ok'" role="status" aria-live="polite">{{ message }}</p>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { apiRequest, get } from '@/api/client'

interface Summary { codeSystem: string; count: number; sourceFile: string | null; importedAt: string | null }
const summary = ref<Summary[]>([])
const codeSystem = ref('ICD10_CN_CLINICAL_2.0'), sourceFile = ref('')
const fileEl = ref<HTMLInputElement | null>(null)
const busy = ref(false), message = ref(''), error = ref(false)

function fmt(v: string | null) { return v ? v.replace('T', ' ').slice(0, 16) : '' }
async function load() {
  try { summary.value = ((await get<Summary[]>('/api/admin/system-config/diagnosis-codes')).data as Summary[]) ?? [] } catch { summary.value = [] }
}
async function upload() {
  message.value = ''; error.value = false
  const file = fileEl.value?.files?.[0]
  if (!sourceFile.value.trim()) { error.value = true; message.value = '请填写官方文件名称与版本'; return }
  if (!file) { error.value = true; message.value = '请选择 CSV 文件'; return }
  const form = new FormData()
  form.append('codeSystem', codeSystem.value); form.append('sourceFile', sourceFile.value.trim()); form.append('file', file)
  busy.value = true
  try {
    const r = await apiRequest<Summary>('POST', '/api/admin/system-config/diagnosis-codes/import', form, 120_000)
    if (r.code !== 200) throw new Error(r.message || '导入失败')
    message.value = `已导入 ${(r.data as Summary).count} 条编码`
    await load()
  } catch (e) { error.value = true; message.value = (e as Error).message } finally { busy.value = false }
}
onMounted(load)
</script>

<style scoped>
.hint { margin: 0 0 10px; font-size: 13px; line-height: 1.6; color: var(--el-text-color-secondary, #606266); }
.empty { margin: 0 0 10px; font-size: 13px; color: var(--el-color-warning, #b45309); }
.summary { margin: 0 0 10px; padding-left: 18px; font-size: 13px; }
.ok { color: var(--el-color-success, #15803d); font-size: 13px; }
.error { color: var(--el-color-danger, #c45656); font-size: 13px; }
</style>
