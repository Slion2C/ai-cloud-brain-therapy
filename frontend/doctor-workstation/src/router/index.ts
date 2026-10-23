import { createRouter, createWebHistory } from 'vue-router'
import type { RouteRecordRaw } from 'vue-router'
import { getDoctorToken } from '@/api/client'
import { getDoctorInfo } from '@/api/client'
import { resolveRoleGuardRedirect } from '@/router/roleRouting'

import '@/types/router'

const routes: RouteRecordRaw[] = [
  { path: '/login', name: 'Login', component: () => import('@/views/LoginView.vue'), meta: { layout: 'blank' } },
  { path: '/student-register', name: 'StudentRegister', component: () => import('@/views/StudentRegisterView.vue'), meta: { layout: 'blank', title: '学生注册' } },
  { path: '/training', name: 'TrainingList', component: () => import('@/views/TrainingListView.vue'), meta: { navId: 'training', title: '实训案例', roles: ['student'] } },
  { path: '/training/:id', name: 'TrainingCase', component: () => import('@/views/TrainingCaseView.vue'), meta: { navId: 'training', title: '案例作答', roles: ['student'] } },
  { path: '/training/staged/:id', name: 'TrainingStagedCase', component: () => import('@/views/TrainingStagedCaseView.vue'), meta: { navId: 'training', title: '分阶段病例', roles: ['student'] } },
  { path: '/training/lab/:id', name: 'TrainingLabReading', component: () => import('@/views/TrainingLabReadingView.vue'), meta: { navId: 'training', title: '检验判读', roles: ['student'] } },
  { path: '/training-manage', name: 'TrainingManage', component: () => import('@/views/TrainingManageView.vue'), meta: { navId: 'training-manage', title: '实训管理', roles: ['doctor', 'exam', 'lab'] } },
  { path: '/', redirect: '/dashboard' },
  { path: '/dashboard', name: 'Dashboard', component: () => import('@/views/DashboardView.vue'), meta: { navId: 'workbench', title: '今日接诊概览', roles: ['doctor'] } },
  { path: '/patient-list', name: 'PatientList', component: () => import('@/views/PatientListView.vue'), meta: { navId: 'patient-list', title: '患者查看', roles: ['doctor'] } },
  { path: '/patient-detail', name: 'PatientDetail', component: () => import('@/views/PatientDetailView.vue'), meta: { navId: 'patient-list', title: '患者详情', roles: ['doctor'] } },
  { path: '/medical-records', name: 'MedicalRecords', component: () => import('@/views/MedicalHistoryView.vue'), meta: { navId: 'medical-records', title: '病历首页', roles: ['doctor'] } },
  { path: '/orders/exam/create', name: 'ExamOrderCreate', component: () => import('@/views/ExamOrderCreateView.vue'), meta: { navId: 'exam-order', title: '开立检查申请', roles: ['doctor'] } },
  { path: '/orders/lab/create', name: 'LabOrderCreate', component: () => import('@/views/LabOrderCreateView.vue'), meta: { navId: 'lab-order', title: '开立检验申请', roles: ['doctor'] } },
  { path: '/orders/create', name: 'OrderCreate', component: () => import('@/views/OrderCreateView.vue'), meta: { navId: 'orders', title: '检查 / 检验申请', roles: ['doctor'] } },
  { path: '/consultation-record', name: 'ConsultationRecord', component: () => import('@/views/ConsultationRecordView.vue'), meta: { navId: 'consultation', title: '问诊记录', roles: ['doctor'] } },
  { path: '/results/exam', name: 'ExamResults', component: () => import('@/views/ExamResultsView.vue'), meta: { navId: 'exam-results', title: '检查结果', roles: ['doctor'] } },
  { path: '/critical-values', name: 'CriticalValues', component: () => import('@/views/CriticalValuesView.vue'), meta: { navId: 'critical-values', title: '危急值', roles: ['doctor'] } },
  { path: '/results/lab', name: 'LabResults', component: () => import('@/views/LabResultsView.vue'), meta: { navId: 'lab-results', title: '检验结果', roles: ['doctor'] } },
  { path: '/outpatient-confirm', name: 'OutpatientConfirm', component: () => import('@/views/OutpatientConfirmView.vue'), meta: { navId: 'outpatient-confirm', title: '门诊确认', roles: ['doctor'] } },
  { path: '/lab-test-detail/:id', name: 'LabTestDetail', component: () => import('@/views/LabTestDetailView.vue'), meta: { navId: 'lab-test-manage', title: '检验详情', roles: ['lab'] } },
  { path: '/lab-workbench', name: 'LabWorkbench', component: () => import('@/views/LabWorkbenchView.vue'), meta: { navId: 'lab-workbench', title: '检验工作台', roles: ['lab'] } },
  { path: '/lab-orders/:id/result', name: 'LabWorkspace', component: () => import('@/views/LabWorkspaceView.vue'), meta: { navId: 'lab-workbench', title: '检验结果录入', roles: ['lab'] } },
  { path: '/lab-patient-archive', name: 'LabPatientArchive', component: () => import('@/views/LabPatientArchiveView.vue'), meta: { navId: 'lab-patient-archive', title: '患者检验档案', roles: ['lab'] } },
  { path: '/lab-comparison', name: 'LabComparison', component: () => import('@/views/LabComparisonView.vue'), meta: { navId: 'lab-workbench', title: '检验指标对比', roles: ['lab'] } },
  { path: '/lab-orders', name: 'LabDoctorOrders', component: () => import('@/views/LabDoctorOrdersView.vue'), meta: { navId: 'lab-orders', title: '检验申请处理', roles: ['lab'] } },
  { path: '/lab-result-entry', name: 'LabResultEntry', component: () => import('@/views/LabResultEntryView.vue'), meta: { navId: 'lab-result-entry', title: '检验结果录入', roles: ['lab'] } },
  { path: '/lab-test-manage', name: 'LabTestManage', component: () => import('@/views/LabTestManagementView.vue'), meta: { navId: 'lab-test-manage', title: '检验管理', roles: ['lab'] } },
  { path: '/exam-detail/:id', name: 'ExamDetail', component: () => import('@/views/ExamDetailView.vue'), meta: { navId: 'exam-workbench', title: '检查详情', roles: ['exam'] } },
  { path: '/exam-workbench', name: 'ExamWorkbench', component: () => import('@/views/ExamWorkbenchView.vue'), meta: { navId: 'exam-workbench', title: '检查工作台', roles: ['exam'] } },
  { path: '/patient-archive', name: 'PatientArchive', component: () => import('@/views/PatientArchiveView.vue'), meta: { navId: 'patient-archive', title: '患者档案', roles: ['exam'] } },
  { path: '/exam-comparison', name: 'ExamComparison', component: () => import('@/views/ExamComparisonView.vue'), meta: { navId: 'patient-archive', title: '前后影像对比', roles: ['exam'] } },
  { path: '/exam-orders', redirect: '/exam-workbench' },
  { path: '/result-entry', redirect: '/exam-workbench' },
  { path: '/lab-manage', redirect: '/exam-workbench' },
  { path: '/prescription', name: 'Prescription', component: () => import('@/views/PrescriptionView.vue'), meta: { navId: 'prescription', title: '处方处理', roles: ['doctor'] } },
  { path: '/prescription-review', name: 'PrescriptionReview', component: () => import('@/views/PrescriptionReviewView.vue'), meta: { navId: 'prescription', title: '处方审核', roles: ['doctor'] } },
  { path: '/ai-records', name: 'AiRecords', component: () => import('@/views/AiRecordsView.vue'), meta: { navId: 'consultation', title: 'AI 病历', roles: ['doctor'] } },
  { path: '/profile', name: 'Profile', component: () => import('@/views/ProfileView.vue'), meta: { navId: 'profile', title: '个人中心' } },
  { path: '/doctor-end', name: 'DoctorEnd', component: () => import('@/views/DoctorEndView.vue'), meta: { layout: 'blank', title: '医生端' } },
  { path: '/orders', name: 'OrderList', component: () => import('@/views/OrderListView.vue'), meta: { navId: 'orders', title: '检查检验', roles: ['doctor'] } },
  { path: '/orders/:id/result', name: 'OrderResult', component: () => import('@/views/OrderResultView.vue'), meta: { navId: 'orders', title: '上传检查结果', roles: ['exam'] } },
  { path: '/workbench', name: 'OutpatientWorkbench', component: () => import('@/views/OutpatientWorkbench.vue'), meta: { navId: 'workbench', title: '门诊工作台', roles: ['doctor'] } },
  { path: '/medical-history', name: 'MedicalHistory', component: () => import('@/views/MedicalHistoryView.vue'), meta: { navId: 'medical-records', title: '病历首页', roles: ['doctor'] } },
  { path: '/pharmacy-workbench', name: 'PharmacyWorkbench', component: () => import('@/views/PharmacyWorkbenchView.vue'), meta: { navId: 'pharmacy-workbench', title: '药房统一工作台', roles: ['pharmacy'] } },
  { path: '/pharmacy-dispense', name: 'PharmacyDispense', redirect: to => ({ path: '/pharmacy-workbench', query: { ...to.query, view: 'queue', queue: 'dispense' } }) },
  { path: '/pharmacy-return', name: 'PharmacyReturn', redirect: to => ({ path: '/pharmacy-workbench', query: { ...to.query, view: 'queue', queue: 'return' } }) },
  { path: '/pharmacy-inventory', name: 'PharmacyInventory', redirect: to => ({ path: '/pharmacy-workbench', query: { ...to.query, view: 'inventory' } }) },
  { path: '/pharmacy-transactions', name: 'PharmacyTransactions', redirect: to => ({ path: '/pharmacy-workbench', query: { ...to.query, view: 'transactions' } }) },
  { path: '/dispense', name: 'Dispense', redirect: to => ({ path: '/pharmacy-workbench', query: { ...to.query, view: 'queue', queue: 'dispense' } }) },
  { path: '/:pathMatch(.*)*', name: 'NotFound', component: () => import('@/views/NotFoundView.vue') },
]

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes,
  scrollBehavior() { return { top: 0 } },
})

router.beforeEach((to) => {
  if (to.meta?.layout === 'blank') return true
  if (!getDoctorToken()) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  const requiredRoles = to.meta?.roles
  if (requiredRoles?.length) {
    const roleId = getDoctorInfo()?.roleId || localStorage.getItem('doctorRoleId') || ''
    const redirect = resolveRoleGuardRedirect(roleId, requiredRoles)
    if (redirect) {
      return { path: redirect }
    }
  }
  return true
})

export default router
