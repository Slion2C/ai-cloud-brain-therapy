<template>
  <div class="ai-page ai-config-page">
    <header class="ai-page-header">
      <div><span class="ai-eyebrow">AI · 场景治理</span><h2>AI 应用配置</h2><p>管理业务页面的 AI 解读，并验证实际输出。</p></div>
      <div class="ai-config-header-actions">
        <router-link to="/system-config" class="btn btn-outline">模型与知识检索配置</router-link>
        <el-button :icon="Refresh" :loading="loading" :disabled="!!saving" @click="load">刷新</el-button>
      </div>
    </header>
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
    <div v-if="loading && !configs.length" class="ai-config-loading" role="status">正在读取场景配置…</div>
    <template v-else>
      <div class="ai-config-summary">
        <div><span>已启用场景</span><strong>{{ enabledCount }} / {{ configs.length }}</strong></div>
        <div><span>待保存修改</span><strong>{{ dirtyCount }}</strong></div>
        <router-link to="/ai/monitoring">查看运行监控 <el-icon><ArrowRight /></el-icon></router-link>
      </div>
      <div class="ai-config-list">
        <section v-for="config in configs" :key="config.scene" class="ai-config-scene">
          <div class="ai-config-scene-top">
            <div><h3>{{ sceneNames[config.scene] }}</h3><p>{{ sceneDetails[config.scene].description }}</p></div>
            <div class="ai-config-state"><span :class="config.enabled ? 'is-on' : 'is-off'">{{ config.enabled ? '启用' : '停用' }}</span><el-switch v-model="config.enabled" :aria-label="`${sceneNames[config.scene]}启用状态`" :disabled="!!saving || loading" /></div>
          </div>
          <div class="ai-config-scene-body">
            <div class="ai-config-setting">
              <label :for="`instruction-${config.scene}`">分析补充要求 <span>选填</span></label>
              <el-input :id="`instruction-${config.scene}`" v-model="config.instruction" type="textarea" :rows="3" maxlength="2000" show-word-limit :disabled="!!saving" placeholder="例如：先列出数据依据，再说明异常口径和需要核实的事项" />
              <small>仅影响 AI 解读措辞；业务统计和规则建议仍按原口径生成。</small>
            </div>
            <div class="ai-config-side">
              <div class="ai-config-meta"><span>配置版本</span><strong>{{ config.revision }}</strong></div>
              <div class="ai-config-meta"><span>相关页面</span><router-link :to="sceneDetails[config.scene].route">{{ sceneDetails[config.scene].entry }} <el-icon><ArrowRight /></el-icon></router-link></div>
              <div class="ai-config-meta"><span>保存状态</span><strong :class="isDirty(config) ? 'ai-config-pending' : ''">{{ isDirty(config) ? '有未保存修改' : '已保存' }}</strong></div>
            </div>
          </div>
          <div class="ai-config-scene-actions">
            <el-button type="primary" :loading="saving === config.scene" :disabled="!!saving || loading || !isDirty(config)" @click="save(config)">保存更改</el-button>
            <el-button :disabled="!!saving || !isDirty(config)" @click="restore(config)">撤销修改</el-button>
            <el-button :icon="ChatLineSquare" :disabled="!!saving || !saved[config.scene]?.enabled || isDirty(config)" @click="openTest(config)">测试解读</el-button>
          </div>
        </section>
        <p v-if="!configs.length && !error" class="ai-empty">暂无场景配置</p>
      </div>
    </template>
    <el-dialog v-model="testOpen" :title="`${activeScene ? sceneNames[activeScene] : ''} · 测试解读`" width="min(620px, 94vw)" destroy-on-close :close-on-click-modal="!testing" :show-close="!testing">
      <div class="ai-config-test">
        <p class="ai-config-test-note">使用真实业务统计调用已保存的场景配置。测试可能生成规则建议记录；不会自动创建任务。</p>
        <div class="ai-config-dates"><label>开始日期<input v-model="startDate" type="date" class="form-control" /></label><label>结束日期<input v-model="endDate" type="date" class="form-control" /></label></div>
        <label for="ai-config-question">测试问题</label>
        <el-input id="ai-config-question" v-model="question" type="textarea" :rows="3" maxlength="2000" show-word-limit />
        <el-alert v-if="testError" :title="testError" type="error" :closable="false" show-icon />
        <div v-if="testAnswer" class="ai-config-result" aria-live="polite"><div><strong>{{ testAnswer.modelUsed ? '模型已返回' : '未获得模型解读' }}</strong><span>{{ testAnswer.model || testAnswer.status }} · {{ testDuration }} 秒</span></div><p>{{ testAnswer.text }}</p></div>
      </div>
      <template #footer><el-button :disabled="testing" @click="testOpen = false">关闭</el-button><el-button type="primary" :loading="testing" :disabled="!question.trim() || !startDate || !endDate" @click="runTest">运行测试</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { onBeforeRouteLeave } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowRight, ChatLineSquare, Refresh } from '@element-plus/icons-vue'
