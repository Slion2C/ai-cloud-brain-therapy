import { createRouter, createWebHistory } from 'vue-router'

const routes = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/LoginView.vue'),
    meta: { layout: 'blank' }
  },
  {
    path: '/',
    name: 'Home',
    component: () => import('@/views/HomeView.vue'),
    meta: { layout: 'blank', title: '首页' }
  },
  // 门诊医生 · 工作台（看板式主面板：候诊 + 患者工作区）
  {
    path: '/dashboard',
    name: 'Dashboard',
    component: () => import('@/views/OutpatientWorkbench.vue'),
    meta: { navId: 'dashboard', title: '工作台' }
  },
  // 候诊列表（独立访问入口）
  {
    path: '/queue',
    name: 'Queue',
    component: () => import('@/views/PatientListView.vue'),
    meta: { navId: 'queue', title: '候诊' }
  },
  // 病历（合并：原 medical-records + ai-records）
  {
    path: '/records',
    name: 'Records',
    component: () => import('@/views/MedicalHistoryView.vue'),
    meta: { navId: 'records', title: '病历' }
  },
  // AI 病历生成（保留为深链）
  {
    path: '/ai-records',
    name: 'AiRecords',
    component: () => import('@/views/AiRecordsView.vue'),
    meta: { navId: 'records', title: 'AI 病历' }
  },
  // 看诊记录（保留为深链，工作台 Tab 内嵌）
  {
    path: '/consultation-record',
    name: 'ConsultationRecord',
    component: () => import('@/views/ConsultationRecordView.vue'),
    meta: { navId: 'dashboard', title: '看诊记录' }
  },
  // 处方（保留为深链）
  {
    path: '/prescription',
    name: 'Prescription',
    component: () => import('@/views/PrescriptionView.vue'),
    meta: { navId: 'prescription', title: '处方' }
  },
  // AI 处方审核
  {
    path: '/prescription-review',
    name: 'PrescriptionReview',
    component: () => import('@/views/PrescriptionReviewView.vue'),
    meta: { navId: 'prescription', title: '处方审核' }
  },
  // 患者详情（深链）
  {
    path: '/patient-detail',
    name: 'PatientDetail',
    component: () => import('@/views/PatientDetailView.vue'),
    meta: { navId: 'queue', title: '患者详情' }
  },
  // 检查申请（深链）
  {
    path: '/orders/exam/create',
    name: 'ExamOrderCreate',
    component: () => import('@/views/ExamOrderCreateView.vue'),
    meta: { navId: 'dashboard', title: '检查申请' }
  },
  // 检验申请（深链）
  {
    path: '/orders/lab/create',
    name: 'LabOrderCreate',
    component: () => import('@/views/LabOrderCreateView.vue'),
    meta: { navId: 'dashboard', title: '检验申请' }
  },
  // 门诊确认（深链）
  {
    path: '/outpatient-confirm',
    name: 'OutpatientConfirm',
    component: () => import('@/views/OutpatientConfirmView.vue'),
    meta: { navId: 'dashboard', title: '门诊确认' }
  },
  // 检查/检验结果（深链）
  {
    path: '/results/exam',
    name: 'ExamResults',
    component: () => import('@/views/ExamResultsView.vue'),
    meta: { navId: 'records', title: '检查结果' }
  },
  {
    path: '/results/lab',
    name: 'LabResults',
    component: () => import('@/views/LabResultsView.vue'),
    meta: { navId: 'records', title: '检验结果' }
  },
  // 个人中心
  {
    path: '/profile',
    name: 'Profile',
    component: () => import('@/views/ProfileView.vue'),
    meta: { navId: 'profile', title: '个人中心' }
  },
  // 角色专属（其他三个角色的入口，不参与门诊 distill）
  {
    path: '/lab-test-detail/:id',
    name: 'LabTestDetail',
    component: () => import('@/views/LabTestDetailView.vue'),
    meta: { navId: 'lab-test-manage', title: '检验详情' }
  },
  {
    path: '/lab-orders',
    name: 'LabDoctorOrders',
    component: () => import('@/views/LabDoctorOrdersView.vue'),
    meta: { navId: 'lab-orders', title: '检验申请' }
  },
  {
    path: '/lab-result-entry',
    name: 'LabResultEntry',
    component: () => import('@/views/LabResultEntryView.vue'),
    meta: { navId: 'lab-result-entry', title: '结果录入' }
  },
  {
    path: '/lab-test-manage',
    name: 'LabTestManagement',
    component: () => import('@/views/LabTestManagementView.vue'),
    meta: { navId: 'lab-test-manage', title: '检验管理' }
  },
  {
    path: '/exam-detail/:id',
    name: 'ExamDetail',
    component: () => import('@/views/ExamDetailView.vue'),
    meta: { navId: 'lab-manage', title: '检查详情' }
  },
  {
    path: '/exam-orders',
    name: 'ExamDoctorOrders',
    component: () => import('@/views/ExamDoctorOrdersView.vue'),
    meta: { navId: 'exam-orders', title: '检查申请' }
  },
  {
    path: '/result-entry',
    name: 'ResultEntry',
    component: () => import('@/views/ResultEntryView.vue'),
    meta: { navId: 'result-entry', title: '结果录入' }
  },
  {
    path: '/lab-manage',
    name: 'LabManagement',
    component: () => import('@/views/LabManagementView.vue'),
    meta: { navId: 'lab-manage', title: '检查管理' }
  },
  {
    path: '/pharmacy-dispense',
    name: 'PharmacyDispense',
    component: () => import('@/views/PharmacyDispenseView.vue'),
    meta: { navId: 'pharmacy-dispense', title: '药房发药' }
  },
  {
    path: '/pharmacy-return',
    name: 'PharmacyReturn',
    component: () => import('@/views/PharmacyReturnView.vue'),
    meta: { navId: 'pharmacy-return', title: '药房退药' }
  },
  {
    path: '/pharmacy-inventory',
    name: 'PharmacyInventory',
    component: () => import('@/views/PharmacyInventoryView.vue'),
    meta: { navId: 'pharmacy-inventory', title: '药库管理' }
  },
  {
    path: '/pharmacy-transactions',
    name: 'PharmacyTransactions',
    component: () => import('@/views/PharmacyTransactionsView.vue'),
    meta: { navId: 'pharmacy-transactions', title: '交易记录' }
  },
  // 订单结果录入（深链：/orders/:id/result）
  {
    path: '/orders/:id/result',
    name: 'OrderResultEntry',
    component: () => import('@/views/OrderResultEntryView.vue'),
    meta: { title: '结果录入' }
  },
  { path: '/:pathMatch(.*)*', name: 'NotFound', component: () => import('@/views/NotFoundView.vue') }
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior() { return { top: 0 } }
})

export default router
