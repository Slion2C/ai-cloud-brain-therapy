<template>
  <div class="ai-center-page">
    <header class="ai-center-hero">
      <div>
        <span class="ai-eyebrow">AI MANAGEMENT CENTER</span>
        <h2>AI 管理中心</h2>
        <p>统一查看 AI 场景、运行质量与管理建议，把模型输出推进到可验收的业务动作。</p>
      </div>
      <div class="ai-center-hero-actions">
        <span class="ai-center-updated">数据更新于 {{ updatedAt || '读取中' }}</span>
        <router-link class="ai-center-back" to="/" aria-label="返回运营总览"><el-icon><ArrowLeft /></el-icon><span>返回运营总览</span></router-link>
        <el-button :loading="loading" type="primary" @click="load">刷新总览</el-button>
      </div>
    </header>

    <section class="ai-center-status" aria-label="AI 服务状态">
      <div class="ai-center-status-main">
        <span class="ai-status-dot" :class="healthClass" />
        <div>
          <strong>{{ healthLabel }}</strong>
          <span>{{ healthDescription }}</span>
        </div>
      </div>
      <div class="ai-center-status-item"><span>启用场景</span><strong>{{ enabledScenes }}/{{ scenes.length || '—' }}</strong></div>
      <div class="ai-center-status-item"><span>真实调用</span><strong>{{ formatMetric(monitoring?.realCount) }}</strong></div>
      <div class="ai-center-status-item"><span>P95 响应</span><strong>{{ formatMetric(monitoring?.p95Millis, ' ms') }}</strong></div>
      <router-link class="ai-center-status-link" to="/ai/monitoring">查看运行监控 <span>→</span></router-link>
    </section>

    <section class="ai-center-metrics" aria-label="管理指标">
      <article v-for="metric in metrics" :key="metric.label" class="ai-center-metric">
        <div class="ai-center-metric-top"><span>{{ metric.label }}</span><span class="ai-center-metric-icon">{{ metric.icon }}</span></div>
        <strong>{{ metric.value }}</strong>
        <small>{{ metric.note }}</small>
      </article>
    </section>

    <div class="ai-center-grid">
      <section class="ai-center-panel ai-center-priority">
        <div class="ai-center-panel-heading">
          <div><span class="ai-eyebrow">DECISION QUEUE</span><h3>关键判断</h3></div>
          <router-link to="/ai/tasks">进入决策中心 →</router-link>
        </div>
        <p class="ai-center-panel-note">只展示需要主管确认的跨业务异常，同一主题自动合并；明细在对应业务页面处理。</p>
        <div v-if="pendingInsights.length" class="ai-center-insights">
          <article v-for="insight in pendingInsights" :key="insight.id" class="ai-center-insight">
            <div class="ai-center-insight-meta"><span class="ai-tag">{{ sceneNames[insight.scene] || insight.scene }}</span><time>{{ formatDate(insight.createdAt) }}</time></div>
            <h4>{{ insight.title }}</h4>
            <p>{{ insight.evidence }}</p>
            <router-link to="/ai/tasks">打开建议队列 →</router-link>
          </article>
        </div>
        <div v-else class="ai-center-empty"><span>✓</span><strong>当前没有待确认判断</strong><p>可以先到业务概览刷新分析，或检查 AI 场景是否已启用。</p><router-link to="/">打开业务概览 →</router-link></div>
      </section>

      <section class="ai-center-panel ai-center-signals">
        <div class="ai-center-panel-heading"><div><span class="ai-eyebrow">RUNTIME SIGNALS</span><h3>运行信号</h3></div><router-link to="/ai-logs">原始日志 →</router-link></div>
        <div class="ai-center-signal-list">
          <div class="ai-center-signal"><span class="signal-label"><i class="signal-mark signal-mark-real" />真实调用记录</span><strong>{{ formatMetric(monitoring?.realCount) }}</strong></div>
          <div class="ai-center-signal"><span class="signal-label"><i class="signal-mark signal-mark-mock" />模拟或规则响应</span><strong>{{ formatMetric(monitoring?.mockCount) }}</strong></div>
          <div class="ai-center-signal"><span class="signal-label"><i class="signal-mark signal-mark-success" />无错误记录占比</span><strong>{{ formatMetric(monitoring?.successRate, '%') }}</strong></div>
        </div>
        <div class="ai-center-signal-note"><span>当前口径</span><p>{{ monitoring?.note || '正在读取运行指标。' }}</p></div>
        <router-link class="ai-center-outline-link" to="/ai/config">管理 AI 场景与分析要求 <span>→</span></router-link>
      </section>
    </div>

    <section class="ai-center-panel ai-center-pipeline">
      <div class="ai-center-panel-heading"><div><span class="ai-eyebrow">ACTION LOOP</span><h3>从建议到验收</h3></div><router-link to="/ai/outcomes">查看成效看板 →</router-link></div>
      <div class="ai-center-pipeline-track">
        <div v-for="(step, index) in pipeline" :key="step.label" class="ai-center-pipeline-step">
          <div class="ai-center-pipeline-number">0{{ index + 1 }}</div>
          <strong>{{ formatMetric(step.value) }}</strong>
          <span>{{ step.label }}</span>
          <small>{{ step.note }}</small>
        </div>
      </div>
      <div class="ai-center-progress" aria-label="任务完成进度"><span :style="{ width: completionWidth }" /></div>
      <p class="ai-center-pipeline-note">{{ outcomes?.note || '建议采纳与任务完成情况将在有记录后显示。' }}</p>
    </section>

    <section class="ai-center-panel ai-center-scenes">
      <div class="ai-center-panel-heading"><div><span class="ai-eyebrow">SCENE GOVERNANCE</span><h3>场景治理</h3></div><router-link to="/ai/config">全部配置 →</router-link></div>
      <div class="ai-center-scene-grid">
        <article v-for="scene in scenes" :key="scene.scene" class="ai-center-scene">
          <div class="ai-center-scene-top"><span class="ai-center-scene-icon">{{ sceneIcons[scene.scene] || '✦' }}</span><span class="scene-state" :class="scene.enabled ? 'is-on' : 'is-off'">{{ scene.enabled ? '已启用' : '未启用' }}</span></div>
          <h4>{{ sceneNames[scene.scene] || scene.scene }}</h4>
          <p>{{ scene.enabled ? (scene.instruction || '使用默认分析要求') : '启用后可在对应业务页面生成分析与建议' }}</p>
          <router-link :to="sceneRoutes[scene.scene] || '/ai/config'">进入场景 <span>→</span></router-link>
        </article>
        <div v-if="!scenes.length && !loading" class="ai-center-empty ai-center-scenes-empty"><strong>暂无场景配置</strong><p>请刷新或检查配置服务。</p></div>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { ArrowLeft } from '@element-plus/icons-vue'
