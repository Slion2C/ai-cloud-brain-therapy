<template>
  <section class="section">
    <div class="container portal-stack health-trends-page">
      <div class="page-head">
        <div>
          <p class="eyebrow">健康数据</p>
          <h1 class="h1">健康趋势</h1>
          <p class="lead">把每次测量放在时间线上，快速了解近期变化。</p>
        </div>
        <div v-if="items.length" class="trend-updated">
          <span class="trend-updated-dot" aria-hidden="true"></span>
          <span>数据来自健康记录</span>
        </div>
      </div>

      <div v-if="loading" class="portal-card portal-empty" role="status">正在读取健康记录…</div>
      <div v-else-if="error" class="portal-error" role="alert">
        <span>健康记录加载失败</span>
        <button class="btn btn-secondary" type="button" @click="load">重试</button>
      </div>
      <div v-else-if="!groups.length" class="portal-card portal-empty">
        暂无健康指标记录。产生监测记录后，将在这里展示。
      </div>

      <template v-else>
        <div class="trend-toolbar" aria-label="趋势筛选">
          <div class="range-switch" role="group" aria-label="时间范围">
            <button v-for="option in rangeOptions" :key="option.days" type="button" :class="{ selected: rangeDays === option.days }" @click="rangeDays = option.days">{{ option.label }}</button>
          </div>
          <button class="export-button" type="button" @click="exportSelected">导出当前指标</button>
        </div>
        <div class="metric-grid" aria-label="指标摘要">
          <button
            v-for="group in groups"
            :key="group.key"
            class="metric-summary"
            :class="{ selected: selectedKey === group.key }"
            type="button"
            @click="selectMetric(group.key)"
          >
            <span class="metric-summary-top">
              <span class="metric-summary-name">{{ group.name }}</span>
              <span class="metric-summary-status" :class="statusClass(group.items[0]?.status)">
                {{ statusLabel(group.items[0]?.status) }}
              </span>
            </span>
            <strong class="metric-summary-value">{{ group.items[0]?.metricValue }} <small>{{ group.unit }}</small></strong>
            <span class="metric-summary-date">最近记录 {{ formatDate(group.items[0]?.date) }}</span>
          </button>
        </div>

        <article v-if="selectedGroup" class="portal-card trend-chart-card">
          <div class="portal-card-head chart-card-head">
            <div>
              <p class="eyebrow">趋势图</p>
              <h2>{{ selectedGroup.name }}变化</h2>
              <p class="portal-muted chart-subtitle">共 {{ selectedGroup.items.length }} 条记录 · 单位 {{ selectedGroup.unit || '未标注' }}</p>
            </div>
            <div class="chart-legend" aria-label="图例">
              <span v-for="series in chartSeries" :key="series.index" class="legend-item">
                <i class="legend-line" :class="`series-${series.index}`"></i>{{ series.label }}
              </span>
              <span class="legend-item"><i class="legend-dot abnormal"></i>异常记录</span>
            </div>
          </div>

          <div v-if="chartPoints.length" class="chart-layout">
            <div class="chart-scroll" aria-label="健康指标折线图">
              <svg class="trend-chart" viewBox="0 0 760 300" role="img" :aria-label="`${selectedGroup.name}趋势折线图`">
                <g class="chart-grid-lines">
                  <line v-for="line in yGridLines" :key="line.value" x1="62" :y1="line.y" x2="736" :y2="line.y"></line>
                </g>
                <g class="chart-y-labels">
                  <text v-for="line in yGridLines" :key="`label-${line.value}`" x="52" :y="line.y + 4" text-anchor="end">{{ formatNumber(line.value) }}</text>
                </g>
                <rect v-if="referenceBand" class="reference-band" x="62" :y="referenceBand.y" width="674" :height="referenceBand.height" rx="4"></rect>
                <line class="chart-axis" x1="62" y1="250" x2="736" y2="250"></line>
                <g v-for="point in chartPoints" :key="`x-${point.index}`" class="chart-x-label">
                  <text v-if="point.showLabel" :x="point.x" y="275" text-anchor="middle">{{ point.shortDate }}</text>
                </g>
                <g v-for="series in chartSeries" :key="`path-${series.index}`">
                  <path class="trend-path" :class="`series-${series.index}`" :stroke="series.index === 0 ? '#078760' : '#5B6FD8'" :d="series.path"></path>
                  <g v-for="point in chartPoints" :key="`${series.index}-${point.index}`">
                    <circle
                      v-if="point.values[series.index] !== undefined"
                      class="trend-point"
                      :class="[{ abnormal: point.item.status === 'ABNORMAL' }, `series-${series.index}`]"
                      :stroke="point.item.status === 'ABNORMAL' ? '#D66352' : series.index === 0 ? '#078760' : '#5B6FD8'"
                      :fill="point.item.status === 'ABNORMAL' ? '#D66352' : '#FFFFFF'"
                      :cx="point.x"
                      :cy="point.y[series.index]"
                      r="6"
                      tabindex="0"
                      role="button"
                      :aria-label="`${selectedGroup.name}，${point.item.date}，${point.item.metricValue}`"
                      @click="selectPoint(point.index)"
                      @keydown.enter="selectPoint(point.index)"
                    ></circle>
                  </g>
                </g>
              </svg>
            </div>

            <aside class="point-detail" aria-live="polite">
              <p class="eyebrow">选中记录</p>
              <strong>{{ activePoint?.item.metricValue }} <small>{{ selectedGroup.unit }}</small></strong>
              <span>{{ formatDate(activePoint?.item.date) }}</span>
              <span class="point-status" :class="statusClass(activePoint?.item.status)">
                {{ statusLabel(activePoint?.item.status) }}
              </span>
              <p v-if="activePoint?.item.status === 'ABNORMAL'" class="point-warning">记录标记异常，请结合医生意见判断。</p>
            </aside>
          </div>
          <div v-else class="chart-unavailable">当前指标暂时无法转换为数值图表，详细记录仍可查看。</div>

          <div class="chart-caption">
            <span>横轴：记录日期</span>
            <span>纵轴：测量值</span>
            <span v-if="selectedStats">平均 {{ formatNumber(selectedStats.average) }} · 范围 {{ formatNumber(selectedStats.minimum) }} - {{ formatNumber(selectedStats.maximum) }}</span>
          </div>
        </article>

        <details v-if="selectedGroup" open class="portal-card records-card">
          <summary class="portal-card-head records-summary">
            <div>
              <p class="eyebrow">明细记录</p>
              <h2>{{ selectedGroup.name }}记录</h2>
            </div>
            <span class="records-summary-side"><span class="record-count">{{ selectedGroup.items.length }} 条</span><span class="records-chevron" aria-hidden="true">⌄</span></span>
          </summary>
          <div class="metric-table">
            <table>
              <thead>
                <tr><th scope="col">日期</th><th scope="col">测量结果</th><th scope="col">评估状态</th></tr>
              </thead>
              <tbody>
                <tr v-for="(item, index) in visibleRecords" :key="`${item.date}-${index}`">
                  <td>{{ formatDate(item.date) }}</td>
                  <td><strong>{{ item.metricValue }}</strong> <span class="portal-muted">{{ item.unit }}</span></td>
                  <td><span class="table-status" :class="statusClass(item.status)">{{ statusLabel(item.status) }}</span></td>
                </tr>
              </tbody>
            </table>
          </div>
          <button v-if="selectedGroup.items.length > 3" class="records-toggle" type="button" @click="showAllRecords = !showAllRecords">
            {{ showAllRecords ? '收起较早记录' : `查看全部 ${selectedGroup.items.length} 条记录` }}
          </button>
        </details>

        <p class="portal-muted trend-disclaimer">指标记录不代表诊断。请结合医生正式报告和面诊意见理解测量结果。</p>
      </template>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useHealth } from '@/composables/useHealth'
