<template>
  <div class="schedule-view fade-in">
    <div class="content-header">
      <h2>排班管理</h2>
      <p>管理医生出诊排班与号源，按周查看与调整</p>
    </div>

    <!-- 顶部工具栏 (sticky) -->
    <div class="schedule-toolbar">
      <div class="toolbar-group">
        <el-button type="primary" size="small" @click="onAdd">+ 新增排班</el-button>
        <el-popconfirm
          :title="`将本周 ${filteredForWeek.length} 条排班复制到下周？`"
          confirm-button-text="复制"
          cancel-button-text="取消"
          width="280"
          @confirm="onCopyWeek"
        >
          <template #reference>
            <el-button :disabled="!filteredForWeek.length" size="small">复制本周到下周</el-button>
          </template>
        </el-popconfirm>
      </div>

      <div class="toolbar-divider"></div>

      <div class="toolbar-group week-nav">
        <el-button size="small" :icon="ArrowLeft" circle @click="shiftWeek(-1)" aria-label="上一周" />
        <span class="week-range">{{ weekRangeLabel }}</span>
        <el-button size="small" :icon="ArrowRight" circle @click="shiftWeek(1)" aria-label="下一周" />
        <el-button size="small" plain @click="goToday">今天</el-button>
        <el-date-picker
          v-model="weekPickerValue"
          type="week"
          format="YYYY 第 ww 周"
          value-format="YYYY-MM-DD"
          placeholder="选择周"
          size="small"
          style="width: 140px;"
          @change="onWeekPickerChange"
        />
      </div>

      <div class="toolbar-spacer"></div>

      <div class="toolbar-group">
        <el-input
          v-model="searchQuery"
          placeholder="搜索医生或科室…"
          clearable
          size="small"
          style="width: 180px;"
        />
        <el-select v-model="deptFilter" size="small" style="width: 130px;">
          <el-option value="all" label="全部科室" />
          <el-option v-for="d in departments" :key="d" :value="d" :label="d" />
        </el-select>
        <el-select v-model="statusFilter" size="small" style="width: 110px;">
          <el-option value="all" label="全部状态" />
          <el-option :value="true" label="生效" />
          <el-option :value="false" label="停用" />
        </el-select>
      </div>
    </div>

    <!-- 周视图统计条 -->
    <div class="week-summary">
      <span class="summary-item">
        <span class="summary-num">{{ filteredForWeek.length }}</span>
        <span class="summary-label">本周排班</span>
      </span>
      <span class="summary-item">
        <span class="summary-num">{{ uniqueDoctors }}</span>
        <span class="summary-label">出诊医生</span>
      </span>
      <span class="summary-item">
        <span class="summary-num">{{ totalBooked }}/{{ totalMax }}</span>
        <span class="summary-label">号源使用</span>
      </span>
    </div>

    <!-- 周视图网格 -->
    <WeekScheduleGrid
      :week-dates="weekDates"
      :time-slots="timeSlots"
      :schedule-map="scheduleMap"
      :today="today"
      @cell-click="onCellAdd"
      @card-click="onCardEdit"
      @card-delete="onCardDelete"
    />

    <!-- 新增/编辑抽屉 -->
    <AnalysisPanel :scope="{ scene: 'SCHEDULES', startDate: weekDates[0], endDate: weekDates[6], departmentId: deptItems.find(d => d.name === deptFilter)?.departmentId }" />
    <el-drawer
      v-model="drawerOpen"
      :direction="'rtl'"
      :size="420"
      :title="drawerMode === 'add' ? '新增排班' : '编辑排班'"
      :close-on-click-modal="false"
      destroy-on-close
    >
      <div class="drawer-form">
        <el-form label-position="top" size="default">
          <el-row :gutter="16">
            <el-col :span="12">
              <el-form-item label="科室" required>
                <el-select v-model="form.departmentName" style="width:100%" :disabled="drawerMode === 'edit'">
                  <el-option v-for="d in departments" :key="d" :value="d" :label="d" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="医生" required>
                <el-select v-model="form.doctorId" style="width:100%" placeholder="选择医生" @visible-change="onDoctorDropdownOpen">
                  <el-option v-for="doc in filteredDoctors" :key="doc.doctorId" :value="doc.doctorId" :label="doc.name + ' ' + doc.title" />
                </el-select>
              </el-form-item>
            </el-col>
          </el-row>
          <el-row :gutter="16">
            <el-col :span="12">
              <el-form-item label="日期" required>
                <el-date-picker v-model="form.scheduleDate" type="date" style="width:100%" value-format="YYYY-MM-DD" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="时段" required>
                <el-select v-model="form.timeSlot" style="width:100%">
                  <el-option value="08:00-12:00" label="上午 08:00-12:00" />
                  <el-option value="13:00-17:00" label="下午 13:00-17:00" />
                </el-select>
              </el-form-item>
            </el-col>
          </el-row>
          <el-row :gutter="16">
            <el-col :span="12">
              <el-form-item label="号源数量" required>
                <el-input-number v-model="form.totalQuota" :min="1" :max="100" style="width:100%" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="状态">
                <el-select v-model="form.enabled" style="width:100%">
                  <el-option :value="true" label="生效" />
                  <el-option :value="false" label="停用" />
                </el-select>
              </el-form-item>
            </el-col>
          </el-row>
          <el-form-item label="已预约号">
            <el-input-number v-model="form.booked" :min="0" :max="form.totalQuota" style="width:100%" />
          </el-form-item>
        </el-form>

        <div class="drawer-footer">
          <el-button @click="closeDrawer">取消</el-button>
          <el-button type="primary" @click="onSave">{{ drawerMode === 'add' ? '创建' : '保存' }}</el-button>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, reactive, onMounted, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { ArrowLeft, ArrowRight } from '@element-plus/icons-vue'