import { defaultScope, formatMetric, intelligence, localDate, sceneNames, type Insight, type SceneConfig, type Task } from '@/api/intelligence'

interface Monitoring { realCount: number; mockCount: number; successRate: number | null; p95Millis: number | null; cost: number | null; note: string }
interface Outcomes { suggestions: number; accepted: number; rejected: number; adoptionRate: number | null; tasks: number; completed: number; completionRate: number | null; note: string }

const tasks = ref<Task[]>([])
const insights = ref<Insight[]>([])
const scenes = ref<SceneConfig[]>([])
const monitoring = ref<Monitoring>()
const outcomes = ref<Outcomes>()
const loading = ref(false)
const updatedAt = ref('')

const sceneIcons: Record<string, string> = { OVERVIEW: '◒', SCHEDULES: '◷', DRUGS: '＋', PRESCRIPTIONS: '⌁', VISITS: '⌁' }
const sceneRoutes: Record<string, string> = { OVERVIEW: '/', SCHEDULES: '/schedules', DRUGS: '/drugs', PRESCRIPTIONS: '/statistics/prescriptions', VISITS: '/statistics/visits' }

const pendingInsights = computed(() => insights.value.filter(item => item.decision === 'PENDING').slice(0, 3))
const enabledScenes = computed(() => scenes.value.filter(scene => scene.enabled).length)
const activeTasks = computed(() => tasks.value.filter(task => !['COMPLETED', 'CANCELLED'].includes(task.status)).length)
const completionWidth = computed(() => `${Math.min(100, Math.max(0, outcomes.value?.completionRate || 0))}%`)
const healthClass = computed(() => monitoring.value?.mockCount && monitoring.value.mockCount > 0 ? 'is-warning' : monitoring.value?.realCount ? 'is-good' : 'is-idle')
const healthLabel = computed(() => healthClass.value === 'is-good' ? 'AI 服务运行正常' : healthClass.value === 'is-warning' ? '存在模拟或规则响应' : '等待运行数据')
const healthDescription = computed(() => healthClass.value === 'is-good' ? '最近窗口内已有真实服务记录' : healthClass.value === 'is-warning' ? '请在运行监控中核对来源' : '还没有可用的调用记录')
const metrics = computed(() => [
  { label: '待确认判断', value: formatMetric(pendingInsights.value.length), note: '按业务主题合并', icon: '!' },
  { label: '进行中任务', value: formatMetric(activeTasks.value), note: '等待处理或验收', icon: '↗' },
  { label: '建议采纳率', value: formatMetric(outcomes.value?.adoptionRate, '%'), note: '已决定建议中的采纳比例', icon: '◎' },
  { label: '任务完成率', value: formatMetric(outcomes.value?.completionRate, '%'), note: '已完成任务 / 全部任务', icon: '✓' },
])
const pipeline = computed(() => [
  { label: '发现建议', value: outcomes.value?.suggestions, note: '最近 500 条' },
  { label: '采纳转任务', value: outcomes.value?.accepted, note: '已进入执行' },
  { label: '验收完成', value: outcomes.value?.completed, note: '已有结果记录' },
])

function formatDate(value?: string) { return value ? value.replace('T', ' ').slice(0, 16) : '—' }

async function load() {
  loading.value = true
  try {
    const scope = defaultScope('OVERVIEW')
    const query = new URLSearchParams({ startDate: scope.startDate, endDate: localDate() })
    const [taskData, insightData, sceneData, monitoringData, outcomeData] = await Promise.all([
      intelligence<Task[]>('/tasks'),
      intelligence<Insight[]>('/insights'),
      intelligence<SceneConfig[]>('/scenes'),
      intelligence<Monitoring>(`/monitoring?${query}`),
      intelligence<Outcomes>('/outcomes'),
    ])
    tasks.value = taskData
    insights.value = insightData
    scenes.value = sceneData
    monitoring.value = monitoringData
    outcomes.value = outcomeData
    updatedAt.value = formatDate(new Date().toISOString())
  } catch (error: any) {
    ElMessage.error(error.message || 'AI 管理中心数据加载失败')
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>
