<template>
  <section class="ai-panel mb-lg">
    <div class="ai-heading">
      <div><span class="ai-eyebrow">AI · 开放专业资源</span><h3>数据集／报告导入、更新提醒与人工审核</h3></div>
      <div class="ai-actions"><el-button :loading="loading" @click="load">刷新</el-button><el-button type="primary" @click="creating = true">添加来源</el-button></div>
    </div>
    <p class="ai-muted">来源可以是公开 API、数据集下载地址或专业报告直链。系统按周期读取并识别正文，只生成候选；管理员核对数据字典、时间范围、许可和适用场景后发布。</p>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />

    <el-tabs>
      <el-tab-pane :label="`更新候选 (${candidates.length})`">
        <el-table :data="candidates" v-loading="loading">
          <el-table-column prop="title" label="来源" min-width="170" />
          <el-table-column label="变更摘要" min-width="240"><template #default="{ row }"><span class="ai-tag">{{ row.modelUsed ? 'AI 摘要' : '待人工阅读' }}</span><p class="knowledge-summary">{{ row.summary }}</p></template></el-table-column>
          <el-table-column label="状态" width="140"><template #default="{ row }">{{ statuses[row.status] || row.status }}</template></el-table-column>
          <el-table-column prop="createdAt" label="发现时间" min-width="170" />
          <el-table-column label="操作" width="100"><template #default="{ row }"><el-button link type="primary" @click="inspect(row.id)">查看与审核</el-button></template></el-table-column>
        </el-table>
        <el-empty v-if="!loading && !candidates.length" description="暂无更新候选，请添加来源并检查" />
      </el-tab-pane>

      <el-tab-pane :label="`已配置来源 (${sources.length})`">
        <el-table :data="sources">
          <el-table-column prop="title" label="来源" min-width="170" />
          <el-table-column label="类型" width="115"><template #default="{ row }">{{ row.kind === 'INTERNAL' ? '内部文档' : '权威网站' }}</template></el-table-column>
          <el-table-column label="URL" min-width="220"><template #default="{ row }"><span class="source-reference" :title="row.sourceUrl || row.sourceKey">{{ row.sourceUrl || row.sourceKey }}</span></template></el-table-column>
          <el-table-column label="目标场景" min-width="150"><template #default="{ row }">{{ sceneLabel(row.targetScene) }}</template></el-table-column>
          <el-table-column label="文档类型" width="120"><template #default="{ row }">{{ documentTypeLabel(row.documentType) }}</template></el-table-column>
          <el-table-column label="发布策略" width="130"><template #default="{ row }">{{ row.autoPublish ? '旧配置 · 请人工复核' : '人工审核' }}</template></el-table-column>
          <el-table-column label="检查周期" width="100"><template #default="{ row }">{{ row.intervalHours }} 小时</template></el-table-column>
          <el-table-column label="最近检查" min-width="200"><template #default="{ row }"><p>{{ row.lastCheckedAt || '尚未检查' }}</p><span class="ai-error">{{ row.lastError }}</span></template></el-table-column>
          <el-table-column label="操作" width="180"><template #default="{ row }"><el-button size="small" :disabled="busy" @click="toggle(row)">{{ row.enabled ? '暂停' : '启用' }}</el-button><el-button size="small" :loading="checking === row.id" :disabled="busy" @click="check(row.id)">立即检查</el-button></template></el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="creating" title="配置知识更新来源" width="min(620px,96vw)">
      <el-form label-position="top">
        <el-form-item label="来源名称" required><el-input v-model="form.title" maxlength="100" placeholder="例如：中国疾控中心 · 传染病防控" /></el-form-item>
        <el-form-item label="来源类型"><el-radio-group v-model="form.kind" @change="form.sourceKey = ''; form.sourceUrl = ''"><el-radio-button value="EXTERNAL">权威网站／数据源</el-radio-button><el-radio-button value="INTERNAL">内部知识文档</el-radio-button></el-radio-group></el-form-item>
        <el-form-item :label="form.kind === 'INTERNAL' ? '内部文档' : '权威来源'" required>
          <el-select v-if="form.kind === 'INTERNAL'" v-model="form.sourceKey" filterable clearable style="width:100%">
            <el-option v-for="doc in documents" :key="doc.documentId" :value="String(doc.documentId)" :label="`${doc.title} · ${doc.scene}`" />
          </el-select>
          <el-input v-else v-model="form.sourceUrl" clearable maxlength="500" placeholder="输入具体数据集／报告／API 的 HTTPS 直链" />
          <p v-if="form.kind === 'EXTERNAL'" class="ai-muted">填写 URL 后，系统会直接下载并识别返回内容；必须是无需登录、无需验证码并返回 200 的官方直链。</p>
          <div v-if="form.kind === 'EXTERNAL'" class="authority-catalog"><strong>建议来源</strong><span v-for="source in authorityCatalog" :key="source.key"><a :href="source.url" target="_blank" rel="noreferrer">{{ source.name }}</a> · {{ source.scope }}</span><small>接入要求：官方 HTTPS 内容页／文件直链、无需登录或验证码、返回 200，且正文可被识别；发布前必须人工核对版本和适用范围。</small></div>
        </el-form-item>
        <el-form-item label="内容分类"><el-radio-group v-model="form.category"><el-radio value="MEDICAL">医学知识 · 人工审核</el-radio><el-radio value="OPERATIONS">运营知识 · 人工审核</el-radio></el-radio-group></el-form-item>
        <el-form-item label="导入目标场景" required><el-select v-model="form.targetScene" filterable style="width:100%"><el-option v-for="scene in visibleTargetScenes" :key="scene.value" :value="scene.value" :label="scene.label" /></el-select><p class="ai-muted">医学来源必须选实际使用场景；运营来源固定为 MANAGEMENT。</p></el-form-item>
        <el-form-item label="文档类型" required><el-select v-model="form.documentType" style="width:100%"><el-option v-for="type in documentTypes" :key="type.value" :value="type.value" :label="type.label" /></el-select></el-form-item>
        <el-form-item label="检索关键词"><el-input v-model="form.keywords" maxlength="500" placeholder="用逗号分隔；腹部超声必须包含 organ:器官" /></el-form-item>
        <el-form-item label="发布策略"><p class="manual-review-note">仅生成“待审核”候选。管理员核对来源原文和变更范围后，才能发布并同步索引。</p></el-form-item>
        <el-form-item label="检查间隔（小时）"><el-input-number v-model="form.intervalHours" :min="1" :max="720" /></el-form-item>
        <el-switch v-model="form.enabled" active-text="启用定期检查" />
      </el-form>
      <template #footer><el-button @click="creating = false">取消</el-button><el-button type="primary" :loading="busy" :disabled="!canSave" @click="create">保存来源</el-button></template>
    </el-dialog>

    <el-drawer v-model="reviewOpen" title="更新证据与审核" size="min(860px,98vw)">
      <template v-if="detail"><span class="ai-tag">{{ statuses[detail.status] }}</span><h2 class="mt-md">{{ detail.title }}</h2><p class="ai-muted">来源：{{ detail.source_reference }}</p><p class="ai-evidence">{{ detail.summary }}</p><el-tabs><el-tab-pane label="当前来源全文"><pre class="knowledge-content">{{ detail.content }}</pre></el-tab-pane><el-tab-pane label="上次来源全文"><pre class="knowledge-content">{{ detail.previousContent || '首次收录，没有上一版本' }}</pre></el-tab-pane></el-tabs><template v-if="detail.status === 'PENDING'"><el-input v-model="note" type="textarea" :rows="3" maxlength="2000" placeholder="记录已核对的来源、适用范围及审核结论" /><div class="ai-actions mt-lg"><el-button :loading="busy" @click="review(false)">驳回更新</el-button><el-button type="primary" :loading="busy" :disabled="!note.trim()" @click="review(true)">审核通过并发布 / 同步</el-button></div></template><p v-else class="ai-evidence">{{ detail.review_note }}<br />{{ detail.status === 'INDEX_PENDING' ? '文档已入库，向量索引未就绪，请在下方文档列表重试同步。' : '' }}</p></template>
    </el-drawer>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { intelligence } from '@/api/intelligence'

