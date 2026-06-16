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
  {
    path: '/dashboard',
    name: 'Dashboard',
    component: () => import('@/views/DashboardView.vue'),
    meta: { navId: 'dashboard', title: '工作台' }
  },
  // 患者查看
  {
    path: '/patient-list',
    name: 'PatientList',
    component: () => import('@/views/PatientListView.vue'),
    meta: { navId: 'patient-list', title: '患者查看' }
  },
  {
    path: '/patient-detail',
    name: 'PatientDetail',
    component: () => import('@/views/PatientDetailView.vue'),
    meta: { navId: 'patient-list', title: '患者详情' }
  },
  // 病历首页
  {
    path: '/medical-records',
    name: 'MedicalRecords',
    component: () => import('@/views/MedicalHistoryView.vue'),
    meta: { navId: 'medical-records', title: '病历首页' }
  },
  // 检查申请
  {
    path: '/orders/exam/create',
    name: 'ExamOrderCreate',
    component: () => import('@/views/ExamOrderCreateView.vue'),
    meta: { navId: 'exam-order', title: '检查申请' }
  },
  // 检验申请
  {
    path: '/orders/lab/create',
    name: 'LabOrderCreate',
    component: () => import('@/views/LabOrderCreateView.vue'),
    meta: { navId: 'lab-order', title: '检验申请' }
  },
  // 看诊记录
  {
    path: '/consultation-record',
    name: 'ConsultationRecord',
    component: () => import('@/views/ConsultationRecordView.vue'),
    meta: { navId: 'consultation', title: '看诊记录' }
  },
  // 检查结果
  {
    path: '/results/exam',
    name: 'ExamResults',
    component: () => import('@/views/ExamResultsView.vue'),
    meta: { navId: 'exam-results', title: '检查结果' }
  },
  // 检验结果
  {
    path: '/results/lab',
    name: 'LabResults',
    component: () => import('@/views/LabResultsView.vue'),
    meta: { navId: 'lab-results', title: '检验结果' }
  },
  // 门诊确认
  {
    path: '/outpatient-confirm',
    name: 'OutpatientConfirm',
    component: () => import('@/views/OutpatientConfirmView.vue'),
    meta: { navId: 'outpatient-confirm', title: '门诊确认' }
  },
  // 检验医生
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
  // 检查医生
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
  // 处方
  {
    path: '/prescription',
    name: 'Prescription',
    component: () => import('@/views/PrescriptionView.vue'),
    meta: { navId: 'prescription', title: '开始处方' }
  },
  {
    path: '/prescription-review',
    name: 'PrescriptionReview',
    component: () => import('@/views/PrescriptionReviewView.vue'),
    meta: { navId: 'prescription', title: '处方审核' }
  },
  {
    path: '/ai-records',
    name: 'AiRecords',
    component: () => import('@/views/AiRecordsView.vue'),
    meta: { navId: 'consultation', title: 'AI 病历' }
  },
  {
    path: '/profile',
    name: 'Profile',
    component: () => import('@/views/ProfileView.vue'),
    meta: { navId: 'profile', title: '个人中心' }
  },
  {
    path: '/doctor-end',
    name: 'DoctorEnd',
    component: () => import('@/views/DoctorEndView.vue'),
    meta: { layout: 'blank', title: '医生端' }
  },
  // 保留旧的订单相关路由（兼容旧链接跳转）
  {
    path: '/orders',
    name: 'OrderList',
    component: () => import('@/views/OrderListView.vue'),
    meta: { navId: 'orders', title: '检查/检验' }
  },
  {
    path: '/orders/:id/result',
    name: 'OrderResult',
    component: () => import('@/views/OrderResultView.vue'),
    meta: { navId: 'orders', title: '上传检查结果' }
  },
  // 保留旧路由
  {
    path: '/medical-history',
    name: 'MedicalHistory',
    component: () => import('@/views/MedicalHistoryView.vue'),
    meta: { navId: 'medical-records', title: '病历首页' }
  },
  // 药房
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
  {
    path: '/dispense',
    name: 'Dispense',
    component: () => import('@/views/DispenseView.vue'),
    meta: { navId: 'dispense', title: '药房发药' }
  },
  { path: '/:pathMatch(.*)*', name: 'NotFound', component: () => import('@/views/NotFoundView.vue') }
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior() { return { top: 0 } }
})

export default router