import type { HealthTrendItem } from '@/types'

type MetricGroup = {
  key: string
  name: string
  unit: string
  items: HealthTrendItem[]
  chartItems: HealthTrendItem[]
}

type ChartPoint = {
  index: number
  item: HealthTrendItem
  values: number[]
  x: number
  y: number[]
  shortDate: string
  showLabel: boolean
}

const { getHealthTrend } = useHealth()
const items = ref<HealthTrendItem[]>([])
const loading = ref(false)
const error = ref(false)
const selectedKey = ref('')
const activeIndex = ref(0)
const showAllRecords = ref(false)
const rangeDays = ref(30)
const latestDate = ref('')
let requestSequence = 0
const rangeOptions = [{ label: '近 7 天', days: 7 }, { label: '近 30 天', days: 30 }, { label: '近 90 天', days: 90 }]

const filteredItems = computed(() => {
  if (!items.value.length || !latestDate.value) return []
  const from = shiftDate(latestDate.value, -(rangeDays.value - 1))
  return items.value.filter(item => {
    const date = dateKey(item.measuredAt || item.date)
    return date >= from && date <= latestDate.value
  })
})

const groups = computed<MetricGroup[]>(() => {
  const grouped = new Map<string, HealthTrendItem[]>()
  for (const item of filteredItems.value) {
    const key = `${item.metricName}|${item.unit}`
    const group = grouped.get(key) || []
    group.push(item)
    grouped.set(key, group)
  }
  return [...grouped.entries()]
    .map(([key, values]) => {
      const sorted = [...values].sort((a, b) => b.date.localeCompare(a.date))
      return { key, name: sorted[0]?.metricName || '', unit: sorted[0]?.unit || '', items: sorted, chartItems: [...sorted].reverse() }
    })
    .sort((a, b) => (b.items[0]?.date || '').localeCompare(a.items[0]?.date || ''))
})

