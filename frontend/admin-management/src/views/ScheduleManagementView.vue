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
          <el-option value="active" label="生效" />
          <el-option value="inactive" label="停用" />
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
                <el-select v-model="form.dept" style="width:100%" :disabled="drawerMode === 'edit'">
                  <el-option v-for="d in departments" :key="d" :value="d" :label="d" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="医生" required>
                <el-input v-model="form.doctor" placeholder="医生姓名" />
              </el-form-item>
            </el-col>
          </el-row>
          <el-row :gutter="16">
            <el-col :span="12">
              <el-form-item label="日期" required>
                <el-date-picker v-model="form.date" type="date" style="width:100%" value-format="YYYY-MM-DD" />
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
                <el-input-number v-model="form.maxCount" :min="1" :max="100" style="width:100%" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="状态">
                <el-select v-model="form.status" style="width:100%">
                  <el-option value="active" label="生效" />
                  <el-option value="inactive" label="停用" />
                </el-select>
              </el-form-item>
            </el-col>
          </el-row>
          <el-form-item label="已预约号">
            <el-input-number v-model="form.booked" :min="0" :max="form.maxCount" style="width:100%" />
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
import { ref, computed, reactive, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { ArrowLeft, ArrowRight } from '@element-plus/icons-vue'
import WeekScheduleGrid from '@/components/WeekScheduleGrid.vue'
import type { Schedule } from '@/types'
import { useSchedules } from '@/composables/useSchedules'
import { useDepartments } from '@/composables/useDepartments'

const { items, fetch } = useSchedules()
const { items: deptItems, fetch: fetchDepts } = useDepartments()
onMounted(() => { fetch(); fetchDepts() })

// ─── 时段定义 ───
const timeSlots = ['08:00-12:00', '13:00-17:00']

// ─── 筛选 ───
const searchQuery = ref('')
const deptFilter = ref('all')
const statusFilter = ref('all')

const departments = computed(() => [...new Set(deptItems.value.map((d) => d.name))])

// ─── 周次状态 ───
// mock 数据范围 2026-06-15（周一）~ 06-21（周日），当前周 + 06-22（周一）下一周开始
// 使用本地时间构造避免 ISO 字符串被解析为 UTC 导致日期偏移
const today = formatDate(new Date(2026, 5, 22))
const weekStart = ref<Date>(getMonday(new Date(2026, 5, 15)))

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

function shiftDateStr(s: string, days: number): string {
  const d = new Date(s)
  d.setDate(d.getDate() + days)
  return formatDate(d)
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
    if (!weekSet.has(s.date)) return false
    if (searchQuery.value) {
      const q = searchQuery.value
      if (!s.doctor.includes(q) && !s.dept.includes(q)) return false
    }
    if (deptFilter.value !== 'all' && s.dept !== deptFilter.value) return false
    if (statusFilter.value !== 'all' && s.status !== statusFilter.value) return false
    return true
  })
})

const scheduleMap = computed(() => {
  const m = new Map<string, Schedule[]>()
  for (const s of filteredForWeek.value as Schedule[]) {
    const key = `${s.date}|${s.timeSlot}`
    if (!m.has(key)) m.set(key, [])
    m.get(key)!.push(s)
  }
  return m
})

const uniqueDoctors = computed(() => new Set(filteredForWeek.value.map((s) => s.doctor)).size)
const totalBooked = computed(() => filteredForWeek.value.reduce((acc, s) => acc + (s.booked ?? 0), 0))
const totalMax = computed(() => filteredForWeek.value.reduce((acc, s) => acc + s.maxCount, 0))

// ─── 抽屉与表单 ───
const drawerOpen = ref(false)
const drawerMode = ref<'add' | 'edit'>('add')
const editingSchedule = ref<Schedule | null>(null)

const form = reactive<{
  dept: string
  doctor: string
  date: string
  timeSlot: string
  maxCount: number
  status: 'active' | 'inactive'
  booked: number
}>({
  dept: '神经内科',
  doctor: '',
  date: '',
  timeSlot: '08:00-12:00',
  maxCount: 20,
  status: 'active',
  booked: 0,
})

function resetForm() {
  form.dept = '神经内科'
  form.doctor = ''
  form.date = ''
  form.timeSlot = '08:00-12:00'
  form.maxCount = 20
  form.status = 'active'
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
  form.date = date
  form.timeSlot = timeSlot
  drawerOpen.value = true
}

function onCardEdit(s: Schedule) {
  drawerMode.value = 'edit'
  editingSchedule.value = s
  form.dept = s.dept
  form.doctor = s.doctor
  form.date = s.date
  form.timeSlot = s.timeSlot
  form.maxCount = s.maxCount
  form.status = s.status
  form.booked = s.booked ?? 0
  drawerOpen.value = true
}

function closeDrawer() {
  drawerOpen.value = false
  editingSchedule.value = null
}

function onSave() {
  if (!form.doctor.trim() || !form.date) {
    ElMessage.warning('请填写医生姓名和日期')
    return
  }
  if (form.booked > form.maxCount) {
    ElMessage.warning('已预约号不能超过号源总数')
    return
  }
  if (drawerMode.value === 'edit' && editingSchedule.value) {
    Object.assign(editingSchedule.value, {
      dept: form.dept,
      doctor: form.doctor,
      date: form.date,
      timeSlot: form.timeSlot,
      maxCount: form.maxCount,
      status: form.status,
      booked: form.booked,
    })
    ElMessage.success('排班已更新')
  } else {
    items.value.unshift({
      id: 'sch-' + Date.now(),
      dept: form.dept,
      doctor: form.doctor,
      date: form.date,
      timeSlot: form.timeSlot,
      maxCount: form.maxCount,
      status: form.status,
      booked: form.booked,
    })
    ElMessage.success('排班已创建')
  }
  closeDrawer()
}

function onCardDelete(s: Schedule) {
  const idx = items.value.findIndex((x) => x.id === s.id)
  if (idx > -1) {
    mockSchedules.splice(idx, 1)
    ElMessage.success('排班已删除')
  }
}

function onCopyWeek() {
  const source = filteredForWeek.value
  let created = 0
  let skipped = 0
  for (const sch of source) {
    const targetDate = shiftDateStr(sch.date, 7)
    const conflict = items.value.find(
      (s) => s.date === targetDate && s.doctor === sch.doctor && s.timeSlot === sch.timeSlot
    )
    if (conflict) {
      skipped++
      continue
    }
    items.value.unshift({
      id: 'sch-' + Date.now() + '-' + Math.random().toString(36).slice(2, 6),
      dept: sch.dept,
      doctor: sch.doctor,
      date: targetDate,
      timeSlot: sch.timeSlot,
      maxCount: sch.maxCount,
      status: 'active',
      booked: 0,
    })
    created++
  }
  ElMessage.success(`已复制 ${created} 条${skipped ? `，跳过 ${skipped} 条冲突` : ''}`)
  // 跳转到下周
  shiftWeek(1)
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