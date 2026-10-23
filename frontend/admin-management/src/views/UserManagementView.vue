<template>
  <div>
    <!-- ═══ 页面标题 ═══ -->
    <div class="content-header fade-in">
      <h2>患者管理</h2>
      <p>管理患者档案、挂号信息与就诊记录</p>
    </div>

    <!-- ═══ 统计卡片行 ═══ -->
    <div class="stat-row fade-in">
      <div class="stat-card">
        <div class="stat-value">{{ stats.totalPatients }}</div>
        <div class="stat-label">总患者数</div>
      </div>
      <div class="stat-card accent">
        <div class="stat-value">{{ stats.newThisMonth }}</div>
        <div class="stat-label">本月新增</div>
      </div>
      <div class="stat-card success">
        <div class="stat-value">{{ stats.visitThisMonth }}</div>
        <div class="stat-label">本月就诊人次</div>
      </div>
      <div class="stat-card info">
        <div class="stat-value">{{ stats.maleCount }} / {{ stats.femaleCount }}</div>
        <div class="stat-label">男女比例</div>
      </div>
    </div>

    <!-- ═══ 搜索 + 表格区域 ═══ -->
    <div class="section-card fade-in">
      <!-- 搜索栏 -->
      <div class="filter-bar">
        <el-input v-model="filters.keyword" placeholder="搜索姓名或手机号…" clearable style="width:160px" @input="onSearch" />
        <el-select v-model="filters.gender" placeholder="性别" style="width:90px" @change="onSearch">
          <el-option value="all" label="全部" />
          <el-option value="男" label="男" />
          <el-option value="女" label="女" />
        </el-select>
        <el-input-number v-model="filters.ageMin" :min="0" :max="120" placeholder="最小年龄" style="width:100px" controls-position="right" @change="onSearch" />
        <span class="filter-sep">—</span>
        <el-input-number v-model="filters.ageMax" :min="0" :max="120" placeholder="最大年龄" style="width:100px" controls-position="right" @change="onSearch" />
        <el-select v-model="filters.status" placeholder="状态" style="width:100px" @change="onSearch">
          <el-option value="all" label="全部状态" />
          <el-option :value="'true'" label="启用" />
          <el-option :value="'false'" label="禁用" />
        </el-select>
        <el-date-picker v-model="dateRange" type="daterange" range-separator="至" start-placeholder="注册开始" end-placeholder="注册结束" value-format="YYYY-MM-DD" style="width:220px" @change="onSearch" />
        <el-button size="small" @click="resetFilters">重置</el-button>
        <span class="record-count">共 {{ patients.length }} 条记录</span>
        <el-button type="primary" size="small" @click="openAddModal">+ 新增患者</el-button>
      </div>

      <!-- 表格 -->
      <div class="table-wrapper">
        <el-table :data="patients" stripe style="width:100%" @row-click="(row: AdminUser) => openDrawer(row)" highlight-current-row>
          <el-table-column prop="patientId" label="ID" width="60" />
          <el-table-column prop="name" label="姓名" width="90">
            <template #default="{ row }"><strong>{{ row.name }}</strong></template>
          </el-table-column>
          <el-table-column prop="gender" label="性别" width="60" />
          <el-table-column prop="age" label="年龄" width="60" />
          <el-table-column prop="phone" label="手机号" width="120" />
          <el-table-column prop="lastRegistration" label="最近挂号" width="110">
            <template #default="{ row }">{{ row.lastRegistration || '-' }}</template>
          </el-table-column>
          <el-table-column prop="lastVisit" label="最近就诊" width="110">
            <template #default="{ row }">{{ row.lastVisit || '-' }}</template>
          </el-table-column>
          <el-table-column prop="regCount" label="挂号次数" width="80" align="center" />
          <el-table-column label="状态" width="70">
            <template #default="{ row }">
              <el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '启用' : '禁用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="210" fixed="right">
            <template #default="{ row }">
              <el-button size="small" type="primary" plain @click.stop="openDrawer(row)">查看</el-button>
              <el-button size="small" @click.stop="openEditModal(row)">编辑</el-button>
              <el-button v-if="row.enabled" size="small" type="warning" plain @click.stop="toggleStatus(row)">禁用</el-button>
              <el-button v-else size="small" type="success" plain @click.stop="toggleStatus(row)">启用</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <!-- ═══ 新增/编辑患者对话框 ═══ -->
    <el-dialog v-model="modalOpen" :title="editingPatient ? '编辑患者' : '新增患者'" width="500px" @close="closeModal">
      <el-form label-position="top">
        <el-form-item label="患者姓名" required>
          <el-input v-model="form.name" placeholder="请输入姓名" />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="账号" required>
              <el-input v-model="form.username" placeholder="登录账号" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="手机号" required>
              <el-input v-model="form.phone" placeholder="手机号码" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="性别">
              <el-select v-model="form.gender" style="width:100%">
                <el-option value="男" label="男" />
                <el-option value="女" label="女" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="年龄">
              <el-input-number v-model="form.age" :min="0" :max="150" style="width:100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item v-if="!editingPatient" label="密码" required>
          <el-input v-model="form.password" type="password" placeholder="设置登录密码" show-password />
        </el-form-item>
        <el-form-item v-else label="密码">
          <el-input v-model="form.password" type="password" placeholder="留空则不修改密码" show-password />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="closeModal">取消</el-button>
        <el-button type="primary" @click="saveUser">{{ editingPatient ? '保存' : '创建' }}</el-button>
      </template>
    </el-dialog>

    <!-- ═══ 患者详情抽屉 ═══ -->
    <el-drawer v-model="drawerOpen" :title="drawerTitle" size="600px" @closed="onDrawerClosed">
      <template v-if="drawerPatient">
        <!-- Tab 切换 -->
        <el-tabs v-model="activeTab" class="drawer-tabs">
          <!-- Tab 1: 基本档案 -->
          <el-tab-pane label="基本档案" name="profile">
            <div v-if="!editingProfile" class="profile-view">
              <div class="profile-grid">
                <div class="profile-field"><label>用户名</label><span>{{ detail?.username }}</span></div>
                <div class="profile-field"><label>姓名</label><span>{{ detail?.name }}</span></div>
                <div class="profile-field"><label>手机号</label><span>{{ detail?.phone }}</span></div>
                <div class="profile-field"><label>性别</label><span>{{ detail?.gender || '-' }}</span></div>
                <div class="profile-field"><label>年龄</label><span>{{ detail?.age ?? '-' }}</span></div>
                <div class="profile-field"><label>注册时间</label><span>{{ detail?.createdAt || '-' }}</span></div>
              </div>
              <div class="profile-section">
                <h4>过敏史</h4>
                <p>{{ detail?.allergyHistory || '无' }}</p>
              </div>
              <div class="profile-section">
                <h4>既往史</h4>
                <p>{{ detail?.pastHistory || '无' }}</p>
              </div>
              <div class="profile-section">
                <h4>当前用药</h4>
                <p>{{ detail?.currentMedication || '无' }}</p>
              </div>
              <div class="profile-section">
                <h4>账户状态</h4>
                <el-tag :type="detail?.enabled ? 'success' : 'info'" size="small">{{ detail?.enabled ? '启用' : '禁用' }}</el-tag>
              </div>
              <el-button type="primary" size="small" style="margin-top:16px" @click="editingProfile = true">编辑档案</el-button>
            </div>
            <div v-else class="profile-edit">
              <el-form label-position="top">
                <el-row :gutter="16">
                  <el-col :span="12">
                    <el-form-item label="姓名">
                      <el-input v-model="profileForm.name" />
                    </el-form-item>
                  </el-col>
                  <el-col :span="12">
                    <el-form-item label="手机号">
                      <el-input v-model="profileForm.phone" />
                    </el-form-item>
                  </el-col>
                </el-row>
                <el-row :gutter="16">
                  <el-col :span="12">
                    <el-form-item label="性别">
                      <el-select v-model="profileForm.gender" style="width:100%">
                        <el-option value="男" label="男" />
                        <el-option value="女" label="女" />
                      </el-select>
                    </el-form-item>
                  </el-col>
                  <el-col :span="12">
                    <el-form-item label="年龄">
                      <el-input-number v-model="profileForm.age" :min="0" :max="150" style="width:100%" />
                    </el-form-item>
                  </el-col>
                </el-row>
                <el-form-item label="过敏史">
                  <el-input v-model="profileForm.allergyHistory" type="textarea" :rows="2" />
                </el-form-item>
                <el-form-item label="既往史">
                  <el-input v-model="profileForm.pastHistory" type="textarea" :rows="2" />
                </el-form-item>
                <el-form-item label="当前用药">
                  <el-input v-model="profileForm.currentMedication" type="textarea" :rows="2" />
                </el-form-item>
              </el-form>
              <div style="display:flex;gap:8px;margin-top:12px">
                <el-button type="primary" size="small" :loading="savingProfile" @click="saveProfile">保存档案</el-button>
                <el-button size="small" @click="editingProfile = false">取消</el-button>
              </div>
            </div>
          </el-tab-pane>

          <!-- Tab 2: 挂号信息 -->
          <el-tab-pane label="挂号信息" name="registrations">
            <div v-if="registrationsLoading" class="tab-loading">加载中…</div>
            <el-table v-else :data="registrations" stripe style="width:100%" size="small">
              <el-table-column prop="registrationNo" label="挂号编号" width="140" />
              <el-table-column prop="departmentName" label="科室" width="80" />
              <el-table-column prop="doctorName" label="医生" width="70" />
              <el-table-column prop="visitDate" label="日期" width="90" />
              <el-table-column prop="timeSlot" label="时段" width="100" />
              <el-table-column label="状态" width="90">
                <template #default="{ row }">
                  <el-tag :type="statusType(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="feeAmount" label="费用" width="60" />
            </el-table>
          </el-tab-pane>

          <!-- Tab 3: 检查/检验项目 -->
          <el-tab-pane label="检查/检验项目" name="orders">
            <div v-if="ordersLoading" class="tab-loading">加载中…</div>
            <el-table v-else :data="examOrders" stripe style="width:100%" size="small">
              <el-table-column prop="orderNo" label="工单编号" width="140" />
              <el-table-column prop="itemName" label="项目名称" width="110" />
              <el-table-column prop="category" label="类别" width="60" />
              <el-table-column prop="doctorName" label="开单医生" width="80" />
              <el-table-column prop="createdAt" label="开单时间" width="130" />
              <el-table-column label="状态" width="80">
                <template #default="{ row }">
                  <el-tag :type="row.status === 'COMPLETED' ? 'success' : 'info'" size="small">{{ row.status === 'COMPLETED' ? '已完成' : '待处理' }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="70" fixed="right">
                <template #default="{ row }">
                  <el-button size="small" type="primary" plain @click="showOrderDetail(row)">结果</el-button>
                </template>
              </el-table-column>
            </el-table>
          </el-tab-pane>

          <!-- Tab 4: 处方记录 -->
          <el-tab-pane label="处方记录" name="prescriptions">
            <div v-if="presLoading" class="tab-loading">加载中…</div>
            <template v-else-if="prescriptions.length === 0">
              <div class="tab-placeholder">暂无处方记录</div>
            </template>
            <el-table v-else :data="prescriptions" stripe style="width:100%" size="small">
              <el-table-column prop="prescriptionNo" label="处方编号" width="140" />
              <el-table-column prop="diagnosis" label="诊断" min-width="120" />
              <el-table-column prop="doctorName" label="开方医生" width="90" />
              <el-table-column label="药品数" width="70" align="center">
                <template #default="{ row }">{{ row.items?.length ?? 0 }} 种</template>
              </el-table-column>
              <el-table-column prop="createdAt" label="开方时间" width="130" />
              <el-table-column label="状态" width="80">
                <template #default="{ row }">
                  <el-tag :type="presStatusType(row.status)" size="small">{{ presStatusLabel(row.status) }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="80" fixed="right">
                <template #default="{ row }">
                  <el-button size="small" type="primary" plain @click="showPrescriptionDetail(row)">查看详情</el-button>
                </template>
              </el-table-column>
            </el-table>
          </el-tab-pane>
        </el-tabs>
      </template>
    </el-drawer>

    <!-- ═══ 检查/检验结果详情弹窗 ═══ -->
    <el-dialog v-model="orderDetailOpen" title="检查/检验结果" width="550px">
      <div v-if="selectedOrder" class="record-detail">
        <div class="profile-grid" style="grid-template-columns:1fr 1fr">
          <div class="profile-field"><label>工单编号</label><span>{{ selectedOrder.orderNo }}</span></div>
          <div class="profile-field"><label>项目名称</label><span>{{ selectedOrder.itemName }}</span></div>
          <div class="profile-field"><label>类别</label><span>{{ selectedOrder.category }}</span></div>
          <div class="profile-field"><label>开单医生</label><span>{{ selectedOrder.doctorName }}</span></div>
          <div class="profile-field"><label>开单时间</label><span>{{ selectedOrder.createdAt }}</span></div>
          <div class="profile-field"><label>状态</label><span>
            <el-tag :type="selectedOrder.status === 'COMPLETED' ? 'success' : 'info'" size="small">{{ selectedOrder.status === 'COMPLETED' ? '已完成' : '待处理' }}</el-tag>
          </span></div>
        </div>
        <div class="profile-section" v-if="selectedOrder.result">
          <h4>检查/检验结果</h4>
          <p>{{ selectedOrder.result }}</p>
        </div>
        <div class="profile-section" v-else>
          <h4>检查/检验结果</h4>
          <p style="color:var(--muted,#8892a0)">暂未出结果</p>
        </div>
      </div>
      <template #footer><el-button @click="orderDetailOpen = false">关闭</el-button></template>
    </el-dialog>

    <!-- ═══ 处方详情弹窗 ═══ -->
    <el-dialog v-model="presDetailOpen" :title="presDetailTitle" width="650px">
      <template v-if="selectedPrescription">
        <!-- 处方概览信息 -->
        <div class="profile-grid" style="grid-template-columns:1fr 1fr">
          <div class="profile-field"><label>处方编号</label><span>{{ selectedPrescription.prescriptionNo }}</span></div>
          <div class="profile-field"><label>诊断</label><span>{{ selectedPrescription.diagnosis }}</span></div>
          <div class="profile-field"><label>开方医生</label><span>{{ selectedPrescription.doctorName }} {{ selectedPrescription.doctorTitle ? '/ ' + selectedPrescription.doctorTitle : '' }}</span></div>
          <div class="profile-field"><label>科室</label><span>{{ selectedPrescription.departmentName || '-' }}</span></div>
          <div class="profile-field"><label>开方时间</label><span>{{ selectedPrescription.createdAt }}</span></div>
          <div class="profile-field"><label>状态</label><span>
            <el-tag :type="presStatusType(selectedPrescription.status)" size="small">{{ presStatusLabel(selectedPrescription.status) }}</el-tag>
          </span></div>
        </div>

        <!-- 药品明细表 -->
        <div class="profile-section" style="margin-top:20px">
          <h4 style="margin-bottom:8px">药品明细</h4>
          <el-table :data="selectedPrescription.items" stripe size="small" style="width:100%">
            <el-table-column type="index" label="序号" width="50" />
            <el-table-column prop="drugName" label="药品名称" width="130" />
            <el-table-column prop="specification" label="规格" width="100" />
            <el-table-column prop="dosage" label="用量" width="80" />
            <el-table-column prop="frequency" label="频次" width="100" />
            <el-table-column prop="usageMethod" label="用法" width="80" />
            <el-table-column prop="quantity" label="数量" width="80" />
            <el-table-column v-if="hasNotes(selectedPrescription.items)" prop="notes" label="备注" min-width="100">
              <template #default="{ row }">{{ row.notes || '-' }}</template>
            </el-table-column>
          </el-table>
        </div>
      </template>
      <template #footer><el-button @click="presDetailOpen = false">关闭</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { usePatientManagement, useUsers } from '@/composables/useUsers'
import type { AdminUser, PatientDetail, PatientRegistration, PatientExamOrder, PatientPrescription, PrescriptionItem } from '@/types'

// ─── Composables ───
const { patients, loading, statistics, fetchPatients, fetchPatientStatistics, fetchPatientDetail, fetchPatientRegistrations, fetchPatientExamOrders, fetchPatientPrescriptions, fetchPrescriptionDetail, updatePatient, togglePatientStatus: toggleStatusApi } = usePatientManagement()
const { saveUser: saveUserApi } = useUsers()

// ─── 搜索过滤 ───
const filters = reactive({
  keyword: '',
  gender: 'all',
  ageMin: undefined as number | undefined,
  ageMax: undefined as number | undefined,
  status: 'all',
})
const dateRange = ref<string[] | null>(null)

function onSearch() {
  const params: Record<string, any> = {}
  if (filters.keyword) params.keyword = filters.keyword
  if (filters.gender !== 'all') params.gender = filters.gender
  if (filters.ageMin !== undefined) params.ageMin = filters.ageMin
  if (filters.ageMax !== undefined) params.ageMax = filters.ageMax
  if (filters.status !== 'all') params.status = filters.status
  if (dateRange.value && dateRange.value.length === 2) {
    params.startDate = dateRange.value[0]
    params.endDate = dateRange.value[1]
  }
  fetchPatients(params)
}

function resetFilters() {
  filters.keyword = ''
  filters.gender = 'all'
  filters.ageMin = undefined
  filters.ageMax = undefined
  filters.status = 'all'
  dateRange.value = null
  fetchPatients()
}

// ─── 统计 ───
const stats = computed(() => statistics.value)

// ─── 新增/编辑对话框 ───
const modalOpen = ref(false)
const editingPatient = ref<AdminUser | null>(null)
const form = reactive({ name: '', username: '', phone: '', password: '', gender: '男', age: 30 })

function openAddModal() {
  editingPatient.value = null
  Object.assign(form, { name: '', username: '', phone: '', password: '', gender: '男', age: 30 })
  modalOpen.value = true
}

function openEditModal(user: AdminUser) {
  editingPatient.value = user
  Object.assign(form, {
    name: user.name, username: user.username, phone: user.phone,
    password: '', gender: user.gender || '男', age: user.age || 30,
  })
  modalOpen.value = true
}

function closeModal() {
  modalOpen.value = false
  editingPatient.value = null
}

async function saveUser() {
  if (!form.name || !form.username) {
    ElMessage.warning('姓名和账号为必填项')
    return
  }
  if (!editingPatient.value && !form.password) {
    ElMessage.warning('新增患者必须设置密码')
    return
  }
  try {
    const data: any = { ...form }
    if (!data.password) delete data.password
    if (editingPatient.value) data.patientId = editingPatient.value.patientId
    await saveUserApi(data)
    ElMessage.success(editingPatient.value ? '患者已更新' : '患者已创建')
    closeModal()
    onSearch() // 刷新列表
  } catch {
    ElMessage.error('保存失败')
  }
}

// ─── 状态切换 ───
function toggleStatus(user: AdminUser) {
  const newEnabled = !user.enabled
  toggleStatusApi(user.patientId, newEnabled).then(() => {
    user.enabled = newEnabled
    ElMessage.success(`患者已${newEnabled ? '启用' : '禁用'}`)
  }).catch((err: any) => {
    ElMessage.error(err.message || '操作失败')
  })
}

// ─── 抽屉详情 ───
const drawerOpen = ref(false)
const drawerPatient = ref<AdminUser | null>(null)
const drawerTitle = ref('')
const activeTab = ref('profile')
const detail = ref<PatientDetail | null>(null)
const registrations = ref<PatientRegistration[]>([])
const examOrders = ref<PatientExamOrder[]>([])
const prescriptions = ref<PatientPrescription[]>([])
const registrationsLoading = ref(false)
const ordersLoading = ref(false)
const presLoading = ref(false)
const editingProfile = ref(false)
const savingProfile = ref(false)
const profileForm = reactive({ name: '', phone: '', gender: '男', age: 30, allergyHistory: '', pastHistory: '', currentMedication: '' })

async function openDrawer(user: AdminUser) {
  drawerPatient.value = user
  drawerTitle.value = `${user.name} — 患者详情`
  drawerOpen.value = true
  activeTab.value = 'profile'
  editingProfile.value = false

  // 加载档案
  detail.value = await fetchPatientDetail(user.patientId)
  if (detail.value) {
    Object.assign(profileForm, {
      name: detail.value.name,
      phone: detail.value.phone,
      gender: detail.value.gender || '男',
      age: detail.value.age || 30,
      allergyHistory: detail.value.allergyHistory || '',
      pastHistory: detail.value.pastHistory || '',
      currentMedication: detail.value.currentMedication || '',
    })
  }
  // 异步加载各 Tab 数据
  loadRegistrations(user.patientId)
  loadExamOrders(user.patientId)
  loadPrescriptions(user.patientId)
}

async function loadRegistrations(patientId: number) {
  registrationsLoading.value = true
  try {
    registrations.value = await fetchPatientRegistrations(patientId)
  } finally {
    registrationsLoading.value = false
  }
}

async function loadExamOrders(patientId: number) {
  ordersLoading.value = true
  try {
    examOrders.value = await fetchPatientExamOrders(patientId)
  } finally {
    ordersLoading.value = false
  }
}

async function loadPrescriptions(patientId: number) {
  presLoading.value = true
  try {
    prescriptions.value = await fetchPatientPrescriptions(patientId)
  } finally {
    presLoading.value = false
  }
}

function onDrawerClosed() {
  drawerPatient.value = null
  detail.value = null
  registrations.value = []
  examOrders.value = []
  prescriptions.value = []
  selectedPrescription.value = null
}

// ─── 编辑档案 ───
async function saveProfile() {
  if (!detail.value) return
  savingProfile.value = true
  try {
    await updatePatient(detail.value.patientId, { ...profileForm })
    ElMessage.success('档案已更新')
    editingProfile.value = false
    // 刷新详情
    detail.value = await fetchPatientDetail(detail.value.patientId)
    // 刷新列表
    onSearch()
  } catch {
    ElMessage.error('保存失败')
  } finally {
    savingProfile.value = false
  }
}

// ─── 检查/检验结果详情弹窗 ───
const orderDetailOpen = ref(false)
const selectedOrder = ref<PatientExamOrder | null>(null)

function showOrderDetail(order: PatientExamOrder) {
  selectedOrder.value = order
  orderDetailOpen.value = true
}

// ─── 处方详情弹窗 ───
const presDetailOpen = ref(false)
const selectedPrescription = ref<PatientPrescription | null>(null)
const presDetailTitle = computed(() => selectedPrescription.value
  ? `处方详情 — ${selectedPrescription.value.prescriptionNo}`
  : '处方详情')

async function showPrescriptionDetail(prescription: PatientPrescription) {
  selectedPrescription.value = prescription
  presDetailOpen.value = true
  // 如果列表返回未包含 items（真实后端场景），则通过详情接口获取
  if (!prescription.items || prescription.items.length === 0) {
    try {
      const detail = await fetchPrescriptionDetail(prescription.prescriptionId)
      if (detail) {
        selectedPrescription.value = detail
      }
    } catch {
      // 静默失败，使用列表数据
    }
  }
}

function hasNotes(items: PrescriptionItem[]) {
  return items.some(item => item.notes)
}

// ─── 工具函数 ───
function statusType(status: string) {
  const map: Record<string, string> = { PENDING: 'info', IN_PROGRESS: 'warning', COMPLETED: 'success', CANCELLED: 'danger' }
  return map[status] || 'info'
}

function statusLabel(status: string) {
  const map: Record<string, string> = { PENDING: '待就诊', IN_PROGRESS: '就诊中', COMPLETED: '已完成', CANCELLED: '已取消' }
  return map[status] || status
}

function presStatusType(status: string) {
  const map: Record<string, string> = { PENDING_DISPENSE: 'warning', DISPENSED: 'success', COMPLETED: 'success', RETURNED: 'danger', RETURNED_PARTIAL: 'warning' }
  return map[status] || 'info'
}

function presStatusLabel(status: string) {
  const map: Record<string, string> = { PENDING_DISPENSE: '待取药', DISPENSED: '已发药', COMPLETED: '已完成', RETURNED: '已退药', RETURNED_PARTIAL: '部分退药' }
  return map[status] || '已开具'
}

// ─── 初始化 ───
onMounted(async () => {
  await Promise.all([
    fetchPatients(),
    fetchPatientStatistics(),
  ])
})
</script>

<style scoped>
/* ═══ 统计卡片 ═══ */
.stat-row { display: flex; gap: 14px; margin-bottom: 16px; }
.stat-card {
  flex: 1; background: var(--bg, #fff); border: 1px solid var(--border, #e8ecf0);
  border-radius: 8px; padding: 18px 20px; text-align: center;
}
.stat-value { font: 700 22px/1.2 var(--font-body, sans-serif); color: var(--fg, #1a2332); }
.stat-label { font: 400 12px/1.6 var(--font-body, sans-serif); color: var(--muted, #8892a0); margin-top: 4px; }
.stat-card.accent .stat-value { color: var(--accent, #0f7b6e); }
.stat-card.success .stat-value { color: var(--success, #3c9e5e); }
.stat-card.info .stat-value { color: var(--info, #4a7fc1); }

/* ═══ 搜索栏 ═══ */
.filter-bar { display: flex; align-items: center; gap: 8px; padding: 14px 20px; border-bottom: 1px solid var(--border, #e8ecf0); flex-wrap: wrap; }
.filter-sep { color: var(--muted, #8892a0); font-size: 13px; }
.record-count { font: 400 12px/1 var(--font-body, sans-serif); color: var(--muted, #8892a0); margin-left: auto; white-space: nowrap; }

/* ═══ 抽屉 Tab 样式 ═══ */
.drawer-tabs { min-height: 300px; }
.tab-loading { padding: 40px; text-align: center; color: var(--muted, #8892a0); }
.tab-placeholder { padding: 40px; text-align: center; color: var(--muted, #8892a0); }

/* ═══ 档案查看 ═══ */
.profile-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 8px 20px; }
.profile-field { display: flex; flex-direction: column; gap: 2px; padding: 6px 0; border-bottom: 1px solid var(--border, #f0f2f5); }
.profile-field label { font: 400 11px/1.4 var(--font-body, sans-serif); color: var(--muted, #8892a0); }
.profile-field span { font: 500 13px/1.4 var(--font-body, sans-serif); color: var(--fg, #1a2332); }
.profile-section { margin-top: 14px; }
.profile-section h4 { font: 600 12px/1.4 var(--font-body, sans-serif); color: var(--muted, #8892a0); margin: 0 0 4px; }
.profile-section p { font: 400 13px/1.6 var(--font-body, sans-serif); color: var(--fg, #1a2332); margin: 0; white-space: pre-wrap; }

/* ═══ 档案编辑 ═══ */
.profile-edit { padding: 4px 0; }

/* ═══ 就诊记录详情 ═══ */
.record-detail .profile-grid { grid-template-columns: 1fr 1fr 1fr; }
</style>