const selectedGroup = computed(() => groups.value.find(group => group.key === selectedKey.value) || groups.value[0])
const visibleRecords = computed(() => showAllRecords.value ? (selectedGroup.value?.items || []) : (selectedGroup.value?.items || []).slice(0, 3))

const chartPoints = computed<ChartPoint[]>(() => {
  const source = selectedGroup.value?.chartItems || []
  const points = source
    .map((item, index) => ({ item, index, values: parseMetricValues(item.valueNumeric ?? item.metricValue) }))
    .filter(point => point.values.length > 0)
  if (!points.length) return []
  const allValues = points.flatMap(point => point.values)
  const min = Math.min(...allValues)
  const max = Math.max(...allValues)
  const range = Math.max(max - min, Math.abs(max || 1) * 0.12, 1)
  const chartMin = min - range * 0.16
  const chartMax = max + range * 0.16
  const width = 674
  const height = 216
  const labelStep = Math.max(1, Math.ceil((points.length - 1) / 6))
  return points.map((point, pointIndex) => {
    const x = points.length === 1 ? 399 : 62 + (pointIndex / (points.length - 1)) * width
    const y = point.values.map(value => 250 - ((value - chartMin) / (chartMax - chartMin)) * height)
    return { ...point, index: pointIndex, x, y, shortDate: shortDate(point.item.date), showLabel: pointIndex % labelStep === 0 || pointIndex === points.length - 1 }
  })
})

const yScale = computed(() => {
  const values = chartPoints.value.flatMap(point => point.values)
  const min = values.length ? Math.min(...values) : 0
  const max = values.length ? Math.max(...values) : 1
  const range = Math.max(max - min, Math.abs(max || 1) * 0.12, 1)
  return { min: min - range * 0.16, max: max + range * 0.16 }
})

const yGridLines = computed(() => Array.from({ length: 5 }, (_, index) => {
  const value = yScale.value.max - (index / 4) * (yScale.value.max - yScale.value.min)
  return { value, y: 34 + index * 54 }
}))

const chartSeries = computed(() => {
  const count = Math.max(1, ...chartPoints.value.map(point => point.values.length))
  const labels = count > 1 ? ['收缩压', '舒张压'] : [selectedGroup.value?.name || '测量值']
  return Array.from({ length: count }, (_, seriesIndex) => ({
    index: seriesIndex,
    label: labels[seriesIndex] || `数值 ${seriesIndex + 1}`,
    path: chartPoints.value
      .filter(point => point.values[seriesIndex] !== undefined)
      .map((point, pathIndex) => `${pathIndex ? 'L' : 'M'} ${point.x.toFixed(2)} ${point.y[seriesIndex]!.toFixed(2)}`)
      .join(' '),
  }))
})