import AnalysisPanel from '@/components/AnalysisPanel.vue'
import WeekScheduleGrid from '@/components/WeekScheduleGrid.vue'
import type { Schedule } from '@/types'
import { useSchedules } from '@/composables/useSchedules'
import { useDepartments } from '@/composables/useDepartments'
import { useDoctors } from '@/composables/useDoctors'

const { items, fetch, save, remove } = useSchedules()
const { items: deptItems, fetch: fetchDepts } = useDepartments()
const { items: allDoctors, fetch: fetchDoctors } = useDoctors()

onMounted(() => { fetch(); fetchDepts(); fetchDoctors() })

// ─── 时段定义 ───
const timeSlots = ['08:00-12:00', '13:00-17:00']

// ─── 筛选 ───
const searchQuery = ref('')
const deptFilter = ref('all')
const statusFilter = ref<string | boolean>('all')

const departments = computed(() => [...new Set(deptItems.value.map((d) => d.name))])

// ─── 周次状态 ───
// 使用本地时间构造避免 ISO 字符串被解析为 UTC 导致日期偏移
const today = formatDate(new Date())
const weekStart = ref<Date>(getMonday(new Date()))

const weekPickerValue = ref<string>(formatDate(weekStart.value))

function formatDate(d: Date): string {
  const y = d.getFullYear()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${y}-${m}-${day}`
}

function getMonday(d: Date): Date {
  const date = new Date(d)
  const dow = date.getDay() // 0=Sun, 1=Mon, ..., 6=Sat
  const diff = dow === 0 ? -6 : 1 - dow
  date.setDate(date.getDate() + diff)
  date.setHours(0, 0, 0, 0)
  return date
}

const weekDates = computed<string[]>(() => {
  const arr: string[] = []
  for (let i = 0; i < 7; i++) {
    const d = new Date(weekStart.value)
    d.setDate(d.getDate() + i)
    arr.push(formatDate(d))
  }
  return arr
})

const weekRangeLabel = computed(() => {
  const a = weekDates.value[0].slice(5)
  const b = weekDates.value[6].slice(5)
  return `${a} ~ ${b}`
})

function shiftWeek(delta: number) {
  const d = new Date(weekStart.value)
  d.setDate(d.getDate() + delta * 7)
  weekStart.value = d
  weekPickerValue.value = formatDate(d)
}

function goToday() {
  weekStart.value = getMonday(new Date(today))
  weekPickerValue.value = formatDate(weekStart.value)
}

function onWeekPickerChange(val: string | null) {
  if (!val) return
  weekStart.value = getMonday(new Date(val))
}

// ─── 数据筛选与分组 ───
const filteredForWeek = computed(() => {
  const weekSet = new Set(weekDates.value)
  return items.value.filter((s) => {
    if (!weekSet.has(s.scheduleDate)) return false
    if (searchQuery.value) {
      const q = searchQuery.value
      if (!s.doctorName.includes(q) && !s.departmentName.includes(q)) return false
    }
    if (deptFilter.value !== 'all' && s.departmentName !== deptFilter.value) return false
    if (statusFilter.value !== 'all' && s.enabled !== statusFilter.value) return false
    return true
  })
})

// 统一时间段的 key 格式：按 AM / PM 归一，避免 "13:00-17:00" 和 "14:00-17:00" 显示为两条
function normalizeTimeSlot(slot: string): string {
  const map: Record<string, string> = {
    '上午': '08:00-12:00',
    '下午': '13:00-17:00',
    '夜间': '18:00-21:00',
    'MORNING': '08:00-12:00',
    'AFTERNOON': '13:00-17:00',
  }
  const mapped = map[slot]
  if (mapped) return mapped
  // 按起始时间归一：08xx → 上午, 13xx/14xx → 下午
  const trimmed = slot.trim()
  if (trimmed.startsWith('08') || trimmed.startsWith('09')) return '08:00-12:00'
  if (trimmed.startsWith('13') || trimmed.startsWith('14')) return '13:00-17:00'
  if (trimmed.startsWith('18') || trimmed.startsWith('19')) return '18:00-21:00'
  return trimmed
}

const scheduleMap = computed(() => {
  const m = new Map<string, Schedule[]>()
  for (const s of filteredForWeek.value as Schedule[]) {
    const key = `${s.scheduleDate}|${normalizeTimeSlot(s.timeSlot)}`
    if (!m.has(key)) m.set(key, [])
    m.get(key)!.push(s)
  }
  return m
})

const uniqueDoctors = computed(() => new Set(filteredForWeek.value.map((s) => s.doctorName)).size)
const totalBooked = computed(() => filteredForWeek.value.reduce((acc, s) => acc + (s.totalQuota - s.leftQuota), 0))
const totalMax = computed(() => filteredForWeek.value.reduce((acc, s) => acc + s.totalQuota, 0))

// ─── 抽屉与表单 ───
const drawerOpen = ref(false)
const drawerMode = ref<'add' | 'edit'>('add')
const editingSchedule = ref<Schedule | null>(null)

const form = reactive<{
  departmentName: string
  // Keep the select empty until a doctor is chosen. A sentinel 0 is rendered
  // as the literal value "0" instead of showing the placeholder.
  doctorId: number | null
  doctorName: string
  scheduleDate: string
  timeSlot: string
  totalQuota: number
  enabled: boolean
  booked: number
}>({
  departmentName: '神经内科',
  doctorId: null,
  doctorName: '',
  scheduleDate: '',
  timeSlot: '08:00-12:00',
  totalQuota: 20,
  enabled: true,
  booked: 0,
})

// 按选中科室过滤可用的医生列表
const filteredDoctors = computed(() =>
  allDoctors.value.filter((d: any) => d.departmentName === form.departmentName && d.enabled !== false)
)

// 科室切换时重置医生选择
watch(() => form.departmentName, () => {
  form.doctorId = null
  form.doctorName = ''
})

// 选择医生时同步姓名（API 需要 doctorName）
watch(() => form.doctorId, (id) => {
  if (!id) { form.doctorName = ''; return }
  const doc = allDoctors.value.find((d: any) => d.doctorId === id)
  form.doctorName = doc?.name ?? ''
})

function onDoctorDropdownOpen(visible: boolean) {
  if (visible && filteredDoctors.value.length === 0 && form.departmentName) {
    ElMessage.info('该科室暂无可用医生')
  }
}

function resetForm() {
  form.departmentName = '神经内科'
  form.doctorId = null
  form.doctorName = ''
  form.scheduleDate = ''
  form.timeSlot = '08:00-12:00'
  form.totalQuota = 20
  form.enabled = true
  form.booked = 0
}

function onAdd() {
  drawerMode.value = 'add'
  editingSchedule.value = null
  resetForm()
  drawerOpen.value = true
}

function onCellAdd({ date, timeSlot }: { date: string; timeSlot: string }) {
  drawerMode.value = 'add'
  editingSchedule.value = null
  resetForm()
  form.scheduleDate = date
  form.timeSlot = timeSlot
  drawerOpen.value = true
}

function onCardEdit(s: Schedule) {
  drawerMode.value = 'edit'
  editingSchedule.value = s
  form.departmentName = s.departmentName
  form.doctorId = s.doctorId
  form.doctorName = s.doctorName
  form.scheduleDate = s.scheduleDate
  form.timeSlot = s.timeSlot
  form.totalQuota = s.totalQuota
  form.enabled = s.enabled
  form.booked = s.totalQuota - s.leftQuota
  drawerOpen.value = true
}

function closeDrawer() {
  drawerOpen.value = false
  editingSchedule.value = null
}

function onSave() {
  if (!form.doctorId || !form.scheduleDate) {
    ElMessage.warning('请选择医生和日期')
    return
  }
  if (form.booked > form.totalQuota) {
    ElMessage.warning('已预约号不能超过号源总数')
    return
  }
  // 本地检查：同医生 + 同日期 + 同时段（按 AM/PM 归一）是否已有排班
  const formShift = form.timeSlot.startsWith('13') || form.timeSlot.startsWith('14') ? 'PM' : 'AM'
  const conflict = items.value.find((s) => {
    if (s.doctorId !== form.doctorId || s.scheduleDate !== form.scheduleDate) return false
    // 编辑模式排除自身
    if (drawerMode.value === 'edit' && editingSchedule.value && s.scheduleId === editingSchedule.value.scheduleId) return false
    const sShift = s.timeSlot.startsWith('13') || s.timeSlot.startsWith('14') ? 'PM' : 'AM'
    return sShift === formShift
  })
  if (conflict) {
    ElMessage.warning(`${form.doctorName}在${form.scheduleDate}${formShift === 'PM' ? '下午' : '上午'}已有排班，请勿重复添加`)
    return
  }
  const scheduleData: Record<string, any> = {
    departmentName: form.departmentName,
    doctorName: form.doctorName,
    doctorId: form.doctorId,
    scheduleDate: form.scheduleDate,
    timeSlot: form.timeSlot,
    totalQuota: form.totalQuota,
    leftQuota: form.totalQuota - form.booked,
    enabled: form.enabled,
  }
  if (drawerMode.value === 'edit' && editingSchedule.value) {
    scheduleData.scheduleId = editingSchedule.value.scheduleId
  }
  save(scheduleData).then(() => {
    if (drawerMode.value === 'edit' && editingSchedule.value) {
      Object.assign(editingSchedule.value, scheduleData)
      ElMessage.success('排班已更新')
    } else {
      fetch()
      ElMessage.success('排班已创建')
    }
  }).catch((err: any) => {
    ElMessage.error(err.message || '保存失败')
  })
  closeDrawer()
}

async function onCardDelete(s: Schedule) {
  try {
    await remove(s.scheduleId)
    const idx = items.value.findIndex((x) => x.scheduleId === s.scheduleId)
    if (idx > -1) items.value.splice(idx, 1)
    ElMessage.success('排班已删除')
  } catch (err: any) {
    ElMessage.error(err.message || '删除失败')
  }
}

async function onCopyWeek() {
  const source = filteredForWeek.value
  let skipped = 0
  const saves: { promise: Promise<any>; sch: Schedule }[] = []
  for (const sch of source) {
    const targetDate = shiftWeekDate(sch.scheduleDate, 1)
    const conflict = items.value.find(
      (s) => s.scheduleDate === targetDate && s.doctorName === sch.doctorName && s.timeSlot === sch.timeSlot
    )
    if (conflict) {
      skipped++
      continue
    }
    saves.push({
      promise: save({
        doctorId: sch.doctorId,
        doctorName: sch.doctorName,
        departmentName: sch.departmentName,
        scheduleDate: targetDate,
        timeSlot: sch.timeSlot,
        totalQuota: sch.totalQuota,
        leftQuota: sch.totalQuota,
        enabled: true,
      }),
      sch,
    })
  }
  if (saves.length === 0) {
    ElMessage.info(skipped ? '无可复制的排班（全部冲突）' : '本周无排班')
    return
  }
  // 逐一执行而非 Promise.all，避免一条失败导致整体回滚
  const results = await Promise.allSettled(saves.map(s => s.promise))
  await fetch()
  const succeeded = results.filter(r => r.status === 'fulfilled').length
  const failed = results.filter(r => r.status === 'rejected')
  // 记录失败详情到控制台
  failed.forEach((r) => {
    const idx = results.indexOf(r)
    const sch = saves[idx]?.sch
    console.warn(`[复制排班失败] ${sch?.doctorName} ${sch?.scheduleDate} ${sch?.timeSlot}:`, (r as PromiseRejectedResult).reason)
  })
  if (failed.length === 0) {
    ElMessage.success(`已复制 ${succeeded} 条${skipped ? `，跳过 ${skipped} 条冲突` : ''}`)
    shiftWeek(1)
  } else {
    ElMessage.warning(
      `已复制 ${succeeded} 条${skipped ? `，跳过 ${skipped} 条冲突` : ''}，${failed.length} 条失败，详见控制台`
    )
  }
}

/** 将日期字符串偏移 N 周 */
function shiftWeekDate(s: string, weeks: number): string {
  const d = new Date(s)
  d.setDate(d.getDate() + weeks * 7)
  return formatDate(d)
}
</script>

<style scoped>
.schedule-view { display: flex; flex-direction: column; gap: 16px; }

/* ─── 工具栏 ─── */
.schedule-toolbar {
  position: sticky;
  top: 0;
  z-index: 10;
  background: var(--surface);
  padding: 12px 16px;
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  box-shadow: var(--shadow-sm);
}
.toolbar-group { display: flex; align-items: center; gap: 8px; }
.toolbar-divider { width: 1px; height: 22px; background: var(--border); }
.toolbar-spacer { flex: 1; }
.week-nav .week-range {
  font: 600 13px/1.2 var(--font-display);
  color: var(--fg);
  letter-spacing: 0.02em;
  min-width: 110px;
  text-align: center;
}

/* ─── 顶部统计条 ─── */
.week-summary {
  display: flex;
  gap: 24px;
  padding: 10px 16px;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  font-size: 12px;
  color: var(--muted);
}
.summary-item { display: inline-flex; align-items: baseline; gap: 6px; }
.summary-num { font: 700 16px/1 var(--font-display); color: var(--fg); letter-spacing: -0.01em; }
.summary-label { font: 400 12px/1 var(--font-body); }

/* ─── 抽屉 ─── */
.drawer-form { padding: 4px 0 12px; }
.drawer-footer {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 16px;
  padding-top: 16px;
  border-top: 1px solid var(--border);
}

:deep(.el-drawer__header) {
  font: 600 16px/1.3 var(--font-display);
  margin-bottom: 4px;
}
:deep(.el-drawer__body) { padding: 16px 24px; }
</style>
