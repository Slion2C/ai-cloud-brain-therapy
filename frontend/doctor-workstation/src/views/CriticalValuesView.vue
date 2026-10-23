<template>
  <section class="critical">
    <header class="head">
      <div>
        <h2>危急值</h2>
        <p>您开立的检验中出现的危急值。阈值由检验科按本院危急值制度设定。请尽快处置，并在这里填写处置说明完成确认。</p>
      </div>
      <button type="button" :disabled="loading" @click="load">刷新</button>
    </header>

    <div class="tabs" role="tablist" aria-label="危急值范围">
      <button v-for="t in TABS" :key="t.key" type="button" role="tab" :aria-selected="tab === t.key" :class="{ active: tab === t.key }" @click="tab = t.key">
        {{ t.label }}<span class="count">{{ t.key === 'OPEN' ? openCount : events.length }}</span>
      </button>
    </div>

    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-else-if="loading && !events.length" class="empty" role="status">正在加载…</p>
    <p v-else-if="!shown.length" class="empty">{{ tab === 'OPEN' ? '没有待确认的危急值。' : '暂无危急值记录。' }}</p>

    <ul v-else class="list">
      <li v-for="e in shown" :key="e.id" class="item" :class="{ open: e.status === 'OPEN' }">
        <div class="row">
          <strong>{{ e.patientName }} · {{ e.itemName }}</strong>
          <span class="tag" :class="e.status === 'OPEN' ? 'tag-open' : 'tag-done'">{{ e.status === 'OPEN' ? '待确认' : '已确认' }}</span>
        </div>
        <p class="value">
          {{ e.indicatorName }} <b>{{ e.value }} {{ e.unit }}</b>
          <span class="dir">{{ e.direction === 'HIGH' ? '高于' : '低于' }}危急值（{{ e.threshold }}）</span>
        </p>
        <p class="meta">报告时间 {{ fmt(e.createdAt) }}<template v-if="e.ackedAt"> · 确认时间 {{ fmt(e.ackedAt) }}</template></p>
        <p v-if="e.ackNote" class="meta">处置说明：{{ e.ackNote }}</p>
        <form v-if="e.status === 'OPEN'" class="ack" @submit.prevent="ack(e)">
          <label :for="`ack-${e.id}`">处置说明</label>
          <input :id="`ack-${e.id}`" v-model="notes[e.id]" maxlength="500" placeholder="如：已电话通知患者返院，已复查" :disabled="busy === e.id" />
          <button type="submit" class="primary" :disabled="busy === e.id || !(notes[e.id] || '').trim()">确认已处置</button>
        </form>
      </li>
    </ul>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ackLabCriticalValue, fetchLabCriticalValues, type LabCriticalEvent } from '@/api/client'

const TABS = [{ key: 'OPEN', label: '待确认' }, { key: 'ALL', label: '全部' }] as const
const tab = ref<'OPEN' | 'ALL'>('OPEN')
const events = ref<LabCriticalEvent[]>([])
const loading = ref(false), error = ref(''), busy = ref<number | null>(null)
const notes = reactive<Record<number, string>>({})
const openCount = computed(() => events.value.filter(e => e.status === 'OPEN').length)
const shown = computed(() => tab.value === 'OPEN' ? events.value.filter(e => e.status === 'OPEN') : events.value)

function fmt(v: string) { return v ? v.replace('T', ' ').slice(0, 16) : '' }

async function load() {
  loading.value = true; error.value = ''
  try { events.value = await fetchLabCriticalValues('ALL') }
  catch (e) { error.value = (e as Error).message } finally { loading.value = false }
}
async function ack(e: LabCriticalEvent) {
  busy.value = e.id; error.value = ''
  try {
    const next = await ackLabCriticalValue(e.id, (notes[e.id] || '').trim())
    events.value = events.value.map(x => x.id === e.id ? next : x)
  } catch (err) { error.value = (err as Error).message } finally { busy.value = null }
}
onMounted(load)
</script>

<style scoped>
.critical { max-width: 960px; margin: 0 auto; display: flex; flex-direction: column; gap: 14px; }
.head { display: flex; justify-content: space-between; align-items: flex-start; gap: 16px; }
.head h2 { margin: 0 0 6px; font-size: 20px; }
.head p { margin: 0; color: var(--muted); font-size: 13px; line-height: 1.6; }
button { height: 34px; padding: 0 14px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--fg); cursor: pointer; font: inherit; }
button:disabled { opacity: .55; cursor: not-allowed; }
button.primary { background: var(--danger); border-color: var(--danger); color: #fff; font-weight: 600; }
button:focus-visible, input:focus-visible { outline: 2px solid var(--accent); outline-offset: 2px; }
.tabs { display: flex; gap: 8px; }
.tabs button { border-radius: 999px; color: var(--muted); }
.tabs button.active { background: var(--accent); border-color: var(--accent); color: #fff; }
.count { margin-left: 6px; font-size: 12px; }
.list { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 10px; }
.item { padding: 14px 16px; border: 1px solid var(--border); border-radius: var(--radius-md); background: var(--surface); display: flex; flex-direction: column; gap: 6px; }
.item.open { border-left: 4px solid var(--danger); }
.row { display: flex; justify-content: space-between; align-items: center; gap: 8px; }
.tag { font-size: 12px; padding: 2px 10px; border-radius: 999px; }
.tag-open { background: var(--danger-soft); color: var(--danger); }
.tag-done { background: var(--success-soft); color: var(--success); }
.value { margin: 0; font-size: 15px; }
.value b { color: var(--danger); }
.dir { margin-left: 6px; font-size: 13px; color: var(--muted); }
.meta { margin: 0; font-size: 12px; color: var(--muted); }
.ack { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; margin-top: 4px; }
.ack label { font-size: 13px; color: var(--muted); }
.ack input { flex: 1; min-width: 200px; height: 34px; padding: 0 10px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--fg); font: inherit; }
.error { color: var(--danger); margin: 0; }
.empty { color: var(--muted); margin: 0; }
</style>