defineProps<{ documents: { documentId: number; title: string; scene?: string }[] }>()
const emit = defineEmits<{ published: [] }>()
interface Source { id: string; title: string; kind: string; sourceKey: string; sourceUrl: string; category: string; targetScene: string; documentType: string; keywords: string; autoPublish: boolean; enabled: boolean; intervalHours: number; lastCheckedAt: string; lastError: string }
interface Candidate { id: string; title: string; summary: string; modelUsed: boolean; status: string; createdAt: string }
interface Detail { id: string; title: string; status: string; source_reference: string; summary: string; content: string; previousContent: string; review_note: string }
const sources = ref<Source[]>([]), candidates = ref<Candidate[]>([]), loading = ref(false), busy = ref(false), checking = ref(''), error = ref(''), creating = ref(false), reviewOpen = ref(false), detail = ref<Detail>(), note = ref('')
const statuses: Record<string, string> = { PENDING: '待审核', PUBLISHED: '已发布并同步', INDEX_PENDING: '已入库 · 索引待同步', REJECTED: '已驳回' }
const authorityCatalog = [
  { key: 'chinacdc', name: '中国疾控中心', scope: '疾病预防与公共卫生', url: 'https://www.chinacdc.cn/' },
  { key: 'who-facts', name: 'WHO Fact Sheets', scope: '国际公共卫生与疾病知识', url: 'https://www.who.int/news-room/fact-sheets' },
  { key: 'nice-guidance', name: 'NICE Guidelines', scope: '循证指南与临床建议', url: 'https://www.nice.org.uk/guidance' },
  { key: 'who-gho', name: 'WHO GHO OData', scope: '全球卫生指标 API', url: 'https://ghoapi.azureedge.net/api/' },
  { key: 'clinicaltrials', name: 'ClinicalTrials.gov API', scope: '临床研究登记数据', url: 'https://clinicaltrials.gov/data-api/api' },
  { key: 'europepmc', name: 'Europe PMC API', scope: '开放文献元数据与摘要', url: 'https://www.ebi.ac.uk/europepmc/webservices/rest/' },
  { key: 'nhc', name: '国家卫生健康委', scope: '卫生政策与规范性文件（需人工访问核对）', url: 'https://www.nhc.gov.cn/' },
  { key: 'nmpa', name: '国家药监局', scope: '药品、医疗器械监管信息（需人工访问核对）', url: 'https://www.nmpa.gov.cn/' },
]
const targetScenes = [
  { value: 'GENERAL', label: '通用医学知识' },
  { value: 'EXAM_HEAD_CT', label: '检查 · 头颅 CT' },
  { value: 'EXAM_CHEST_CT', label: '检查 · 胸部 CT' },
  { value: 'EXAM_ECG_12LEAD', label: '检查 · 十二导联心电图' },
  { value: 'EXAM_ABDOMINAL_US', label: '检查 · 腹部超声' },
  { value: 'LAB_CBC', label: '检验 · 血常规' },
  { value: 'LAB_URINALYSIS', label: '检验 · 尿常规' },
  { value: 'LAB_LIVER_FUNCTION', label: '检验 · 肝功能' },
  { value: 'LAB_RENAL_FUNCTION', label: '检验 · 肾功能' },
  { value: 'LAB_GLUCOSE', label: '检验 · 血糖' },
  { value: 'TEACHING', label: '实训教学资料' },
  { value: 'MANAGEMENT', label: '运营管理' },
]
const documentTypes = [
  { value: 'GUIDELINE', label: '判读规范' },
  { value: 'TERMINOLOGY', label: '标准术语' },
  { value: 'SUFFICIENCY', label: '资料充分性' },
  { value: 'REPORT_TEMPLATE', label: '报告模板' },
  { value: 'WORKFLOW_POLICY', label: '项目工作流约束' },
]
const visibleTargetScenes = computed(() => form.category === 'OPERATIONS' ? targetScenes.filter(scene => scene.value === 'MANAGEMENT') : targetScenes.filter(scene => scene.value !== 'MANAGEMENT'))
const sceneLabel = (value: string) => targetScenes.find(scene => scene.value === value)?.label || value || '通用医学知识'
const documentTypeLabel = (value: string) => documentTypes.find(type => type.value === value)?.label || value || '判读规范'
const form = reactive({ title: '', kind: 'EXTERNAL', sourceKey: '', sourceUrl: '', category: 'MEDICAL', targetScene: 'GENERAL', documentType: 'GUIDELINE', keywords: '', enabled: true, autoPublish: false, intervalHours: 24 })
watch(() => form.category, category => {
  if (category === 'OPERATIONS') form.targetScene = 'MANAGEMENT'
  else if (form.targetScene === 'MANAGEMENT') form.targetScene = 'GENERAL'
})
const base = '/knowledge-updates'
const canSave = computed(() => {
  if (!form.title.trim()) return false
  if (form.kind === 'INTERNAL') return Boolean(form.sourceKey)
  if (!form.sourceUrl.trim()) return false
  try {
    return new URL(form.sourceUrl.trim()).protocol === 'https:'
  } catch {
    return false
  }
})
async function load() { loading.value = true; error.value = ''; try { const result = await intelligence<{ sources: Source[]; candidates: Candidate[] }>(base); sources.value = result.sources; candidates.value = result.candidates } catch (e) { error.value = (e as Error).message } finally { loading.value = false } }
async function action(work: () => Promise<unknown>) { busy.value = true; error.value = ''; try { await work(); await load() } catch (e) { error.value = (e as Error).message; ElMessage.error(error.value) } finally { busy.value = false } }
async function create() {
  if (!canSave.value) {
    ElMessage.warning(form.kind === 'EXTERNAL' ? '请输入有效的 HTTPS 网站或数据源直链' : '请选择内部知识文档')
    return
  }
  await action(async () => { await intelligence(base + '/sources', { ...form, sourceUrl: form.sourceUrl.trim(), autoPublish: false }); creating.value = false; ElMessage.success('来源已保存，后续更新需人工审核') })
}
async function toggle(source: Source) { await action(() => intelligence(`${base}/sources/${source.id}/status`, { enabled: !source.enabled })) }
async function check(id: string) { checking.value = id; await action(async () => { await intelligence(`${base}/sources/${id}/check`, {}); emit('published'); ElMessage.success('来源检查完成，无变化的内容不会重复入库') }); checking.value = '' }
async function inspect(id: string) { note.value = ''; detail.value = undefined; try { detail.value = await intelligence(`${base}/candidates/${id}`); reviewOpen.value = true } catch (e) { ElMessage.error((e as Error).message) } }
async function review(approve: boolean) { if (!detail.value || !note.value.trim()) { ElMessage.warning('请填写审核说明'); return } await action(async () => { await intelligence(`${base}/candidates/${detail.value!.id}/review`, { approve, note: note.value }); reviewOpen.value = false; emit('published'); ElMessage.success('审核结果已保存') }) }
onMounted(load)
</script>

<style scoped>
.knowledge-summary{font-size:12px;line-height:1.7;white-space:pre-line;display:-webkit-box;-webkit-line-clamp:3;-webkit-box-orient:vertical;overflow:hidden;margin-top:8px}.knowledge-content{font:13px/1.8 var(--font-body);white-space:pre-wrap;overflow-wrap:anywhere;background:#f5f8f6;padding:18px;border-radius:10px;max-height:48vh;overflow:auto}.authority-catalog{display:grid;gap:4px;margin-top:10px;padding:10px 12px;border:1px solid var(--border);border-radius:8px;background:var(--accent-light);font-size:11px;line-height:1.6}.authority-catalog strong{color:var(--fg)}.authority-catalog span{color:var(--muted)}.authority-catalog a{color:var(--accent);margin-right:4px}.authority-catalog small{color:var(--fg);line-height:1.7}.manual-review-note{margin:0;padding:10px 12px;border-radius:8px;background:var(--warning-soft);color:var(--fg);font-size:12px;line-height:1.7}
.source-url-input{margin-top:8px}
.source-reference{display:block;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;color:var(--muted);font-size:12px}
</style>
