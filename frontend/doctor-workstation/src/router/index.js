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
  {
    path: '/patient-list',
    name: 'PatientList',
    component: () => import('@/views/PatientListView.vue'),
    meta: { navId: 'patient-list', title: '患者列表' }
  },
  {
    path: '/patient-detail',
    name: 'PatientDetail',
    component: () => import('@/views/PatientDetailView.vue'),
    meta: { navId: 'patient-list', title: '患者详情' }
  },
  {
    path: '/medical-history',
    name: 'MedicalHistory',
    component: () => import('@/views/MedicalHistoryView.vue'),
    meta: { navId: 'medical-history', title: '历史病历' }
  },
  {
    path: '/consultation-record',
    name: 'ConsultationRecord',
    component: () => import('@/views/ConsultationRecordView.vue'),
    meta: { navId: 'consultation', title: '问诊录入' }
  },
  {
    path: '/prescription',
    name: 'Prescription',
    component: () => import('@/views/PrescriptionView.vue'),
    meta: { navId: 'prescription', title: '处方开具' }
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
  {
    path: '/orders',
    name: 'OrderList',
    component: () => import('@/views/OrderListView.vue'),
    meta: { navId: 'orders', title: '检查/检验' }
  },
  {
    path: '/orders/create',
    name: 'OrderCreate',
    component: () => import('@/views/OrderCreateView.vue'),
    meta: { navId: 'orders', title: '开检查/检验单' }
  },
  {
    path: '/orders/:id/result',
    name: 'OrderResult',
    component: () => import('@/views/OrderResultView.vue'),
    meta: { navId: 'orders', title: '上传检查结果' }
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
