<template>
  <div>
    <div class="content-header fade-in">
      <h2>系统配置</h2>
      <p>管理 AI 服务、Mock 模式与系统参数</p>
    </div>

    <!-- AI 服务配置 -->
    <div class="section-card">
      <div class="section-title">AI 服务配置</div>
      <div class="section-body">
        <div class="config-row">
          <div class="config-info">
            <div class="config-label">AI 服务</div>
            <div class="config-desc">启用或禁用 AI 辅助诊疗服务</div>
          </div>
          <label class="toggle">
            <input type="checkbox" v-model="uiConfig.aiEnabled" />
            <span class="toggle-slider"></span>
          </label>
        </div>
        <div class="config-row">
          <div class="config-info">
            <div class="config-label">Mock 模式</div>
            <div class="config-desc">启用 Mock 模式后，AI 调用将返回模拟数据而不调用真实模型</div>
          </div>
          <label class="toggle">
            <input type="checkbox" v-model="uiConfig.mockEnabled" />
            <span class="toggle-slider"></span>
          </label>
        </div>
      </div>
    </div>

    <!-- LLM 配置 -->
    <div class="section-card">
      <div class="section-title">LLM 模型配置</div>
      <div class="section-body">
        <div class="config-row">
          <div class="config-info">
            <div class="config-label">启用 LLM</div>
            <div class="config-desc">启用或禁用大语言模型推理服务</div>
          </div>
          <label class="toggle">
            <input type="checkbox" v-model="llmConfig.enabled" />
            <span class="toggle-slider"></span>
          </label>
        </div>
        <div class="form-row">
          <div class="form-group">
            <label>接口地址</label>
            <input type="text" class="form-control" v-model="llmConfig.baseUrl" placeholder="https://api.siliconflow.cn/v1" />
          </div>
          <div class="form-group">
            <label>模型名称</label>
            <input type="text" class="form-control" v-model="llmConfig.model" placeholder="Qwen/Qwen2.5-72B-Instruct" />
          </div>
        </div>
        <div class="form-row">
          <div class="form-group">
            <label>API Key</label>
            <div class="api-key-row">
              <input v-if="llmKeyEditing" type="text" class="form-control" v-model="llmConfig.apiKey" placeholder="输入新的 API Key" />
              <input v-else type="password" class="form-control" :value="llmConfig.apiKeyMasked || '未配置'" readonly />
              <button class="btn btn-sm" @click="llmKeyEditing = !llmKeyEditing">
                {{ llmKeyEditing ? '取消' : '修改' }}
              </button>
            </div>
          </div>
          <div class="form-group">
            <label>超时时间 (秒)</label>
            <input type="number" class="form-control" v-model.number="llmConfig.timeoutSeconds" min="5" max="300" />
          </div>
        </div>
      </div>
    </div>

    <!-- Embedding 配置 -->
    <div class="section-card">
      <div class="section-title">Embedding 模型配置</div>
      <div class="section-body">
        <div class="form-row">
          <div class="form-group">
            <label>接口地址</label>
            <input type="text" class="form-control" v-model="embConfig.baseUrl" placeholder="https://api.siliconflow.cn/v1" />
          </div>
          <div class="form-group">
            <label>模型名称</label>
            <input type="text" class="form-control" v-model="embConfig.model" placeholder="Qwen/Qwen3-Embedding-8B" />
          </div>
        </div>
        <div class="form-row">
          <div class="form-group">
            <label>API Key</label>
            <div class="api-key-row">
              <input v-if="embKeyEditing" type="text" class="form-control" v-model="embConfig.apiKey" placeholder="输入新的 API Key" />
              <input v-else type="password" class="form-control" :value="embConfig.apiKeyMasked || '未配置'" readonly />
              <button class="btn btn-sm" @click="embKeyEditing = !embKeyEditing">
                {{ embKeyEditing ? '取消' : '修改' }}
              </button>
            </div>
          </div>
          <div class="form-group">
            <label>超时时间 (秒)</label>
            <input type="number" class="form-control" v-model.number="embConfig.timeoutSeconds" min="5" max="300" />
          </div>
        </div>
      </div>
    </div>

    <!-- RAG 配置 -->
    <div class="section-card">
      <div class="section-title">RAG 知识库配置</div>
      <div class="section-body">
        <div class="config-row">
          <div class="config-info">
            <div class="config-label">启用 RAG</div>
            <div class="config-desc">启用或禁用知识库检索增强生成</div>
          </div>
          <label class="toggle">
            <input type="checkbox" v-model="ragConfig.enabled" />
            <span class="toggle-slider"></span>
          </label>
        </div>
        <div class="form-row">
          <div class="form-group">
            <label>Top-K 检索数量</label>
            <input type="number" class="form-control" v-model.number="ragConfig.topK" min="1" max="50" />
          </div>
          <div class="form-group">
            <label></label>
            <span></span>
          </div>
        </div>
      </div>
    </div>

    <!-- Chroma 配置 -->
    <div class="section-card">
      <div class="section-title">Chroma 向量数据库配置</div>
      <div class="section-body">
        <div class="form-row">
          <div class="form-group">
            <label>接口地址</label>
            <input type="text" class="form-control" v-model="chromaConfig.baseUrl" placeholder="http://localhost:8000" />
          </div>
          <div class="form-group">
            <label>集合名称</label>
            <input type="text" class="form-control" v-model="chromaConfig.collectionName" placeholder="cloudbrain" />
          </div>
        </div>
      </div>
    </div>

        <!-- ASR 实时语音识别配置 -->
    <div class="section-card">
      <div class="section-title">ASR 实时语音识别（阿里云百炼）</div>
      <div class="section-body">
        <div class="form-row">
          <div class="form-group">
            <label>API Key</label>
            <div class="api-key-row">
              <input v-if="asrKeyEditing" type="text" class="form-control" v-model="asrConfig.apiKey" placeholder="输入阿里云百炼 API Key" />
              <input v-else type="password" class="form-control" :value="asrConfig.apiKeyMasked || '未配置'" readonly />
              <button class="btn btn-sm" @click="asrKeyEditing = !asrKeyEditing">
                {{ asrKeyEditing ? '取消' : '修改' }}
              </button>
            </div>
          </div>
        </div>
        <div class="form-row">
          <div class="form-group">
            <label>模型名称</label>
            <input type="text" class="form-control" v-model="asrConfig.model" placeholder="qwen3-asr-flash-realtime" />
          </div>
          <div class="form-group">
            <label>接入端点</label>
            <input type="text" class="form-control" v-model="asrConfig.baseUrl" placeholder="dashscope.aliyuncs.com" />
          </div>
        </div>
      </div>
    </div>

    <DiagnosisCodeImport />

    <!-- 系统公告 -->
    <div class="section-card">
      <div class="section-title">系统公告</div>
      <div class="section-body">
        <div class="form-group">
          <label>公告内容</label>
          <textarea class="form-control" v-model="uiConfig.announcement" placeholder="输入系统公告内容，留空则不显示" rows="3"></textarea>
        </div>
        <div class="config-row" style="border-bottom:0;">
          <div class="config-info">
            <div class="config-label">显示公告</div>
            <div class="config-desc">在医生工作站和患者端顶部显示公告</div>
          </div>
          <label class="toggle">
            <input type="checkbox" v-model="uiConfig.showAnnouncement" />
            <span class="toggle-slider"></span>
          </label>
        </div>
      </div>
    </div>

    <!-- Prompt 模板管理 -->
    <div class="section-card">
      <div class="section-title" style="cursor:pointer" @click="promptExpanded = !promptExpanded">
        {{ promptExpanded ? '▼' : '▶' }} Prompt 模板管理
      </div>
      <div v-if="promptExpanded" class="section-body">
        <div style="display:flex;gap:8px;margin-bottom:12px;flex-wrap:wrap;align-items:center;">
          <el-input v-model="promptSearch" placeholder="搜索模板名称…" clearable style="width:200px" size="small" />
          <el-select v-model="promptModuleFilter" style="width:150px" size="small">
            <el-option value="all" label="全部模块" />
            <el-option value="medical_record" label="门诊病历生成" />
            <el-option value="prescription_review" label="处方审核" />
            <el-option value="exam_interpret" label="检查结果解读" />
            <el-option value="lab_interpret" label="检验结果解读" />
            <el-option value="triage" label="AI 分诊" />
          </el-select>
          <span style="color:var(--muted);font-size:12px;">共 {{ filteredPrompts.length }} 条</span>
          <el-button type="primary" size="small" @click="openPromptAdd">+ 新增模板</el-button>
        </div>
        <el-table :data="filteredPrompts" stripe style="width:100%" size="small">
          <el-table-column prop="id" label="ID" width="50" />
          <el-table-column prop="name" label="名称" min-width="140" />
          <el-table-column label="模块" width="120">
            <template #default="{ row }">{{ promptModuleLabel(row.module) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="70">
            <template #default="{ row }">
              <el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '启用' : '禁用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="updatedAt" label="更新时间" width="100" />
          <el-table-column label="操作" width="150" fixed="right">
            <template #default="{ row }">
              <el-button size="small" @click="openPromptEdit(row)">编辑</el-button>
              <el-button v-if="row.enabled" size="small" type="warning" plain @click="togglePrompt(row)">禁用</el-button>
              <el-button v-else size="small" type="success" plain @click="togglePrompt(row)">启用</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <!-- 疾病规则管理 -->
    <div class="section-card">
      <div class="section-title" style="cursor:pointer" @click="diseaseExpanded = !diseaseExpanded">
        {{ diseaseExpanded ? '▼' : '▶' }} 疾病规则管理
      </div>
      <div v-if="diseaseExpanded" class="section-body">
        <div style="display:flex;gap:8px;margin-bottom:12px;flex-wrap:wrap;align-items:center;">
          <el-input v-model="diseaseSearch" placeholder="搜索疾病名称…" clearable style="width:200px" size="small" />
          <el-select v-model="diseaseDeptFilter" placeholder="科室筛选" style="width:150px" size="small">
            <el-option value="all" label="全部科室" />
            <el-option v-for="d in depts" :key="d.departmentId" :value="d.departmentId" :label="d.name" />
          </el-select>
          <span style="color:var(--muted);font-size:12px;">共 {{ filteredDiseaseRules.length }} 条</span>
          <el-button type="primary" size="small" @click="openDiseaseAdd">+ 新增规则</el-button>
        </div>
        <el-table :data="filteredDiseaseRules" stripe style="width:100%" size="small">
          <el-table-column prop="id" label="ID" width="50" />
          <el-table-column prop="diseaseName" label="疾病名称" min-width="120" />
          <el-table-column label="科室" width="120">
            <template #default="{ row }">{{ row.departmentName }}</template>
          </el-table-column>
          <el-table-column prop="keywords" label="关键词" min-width="180" show-overflow-tooltip />
          <el-table-column prop="priority" label="优先级" width="70" />
          <el-table-column label="状态" width="70">
            <template #default="{ row }">
              <el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '启用' : '禁用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="updatedAt" label="更新时间" width="100" />
          <el-table-column label="操作" width="150" fixed="right">
            <template #default="{ row }">
              <el-button size="small" @click="openDiseaseEdit(row)">编辑</el-button>
              <el-button v-if="row.enabled" size="small" type="warning" plain @click="toggleDisease(row)">禁用</el-button>
              <el-button v-else size="small" type="success" plain @click="toggleDisease(row)">启用</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <!-- 检验/检查指标规则 -->
    <div class="section-card">
      <div class="section-title" style="cursor:pointer" @click="indicatorExpanded = !indicatorExpanded">
        {{ indicatorExpanded ? '▼' : '▶' }} 检验/检查指标规则
      </div>
      <div v-if="indicatorExpanded" class="section-body">
        <p style="margin:0 0 10px;font-size:13px;line-height:1.6;color:var(--muted);">
          这些规则用于健康建议匹配。参考范围是常见成人提示，不是本院审核区间，也不写入危急值。
        </p>
        <div style="display:flex;gap:8px;margin-bottom:12px;flex-wrap:wrap;align-items:center;">
          <el-input v-model="indicatorSearch" placeholder="搜索项目、指标或命中词…" clearable style="width:220px" size="small" />
          <el-select v-model="indicatorTypeFilter" placeholder="类型筛选" style="width:120px" size="small">
            <el-option value="all" label="全部类型" />
            <el-option value="lab" label="检验" />
            <el-option value="exam" label="检查" />
          </el-select>
          <span style="color:var(--muted);font-size:12px;">共 {{ filteredIndicatorRules.length }} 条</span>
          <el-button type="primary" size="small" @click="openIndicatorAdd">+ 新增规则</el-button>
        </div>
        <el-table :data="filteredIndicatorRules" stripe style="width:100%" size="small">
          <el-table-column prop="id" label="ID" width="50" />
          <el-table-column prop="itemName" label="项目" min-width="120" />
          <el-table-column prop="indicatorName" label="指标" min-width="120" />
          <el-table-column label="类型" width="70">
            <template #default="{ row }">
              <el-tag :type="row.itemType === 'lab' ? 'primary' : 'warning'" size="small">{{ row.itemType === 'lab' ? '检验' : '检查' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="normalRange" label="参考提示" min-width="180" show-overflow-tooltip />
          <el-table-column prop="riskLevel" label="风险" width="80" />
          <el-table-column prop="abnormalKeywords" label="命中词" min-width="160" show-overflow-tooltip />
          <el-table-column label="状态" width="70">
            <template #default="{ row }">
              <el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '启用' : '禁用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="updatedAt" label="更新时间" width="100" />
          <el-table-column label="操作" width="150" fixed="right">
            <template #default="{ row }">
              <el-button size="small" @click="openIndicatorEdit(row)">编辑</el-button>
              <el-button v-if="row.enabled" size="small" type="warning" plain @click="toggleIndicator(row)">禁用</el-button>
              <el-button v-else size="small" type="success" plain @click="toggleIndicator(row)">启用</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <!-- Prompt 编辑弹窗 -->
    <el-dialog v-model="promptDialogOpen" :title="promptEditing ? '编辑 Prompt 模板' : '新增 Prompt 模板'" width="550px">
      <el-form label-position="top">
        <el-form-item label="模板名称" required>
          <el-input v-model="promptForm.name" placeholder="请输入名称" />
        </el-form-item>
        <el-form-item label="所属模块" required>
          <el-select v-model="promptForm.module" style="width:100%">
            <el-option value="medical_record" label="门诊病历生成" />
            <el-option value="prescription_review" label="处方审核" />
            <el-option value="exam_interpret" label="检查结果解读" />
            <el-option value="lab_interpret" label="检验结果解读" />
            <el-option value="triage" label="AI 分诊" />
          </el-select>
        </el-form-item>
        <el-form-item label="提示词内容" required>
          <el-input v-model="promptForm.promptText" type="textarea" :rows="6" placeholder="请输入 AI 提示词模板" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="promptForm.enabled" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="promptDialogOpen = false">取消</el-button>
        <el-button type="primary" @click="savePrompt">保存</el-button>
      </template>
    </el-dialog>

    <!-- 疾病规则编辑弹窗 -->
    <el-dialog v-model="diseaseDialogOpen" :title="diseaseEditing ? '编辑疾病规则' : '新增疾病规则'" width="500px">
      <el-form label-position="top">
        <el-form-item label="疾病名称" required>
          <el-input v-model="diseaseForm.diseaseName" placeholder="请输入疾病名称" />
        </el-form-item>
        <el-form-item label="所属科室" required>
          <el-select v-model="diseaseForm.departmentId" style="width:100%" placeholder="请选择科室">
            <el-option v-for="d in depts" :key="d.departmentId" :value="d.departmentId" :label="d.name" />
          </el-select>
        </el-form-item>
        <el-form-item label="关键词" required>
          <el-input v-model="diseaseForm.keywords" placeholder="多个关键词用逗号分隔" />
        </el-form-item>
        <el-form-item label="优先级" required>
          <el-input-number v-model="diseaseForm.priority" :min="1" :max="999" style="width:100%" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="diseaseForm.enabled" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="diseaseDialogOpen = false">取消</el-button>
        <el-button type="primary" @click="saveDisease">保存</el-button>
      </template>
    </el-dialog>

    <!-- 指标规则编辑弹窗 -->
    <el-dialog v-model="indicatorDialogOpen" :title="indicatorEditing ? '编辑指标规则' : '新增指标规则'" width="500px">
      <el-form label-position="top">
        <el-form-item label="指标名称" required>
          <el-input v-model="indicatorForm.indicatorName" placeholder="请输入指标名称" />
        </el-form-item>
        <el-form-item label="类型" required>
          <el-radio-group v-model="indicatorForm.itemType">
            <el-radio value="lab">检验</el-radio>
            <el-radio value="exam">检查</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="正常范围" required>
          <el-input v-model="indicatorForm.normalRange" placeholder="例如 3.5-9.5" />
        </el-form-item>
        <el-form-item label="单位">
          <el-input v-model="indicatorForm.unit" placeholder="例如 mmol/L" />
        </el-form-item>
        <el-form-item label="危急值下限">
          <el-input v-model="indicatorForm.criticalLow" placeholder="留空表示无下限" />
        </el-form-item>
        <el-form-item label="危急值上限">
          <el-input v-model="indicatorForm.criticalHigh" placeholder="留空表示无上限" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="indicatorForm.enabled" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="indicatorDialogOpen = false">取消</el-button>
        <el-button type="primary" @click="saveIndicator">保存</el-button>
      </template>
    </el-dialog>

    <!-- Save Button -->
    <div class="save-bar">
      <button class="btn btn-primary btn-lg" @click="saveConfig">保存配置</button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, reactive, onMounted } from 'vue'
import type { AiPrompt, DiseaseRule, IndicatorRule } from '@/types'
import { useAiPrompts, useDiseaseRules, useIndicatorRules } from '@/composables/useSystem'
import { useDepartments } from '@/composables/useDepartments'
import { useAiConfig } from '@/composables/useAiConfig'
import DiagnosisCodeImport from '@/components/DiagnosisCodeImport.vue'

const { items: prompts, fetch: fetchPrompts } = useAiPrompts()
const { items: diseaseRules, fetch: fetchDiseaseRules } = useDiseaseRules()
const { items: indicatorRules, fetch: fetchIndicatorRules } = useIndicatorRules()
const { items: depts, fetch: fetchDepts } = useDepartments()
const aiConfig = useAiConfig()

onMounted(() => {
  fetchPrompts()
  fetchDiseaseRules()
  fetchIndicatorRules()
  fetchDepts()
  loadAiConfig()
})

// ─── 模型服务配置（从 API 加载） ───
const llmConfig = reactive({
  enabled: true,
  baseUrl: 'https://api.siliconflow.cn/v1',
  apiKeyMasked: '',
  apiKey: '',
  model: 'Qwen/Qwen2.5-72B-Instruct',
  timeoutSeconds: 60,
})
const embConfig = reactive({
  baseUrl: 'https://api.siliconflow.cn/v1',
  apiKeyMasked: '',
  apiKey: '',
  model: 'Qwen/Qwen3-Embedding-8B',
  timeoutSeconds: 60,
})
const ragConfig = reactive({
  enabled: true,
  topK: 5,
})
const chromaConfig = reactive({
  baseUrl: 'http://localhost:8000',
  collectionName: 'cloudbrain',
})
const asrConfig = reactive({
  baseUrl: '',
  apiKeyMasked: '',
  apiKey: '',
  model: 'qwen3-asr-flash-realtime',
})
const asrKeyEditing = ref(false)
const llmKeyEditing = ref(false)
const embKeyEditing = ref(false)

// ─── 界面级配置 ───
const uiConfig = reactive({
  aiEnabled: true,
  mockEnabled: false,
  announcement: '欢迎使用 AI 智慧云脑诊疗平台。系统将于每周四凌晨 02:00-04:00 进行例行维护。',
  showAnnouncement: true,
})

async function loadAiConfig() {
  await aiConfig.fetch()
  if (aiConfig.config.value) {
    const c = aiConfig.config.value
    Object.assign(llmConfig, {
      enabled: c.llm.enabled,
      baseUrl: c.llm.baseUrl,
      apiKeyMasked: c.llm.apiKeyMasked,
      model: c.llm.model,
      timeoutSeconds: c.llm.timeoutSeconds,
    })
    Object.assign(embConfig, {
      baseUrl: c.embedding.baseUrl,
      apiKeyMasked: c.embedding.apiKeyMasked,
      model: c.embedding.model,
      timeoutSeconds: c.embedding.timeoutSeconds,
    })
    Object.assign(ragConfig, {
      enabled: c.rag.enabled,
      topK: c.rag.topK,
    })
    Object.assign(chromaConfig, {
      baseUrl: c.chroma.baseUrl,
      collectionName: c.chroma.collectionName,
    })
    if (c.asr) {
      Object.assign(asrConfig, {
        baseUrl: c.asr.baseUrl || '',
        apiKeyMasked: c.asr.apiKeyMasked || '',
        model: c.asr.model || 'qwen3-asr-flash-realtime',
      })
    }
  }
}

// ─── Prompt 模板 ───
const promptExpanded = ref(false)
const promptSearch = ref('')
const promptModuleFilter = ref('all')
const promptDialogOpen = ref(false)
const promptEditing = ref<AiPrompt | null>(null)
const promptForm = ref<Partial<AiPrompt>>({})

const filteredPrompts = computed(() => prompts.value.filter(p => {
  const matchSearch = !promptSearch.value || p.name.includes(promptSearch.value)
  const matchModule = promptModuleFilter.value === 'all' || p.module === promptModuleFilter.value
  return matchSearch && matchModule
}))

function promptModuleLabel(module: string) {
  const map: Record<string, string> = {
    medical_record: '门诊病历生成',
    prescription_review: '处方审核',
    exam_interpret: '检查结果解读',
    lab_interpret: '检验结果解读',
    triage: 'AI 分诊',
  }
  return map[module] || module
}

function openPromptAdd() {
  promptEditing.value = null
  promptForm.value = { name: '', module: 'medical_record', promptText: '', enabled: true }
  promptDialogOpen.value = true
}

function openPromptEdit(item: AiPrompt) {
  promptEditing.value = item
  promptForm.value = { ...item }
  promptDialogOpen.value = true
}

function savePrompt() {
  if (promptEditing.value) {
    Object.assign(promptEditing.value, promptForm.value)
  } else {
    const maxId = Math.max(...prompts.value.map(p => p.id), 0)
    prompts.value.push({ ...promptForm.value as AiPrompt, id: maxId + 1, updatedAt: new Date().toISOString().slice(0, 10) })
  }
  promptDialogOpen.value = false
}

function togglePrompt(item: AiPrompt) {
  item.enabled = !item.enabled
}

// ─── 疾病规则管理 ───
const diseaseExpanded = ref(false)
const diseaseSearch = ref('')
const diseaseDeptFilter = ref('all')
const diseaseDialogOpen = ref(false)
const diseaseEditing = ref<DiseaseRule | null>(null)
const diseaseForm = ref<Partial<DiseaseRule>>({})

const filteredDiseaseRules = computed(() => diseaseRules.value.filter(r => {
  const matchSearch = !diseaseSearch.value || r.diseaseName.includes(diseaseSearch.value)
  const matchDept = diseaseDeptFilter.value === 'all' || r.departmentId === diseaseDeptFilter.value
  return matchSearch && matchDept
}))

function openDiseaseAdd() {
  diseaseEditing.value = null
  diseaseForm.value = { diseaseName: '', departmentId: 'dept-001', departmentName: '神经内科', keywords: '', priority: 1, enabled: true }
  diseaseDialogOpen.value = true
}

function openDiseaseEdit(item: DiseaseRule) {
  diseaseEditing.value = item
  diseaseForm.value = { ...item }
  diseaseDialogOpen.value = true
}

function saveDisease() {
  const dept = depts.value.find(d => d.departmentId === Number(diseaseForm.value.departmentId))
  if (dept) {
    diseaseForm.value.departmentName = dept.name
  }
  if (diseaseEditing.value) {
    Object.assign(diseaseEditing.value, diseaseForm.value)
  } else {
    const maxId = Math.max(...diseaseRules.value.map(r => r.id), 0)
    diseaseRules.value.push({ ...diseaseForm.value as DiseaseRule, id: maxId + 1, updatedAt: new Date().toISOString().slice(0, 10) })
  }
  diseaseDialogOpen.value = false
}

function toggleDisease(item: DiseaseRule) {
  item.enabled = !item.enabled
}

// ─── 指标规则管理 ───
const indicatorExpanded = ref(false)
const indicatorSearch = ref('')
const indicatorTypeFilter = ref('all')
const indicatorDialogOpen = ref(false)
const indicatorEditing = ref<IndicatorRule | null>(null)
const indicatorForm = ref<Partial<IndicatorRule>>({})

const indicatorRows = computed(() => indicatorRules.value.map(rule => {
  const resultType = String(rule.resultType || (rule.itemType === 'exam' ? 'EXAM' : 'LAB')).toUpperCase()
  return {
    ...rule,
    resultType,
    itemType: resultType === 'EXAM' ? 'exam' : 'lab',
    itemName: rule.itemName || rule.indicatorName,
    normalRange: rule.normalRange || '',
    riskLevel: rule.riskLevel || '',
    abnormalKeywords: rule.abnormalKeywords || '',
  }
}))

const filteredIndicatorRules = computed(() => indicatorRows.value.filter(rule => {
  const q = indicatorSearch.value.trim()
  const haystack = `${rule.itemName || ''}${rule.indicatorName || ''}${rule.abnormalKeywords || ''}`
  const matchSearch = !q || haystack.includes(q)
  const matchType = indicatorTypeFilter.value === 'all' || rule.itemType === indicatorTypeFilter.value
  return matchSearch && matchType
}))

function openIndicatorAdd() {
  indicatorEditing.value = null
  indicatorForm.value = { indicatorName: '', itemType: 'lab', normalRange: '', unit: '', criticalLow: '', criticalHigh: '', enabled: true }
  indicatorDialogOpen.value = true
}

function openIndicatorEdit(item: IndicatorRule) {
  indicatorEditing.value = item
  indicatorForm.value = { ...item }
  indicatorDialogOpen.value = true
}

function saveIndicator() {
  if (indicatorEditing.value) {
    Object.assign(indicatorEditing.value, indicatorForm.value)
  } else {
    const maxId = Math.max(...indicatorRules.value.map(r => r.id), 0)
    indicatorRules.value.push({ ...indicatorForm.value as IndicatorRule, id: maxId + 1, updatedAt: new Date().toISOString().slice(0, 10) })
  }
  indicatorDialogOpen.value = false
}

function toggleIndicator(item: IndicatorRule) {
  item.enabled = !item.enabled
}

async function saveConfig() {
  try {
    const payload: any = {
      rag: { enabled: ragConfig.enabled, topK: ragConfig.topK },
      llm: {
        enabled: llmConfig.enabled,
        baseUrl: llmConfig.baseUrl,
        model: llmConfig.model,
        timeoutSeconds: llmConfig.timeoutSeconds,
      },
      embedding: {
        baseUrl: embConfig.baseUrl,
        model: embConfig.model,
        timeoutSeconds: embConfig.timeoutSeconds,
      },
      chroma: {
        baseUrl: chromaConfig.baseUrl,
        collectionName: chromaConfig.collectionName,
      },
      asr: {
        baseUrl: asrConfig.baseUrl,
        model: asrConfig.model,
      },
    }
    if (asrKeyEditing.value && asrConfig.apiKey) {
      payload.asr.apiKey = asrConfig.apiKey
    }
    // 仅在用户点击"修改"并填入了新 key 时发送
    if (llmKeyEditing.value && llmConfig.apiKey) {
      payload.llm.apiKey = llmConfig.apiKey
    }
    if (embKeyEditing.value && embConfig.apiKey) {
      payload.embedding.apiKey = embConfig.apiKey
    }
    await aiConfig.save(payload)
    showToast('配置已保存', 'success')
    // 重新加载
    await loadAiConfig()
    llmKeyEditing.value = false
    embKeyEditing.value = false
  } catch {
    showToast('配置保存失败', 'error')
  }
}

function showToast(msg: string, type?: string) {
  const toast = document.getElementById('toast')
  if (toast) {
    toast.textContent = msg
    toast.className = 'toast ' + type + ' show'
    setTimeout(() => { toast.className = 'toast ' + type }, 3000)
  }
}
</script>

<style scoped>
.config-row {
  display: flex; justify-content: space-between; align-items: center;
  padding: 12px 0; border-bottom: 1px solid var(--border);
}
.config-row:last-child { border-bottom: 0; }
.config-info { flex: 1; }
.config-label { font: 500 13px/1 var(--font-body); }
.config-desc { font: 400 12px/1.4 var(--font-body); color: var(--muted); margin-top: 2px; max-width: 400px; }

/* Toggle switch */
.toggle { position: relative; display: inline-block; width: 44px; height: 24px; flex-shrink: 0; cursor: pointer; }
.toggle input { opacity: 0; width: 0; height: 0; }
.toggle-slider {
  position: absolute; inset: 0; background: var(--border); border-radius: 12px;
  transition: background 0.2s;
}
.toggle-slider::before {
  content: ''; position: absolute; left: 3px; bottom: 3px;
  width: 18px; height: 18px; background: #fff; border-radius: 50%;
  transition: transform 0.2s;
}
.toggle input:checked + .toggle-slider { background: var(--accent); }
.toggle input:checked + .toggle-slider::before { transform: translateX(20px); }

/* Threshold slider */
.threshold-input { display: flex; align-items: center; gap: 10px; }
.threshold-slider { flex: 1; -webkit-appearance: none; appearance: none; height: 4px; background: var(--border); border-radius: 2px; outline: none; }
.threshold-slider::-webkit-slider-thumb { -webkit-appearance: none; width: 18px; height: 18px; border-radius: 50%; background: var(--accent); cursor: pointer; }
.threshold-value { font: 500 13px/1 var(--font-body); min-width: 40px; color: var(--accent); }

.save-bar { display: flex; justify-content: center; padding: 20px 0 40px; }
.api-key-row { display: flex; gap: 8px; align-items: center; }
.api-key-row input { flex: 1; }
.btn-sm { padding: 6px 12px; font-size: 12px; border: 1px solid var(--border); border-radius: var(--radius); background: var(--surface); cursor: pointer; white-space: nowrap; }
.btn-sm:hover { background: var(--accent-soft); }
</style>