const selectedStats = computed(() => {
  const values = chartPoints.value.flatMap(point => point.values)
  if (!values.length) return null
  return { average: values.reduce((sum, value) => sum + value, 0) / values.length, minimum: Math.min(...values), maximum: Math.max(...values) }
})

const referenceBand = computed(() => {
  const ranges = (selectedGroup.value?.items || []).map(item => item.referenceRange).filter(range => range?.low != null && range?.high != null)
  const range = ranges[0]
  if (!range || range.low == null || range.high == null) return null
  const top = chartY(range.high)
  const bottom = chartY(range.low)
  return { y: Math.min(top, bottom), height: Math.max(3, Math.abs(bottom - top)) }
})

const activePoint = computed(() => chartPoints.value[activeIndex.value] || chartPoints.value[chartPoints.value.length - 1])

watch(groups, value => {
  if (!value.some(group => group.key === selectedKey.value)) selectedKey.value = value[0]?.key || ''
  activeIndex.value = Math.max(0, chartPoints.value.length - 1)
}, { immediate: true })

watch(selectedKey, () => {
  activeIndex.value = Math.max(0, chartPoints.value.length - 1)
  showAllRecords.value = false
})
watch(rangeDays, () => {
  activeIndex.value = Math.max(0, chartPoints.value.length - 1)
  showAllRecords.value = false
  if (latestDate.value) void loadRange()
})

function parseMetricValues(value: string | number): number[] {
  if (typeof value === 'number' && Number.isFinite(value)) return [value]
  return String(value).match(/-?\d+(?:\.\d+)?/g)?.map(Number).filter(Number.isFinite) || []
}

function chartY(value: number) {
  return 250 - ((value - yScale.value.min) / (yScale.value.max - yScale.value.min)) * 216
}

function selectMetric(key: string) { selectedKey.value = key }
function selectPoint(index: number) { activeIndex.value = index }
function formatDate(date?: string) { return date ? date.replace('T', ' ').slice(0, 16) : '暂无日期' }
function shortDate(date: string) { return date.replace(/^\d{4}-/, '').replace('T', ' ').slice(0, 5) }
function formatNumber(value: number) { return Number.isInteger(value) ? String(value) : value.toFixed(1) }
function statusLabel(status?: string) { return status === 'ABNORMAL' ? '异常' : status === 'NORMAL' ? '正常' : '未评估' }
function statusClass(status?: string) { return status === 'ABNORMAL' ? 'abnormal' : status === 'NORMAL' ? 'normal' : 'unknown' }
function dateKey(value: string) { return value.slice(0, 10) }
function shiftDate(value: string, offsetDays: number) {
  const date = new Date(`${value}T00:00:00`)
  date.setDate(date.getDate() + offsetDays)
  return [date.getFullYear(), String(date.getMonth() + 1).padStart(2, '0'), String(date.getDate()).padStart(2, '0')].join('-')
}
function getLatestDate(values: HealthTrendItem[]) {
  return values.map(item => dateKey(item.measuredAt || item.date)).filter(value => /^\d{4}-\d{2}-\d{2}$/.test(value)).sort().pop() || ''
}

function exportSelected() {
  if (!selectedGroup.value) return
  const rows = [['日期', '指标', '结果', '单位', '状态'], ...selectedGroup.value.items.map(item => [item.date, item.metricName, String(item.metricValue), item.unit, statusLabel(item.status)])]
  const csv = rows.map(row => row.map(value => `"${String(value).replace(/"/g, '""')}"`).join(',')).join('\n')
  const url = URL.createObjectURL(new Blob([`\uFEFF${csv}`], { type: 'text/csv;charset=utf-8' }))
  const link = document.createElement('a')
  link.href = url
  link.download = `${selectedGroup.value.name}-健康趋势.csv`
  link.click()
  URL.revokeObjectURL(url)
}

