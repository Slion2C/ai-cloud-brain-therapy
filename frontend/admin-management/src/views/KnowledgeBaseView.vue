<template>
  <div>
    <div class="content-header fade-in">
      <h2>知识库管理</h2>
      <p>管理医学知识库文档及分类</p>
    </div>

    <KnowledgeUpdates :documents="items" @published="fetch" />
    <div class="section-card">
      <details class="upload-panel"><summary>导入检查／检验知识（已核对的规范／术语／模板）</summary>
        <p>支持 TXT、Markdown、HTML、PDF、Word、Excel、CSV、JSON、XML 和 RTF，单文件不超过 20MB。系统会先抽取可识别文字，再切片并同步向量；扫描版 PDF、图片和加密文档请先 OCR／解密。请只导入已核对来源，并填写来源、版本和适用范围。</p>
        <form @submit.prevent="uploadDocument" class="knowledge-form">
          <label>标题<input v-model="upload.title" required maxlength="128" /></label>
          <label>检查／检验项目<select v-model="upload.scene"><option v-for="p in profiles" :key="p.value" :value="p.value">{{ p.label }}</option></select></label>
          <label>类型<select v-model="upload.docType"><option value="GUIDELINE">判读规范</option><option value="TERMINOLOGY">标准术语</option><option value="SUFFICIENCY">资料充分性</option><option value="REPORT_TEMPLATE">报告模板</option><option value="WORKFLOW_POLICY">项目工作流约束</option></select></label>
          <label>来源 URL／文档出处<input v-model="upload.source" required maxlength="255" /></label>
          <label>版本<input v-model="upload.version" required maxlength="32" /></label>
          <label>关键词（超声须含 organ:肝 等标签，通用为 organ:GENERAL）<input v-model="upload.keywords" maxlength="500" /></label>
          <label>文件<input type="file" accept=".md,.markdown,.txt,.html,.htm,.pdf,.doc,.docx,.xls,.xlsx,.csv,.json,.ndjson,.xml,.rtf" required @change="selectFile" /></label>
          <button type="submit" :disabled="busy">{{ busy ? '处理中…' : '上传并同步向量' }}</button>
        </form>
      </details>
      <div class="filter-bar">
        <el-input v-model="searchQuery" placeholder="搜索文档标题…" clearable style="width:240px" />
        <el-select v-model="statusFilter" style="width:130px">
          <el-option value="all" label="全部状态" />
          <el-option value="true" label="已发布" />
          <el-option value="false" label="草稿" />
        </el-select>
        <span class="record-count">共 {{ filteredDocs.length }} 篇文档</span>
      </div>

      <div class="table-wrapper">
        <el-table :data="filteredDocs" stripe style="width:100%">
          <el-table-column prop="title" label="标题" min-width="260">
            <template #default="{ row }"><strong>{{ row.title }}</strong></template>
          </el-table-column>
          <el-table-column prop="docType" label="文档类型" width="140" />
          <el-table-column prop="scene" label="检查／场景" width="185" />
          <el-table-column prop="version" label="版本" width="110" />
          <el-table-column prop="source" label="来源" min-width="180" />
          <el-table-column label="摘要" min-width="200">
            <template #default="{ row }"><span :title="(row.title || '').slice(0, 200)" class="truncate">{{ (row.title || '').slice(0, 100) }}{{ row.title && row.title.length > 100 ? '...' : '' }}</span></template>
          </el-table-column>
          <el-table-column prop="vectorSyncedAt" label="向量同步时间" width="140" />
          <el-table-column label="状态" width="80">
            <template #default="{ row }">
              <el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '已发布' : '草稿' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="180" fixed="right">
            <template #default="{ row }">
              <el-button size="small" :disabled="busy" @click="changeStatus(row)">{{ row.enabled ? '停用' : '启用' }}</el-button>
              <el-button size="small" :disabled="busy" @click="resync(row)">同步</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import KnowledgeUpdates from '@/components/KnowledgeUpdates.vue'
import { useDocuments } from '@/composables/useKnowledgeBase'
import { apiRequest } from '@/api/client'
import { ElMessage } from 'element-plus'

const { items, fetch } = useDocuments()
onMounted(() => fetch())

const searchQuery = ref('')
const statusFilter = ref('all')

const filteredDocs = computed(() => {
  return items.value.filter((d: any) => {
    if (searchQuery.value && !d.title.includes(searchQuery.value)) return false
    if (statusFilter.value !== 'all') {
      const wantEnabled = statusFilter.value === 'true'
      if (d.enabled !== wantEnabled) return false
    }
    return true
  })
})

const busy = ref(false), file = ref<File>()
const profiles = [{ value: 'EXAM_HEAD_CT', label: '头颅 CT' }, { value: 'EXAM_CHEST_CT', label: '胸部 CT' }, { value: 'EXAM_ECG_12LEAD', label: '十二导联心电图' }, { value: 'EXAM_ABDOMINAL_US', label: '腹部超声' },{value:'LAB_CBC',label:'血常规'},{value:'LAB_URINALYSIS',label:'尿常规'},{value:'LAB_LIVER_FUNCTION',label:'肝功能'},{value:'LAB_RENAL_FUNCTION',label:'肾功能'},{value:'LAB_GLUCOSE',label:'血糖'},{value:'TEACHING',label:'实训教学资料'}]
const upload = reactive({ title: '', scene: 'EXAM_HEAD_CT', docType: 'GUIDELINE', source: '', version: '', keywords: '' })
function selectFile(event: Event) {
  const input = event.target as HTMLInputElement
  const selected = input.files?.[0]
  if (selected && selected.size > 20 * 1024 * 1024) {
    file.value = undefined
    input.value = ''
    ElMessage.error('单个知识库文件不能超过 20MB')
    return
  }
  file.value = selected
}
async function send(path: string, body: Record<string, unknown> | FormData) {
  busy.value = true
  try { const r = await apiRequest('POST', path, body); if (r.code !== 200) throw new Error(r.message || '操作失败'); await fetch(); ElMessage.success('知识库已更新') }
  catch (e) { ElMessage.error((e as Error).message) } finally { busy.value = false }
}
async function uploadDocument() { if (!file.value) return; const body = new FormData(); body.append('file', file.value); Object.entries(upload).forEach(([key, value]) => body.append(key, value)); await send('/api/admin/rag-documents/upload', body) }
function changeStatus(doc: any) { void send(`/api/admin/rag-documents/${doc.documentId ?? doc.id}/status`, { enabled: !doc.enabled }) }
function resync(doc: any) { void send(`/api/admin/rag-documents/${doc.documentId ?? doc.id}/resync`, {}) }
</script>

<style scoped>
.upload-panel { padding: 16px 20px; }
.knowledge-form { display: grid; grid-template-columns: repeat(auto-fit, minmax(240px, 1fr)); gap: 12px; }
.knowledge-form label { display: flex; flex-direction: column; gap: 6px; font-size: 13px; }
.knowledge-form input, .knowledge-form select { padding: 8px; border: 1px solid var(--border); border-radius: 6px; }
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
</style>