import { defaultScope, explain, intelligence, sceneNames, type Answer, type Scene, type SceneConfig } from '@/api/intelligence'

const sceneDetails: Record<Scene, { description: string; entry: string; route: string }> = {
  OVERVIEW: { description: '解释挂号、处方风险与库存概览。', entry: '运营概览', route: '/' },
  SCHEDULES: { description: '结合排班和号源数据说明覆盖情况。', entry: '排班管理', route: '/schedules' },
  DRUGS: { description: '解读当前库存预警及药品核查重点。', entry: '药品管理', route: '/drugs' },
  PRESCRIPTIONS: { description: '解释审方风险分布，供专业人员复核。', entry: '处方风险', route: '/statistics/prescriptions' },
  VISITS: { description: '解读门诊趋势和数据充分时的统计预测。', entry: '门诊趋势', route: '/statistics/visits' },
}
const configs = ref<SceneConfig[]>([])
const saved = ref<Partial<Record<Scene, SceneConfig>>>({})
const loading = ref(false)
const saving = ref<Scene | ''>('')
const error = ref('')
const testOpen = ref(false)
const testing = ref(false)
const activeScene = ref<Scene>()
const question = ref('请根据当前数据说明最值得关注的问题、证据和下一步建议。')
const startDate = ref('')
const endDate = ref('')
const testAnswer = ref<Answer>()
const testError = ref('')
const testDuration = ref('')

const enabledCount = computed(() => Object.values(saved.value).filter(config => config?.enabled).length)
const dirtyCount = computed(() => configs.value.filter(isDirty).length)
function isDirty(config: SceneConfig) {
  const original = saved.value[config.scene]
  return !!original && (original.enabled !== config.enabled || original.instruction !== config.instruction)
}
function restore(config: SceneConfig) {
  const original = saved.value[config.scene]
  if (original) Object.assign(config, original)
}
async function load() {
  if (dirtyCount.value) {
    try { await ElMessageBox.confirm('刷新会丢弃未保存的修改，继续吗？', '确认刷新', { type: 'warning' }) }
    catch { return }
  }
  loading.value = true
  error.value = ''
  try {
    const result = await intelligence<SceneConfig[]>('/scenes')
    configs.value = result
    saved.value = Object.fromEntries(result.map(config => [config.scene, { ...config }])) as Partial<Record<Scene, SceneConfig>>
  } catch (e) { error.value = (e as Error).message }
  finally { loading.value = false }
}
async function save(config: SceneConfig) {
  saving.value = config.scene
  error.value = ''
  try {
    const result = await intelligence<SceneConfig>('/scenes', { ...config })
    Object.assign(config, result)
    saved.value[config.scene] = { ...result }
    ElMessage.success('场景配置已保存')
  } catch (e) { error.value = (e as Error).message }
  finally { saving.value = '' }
}
function openTest(config: SceneConfig) {
  activeScene.value = config.scene
  const scope = defaultScope(config.scene)
  startDate.value = scope.startDate
  endDate.value = scope.endDate
  testAnswer.value = undefined
  testError.value = ''
  testOpen.value = true
}
async function runTest() {
  if (!activeScene.value || testing.value) return
  if (startDate.value > endDate.value) { testError.value = '结束日期不能早于开始日期'; return }
  testing.value = true
  testError.value = ''
  testAnswer.value = undefined
  const started = performance.now()
  try {
    testAnswer.value = await explain({ scene: activeScene.value, startDate: startDate.value, endDate: endDate.value }, question.value.trim())
    testDuration.value = ((performance.now() - started) / 1000).toFixed(1)
  } catch (e) { testError.value = (e as Error).message }
  finally { testing.value = false }
}
onMounted(load)
onBeforeRouteLeave(async () => {
  if (!dirtyCount.value) return true
  try { await ElMessageBox.confirm('有未保存的场景修改，确定离开吗？', '确认离开', { type: 'warning' }); return true }
  catch { return false }
})
</script>