async function load() {
  const sequence = ++requestSequence
  loading.value = true
  error.value = false
  try {
    const allItems = await getHealthTrend()
    if (sequence !== requestSequence) return
    latestDate.value = getLatestDate(allItems)
    items.value = allItems
  } catch {
    if (sequence === requestSequence) error.value = true
  } finally {
    if (sequence === requestSequence) loading.value = false
  }
}

async function loadRange() {
  if (!latestDate.value) return
  const sequence = ++requestSequence
  const to = latestDate.value
  const from = shiftDate(to, -(rangeDays.value - 1))
  loading.value = true
  error.value = false
  try {
    const rangeItems = await getHealthTrend({ from, to })
    if (sequence !== requestSequence) return
    items.value = rangeItems
  } catch {
    if (sequence === requestSequence) error.value = true
  } finally {
    if (sequence === requestSequence) loading.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.health-trends-page { gap: 20px; }
.trend-toolbar { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.range-switch { display: inline-flex; gap: 4px; padding: 4px; border: 1px solid var(--border); border-radius: 9px; background: var(--surface); }
.range-switch button { border: 0; border-radius: 6px; padding: 7px 12px; background: transparent; color: var(--muted); font: inherit; font-size: 13px; cursor: pointer; }
.range-switch button.selected { background: #e8f4ee; color: var(--accent); font-weight: 700; }
.export-button { border: 1px solid var(--border); border-radius: 8px; padding: 8px 12px; background: var(--surface); color: var(--accent); font: inherit; font-size: 13px; cursor: pointer; }
.export-button:hover { border-color: var(--accent); }
.page-head { display: flex; align-items: flex-end; justify-content: space-between; gap: 24px; }
.eyebrow { margin: 0 0 6px; color: var(--accent); font-size: 12px; font-weight: 700; letter-spacing: .08em; }
.trend-updated { display: inline-flex; align-items: center; gap: 8px; color: var(--muted); font-size: 13px; padding-bottom: 5px; }
.trend-updated-dot { width: 7px; height: 7px; border-radius: 50%; background: var(--accent); box-shadow: 0 0 0 4px #0787601c; }
.metric-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 12px; }
.metric-summary { display: grid; gap: 12px; min-width: 0; padding: 18px 20px; border: 1px solid var(--border); border-radius: 12px; background: var(--surface); color: var(--fg); text-align: left; cursor: pointer; transition: border-color .18s, box-shadow .18s, transform .18s; }
.metric-summary:hover, .metric-summary.selected { border-color: var(--accent); box-shadow: 0 8px 24px rgba(7, 135, 96, .1); transform: translateY(-1px); }
.metric-summary-top { display: flex; align-items: center; justify-content: space-between; gap: 10px; }
.metric-summary-name { font-weight: 700; }
.metric-summary-status, .table-status, .point-status { display: inline-flex; align-items: center; width: fit-content; border-radius: 999px; padding: 4px 9px; font-size: 12px; line-height: 1; }
.normal { color: #12724f; background: #e8f4ee; }
.abnormal { color: #b44d3d; background: #fff0ed; }
.unknown { color: var(--muted); background: var(--fg-soft); }
.metric-summary-value { font-size: 26px; line-height: 1.1; letter-spacing: 0; }
.metric-summary-value small, .point-detail small { color: var(--muted); font-size: 13px; font-weight: 500; }
.metric-summary-date { color: var(--muted); font-size: 12px; }
.trend-chart-card { padding-bottom: 16px; }
.chart-card-head { align-items: flex-start; margin-bottom: 12px; }
.chart-card-head h2 { margin-bottom: 4px; }
.chart-subtitle { margin: 0; }
.chart-legend { display: flex; flex-wrap: wrap; justify-content: flex-end; gap: 12px 16px; padding-top: 8px; color: var(--muted); font-size: 12px; }
.legend-item { display: inline-flex; align-items: center; gap: 6px; white-space: nowrap; }
.legend-line { width: 18px; height: 3px; border-radius: 3px; background: var(--accent); }
.legend-line.series-1 { background: #5d75c7; }
.legend-dot { width: 8px; height: 8px; border-radius: 50%; background: #d66352; }
.chart-layout { display: grid; grid-template-columns: minmax(0, 1fr) 180px; gap: 18px; align-items: stretch; }
.chart-scroll { min-width: 0; overflow-x: auto; }
.trend-chart { display: block; width: 100%; min-width: 580px; height: auto; overflow: visible; }
.chart-grid-lines line { stroke: var(--border); stroke-dasharray: 3 5; }
.reference-band { fill: #07876016; }
.chart-axis { stroke: var(--border); }
.chart-y-labels text, .chart-x-label text { fill: var(--muted); font-size: 11px; }
.trend-path { fill: none; stroke: #078760; stroke-width: 3; stroke-linecap: round; stroke-linejoin: round; }
.trend-path.series-1 { stroke: #5d75c7; }
.trend-point { fill: #fff; stroke: #078760; stroke-width: 3; cursor: pointer; transition: r .15s, stroke-width .15s; }
.trend-point:hover, .trend-point:focus { r: 8; stroke-width: 4; outline: none; }
.trend-point.series-1 { stroke: #5d75c7; }
.trend-point.abnormal { fill: #d66352; stroke: #d66352; }
.point-detail { display: flex; flex-direction: column; justify-content: center; gap: 8px; min-height: 150px; padding: 18px; border-radius: 10px; background: #f5faf7; }
.point-detail strong { display: block; font-size: 26px; line-height: 1.1; }
.point-detail strong small { display: inline-block; margin-left: 4px; }
.point-detail > span { display: block; color: var(--muted); font-size: 13px; }
.point-warning { margin: 4px 0 0; color: #a24e42; font-size: 12px; line-height: 1.55; }
.chart-unavailable { padding: 28px 12px; color: var(--muted); text-align: center; }
.chart-caption { display: flex; gap: 20px; margin: 8px 0 0 62px; color: var(--muted); font-size: 11px; }
.records-card { padding-bottom: 8px; }
.records-summary { margin: -24px -24px 0; padding: 24px; cursor: pointer; list-style: none; }
.records-summary::-webkit-details-marker { display: none; }
.records-summary::marker { content: ''; }
.records-summary h2 { margin-bottom: 0; }
.records-summary-side { display: inline-flex; align-items: center; gap: 12px; }
.records-chevron { display: inline-grid; place-items: center; width: 26px; height: 26px; border: 1px solid var(--border); border-radius: 50%; color: var(--muted); font-size: 18px; line-height: 1; transition: transform .18s ease, color .18s ease; }
.records-card[open] .records-chevron { color: var(--accent); transform: rotate(180deg); }
.records-card[open] .metric-table { margin-top: 4px; }
.record-count { color: var(--muted); font-size: 13px; }
.metric-table { overflow-x: auto; }
.records-toggle { margin: 14px 10px 6px; padding: 8px 12px; border: 1px solid var(--border); border-radius: 8px; background: var(--surface); color: var(--accent); font: inherit; font-size: 13px; cursor: pointer; }
.records-toggle:hover { border-color: var(--accent); background: #f5faf7; }
table { width: 100%; border-collapse: collapse; text-align: left; font-size: 14px; }
th, td { padding: 14px 10px; border-bottom: 1px solid var(--border); }
th { color: var(--muted); font-size: 12px; font-weight: 600; }
td strong { font-weight: 700; }
.trend-disclaimer { margin: 0; padding: 0 4px 12px; }
@media (max-width: 760px) {
  .trend-toolbar { align-items: flex-start; flex-direction: column; }
  .range-switch { width: 100%; }
  .range-switch button { flex: 1; }
  .export-button { align-self: flex-end; }
  .page-head { align-items: flex-start; flex-direction: column; gap: 8px; }
  .trend-updated { padding-bottom: 0; }
  .chart-card-head { display: block; }
  .chart-legend { justify-content: flex-start; padding-top: 14px; }
  .chart-layout { grid-template-columns: 1fr; }
  .point-detail { min-height: auto; }
  .chart-caption { margin-left: 0; }
  .records-summary { margin: -20px -20px 0; padding: 20px; }
}
</style>
