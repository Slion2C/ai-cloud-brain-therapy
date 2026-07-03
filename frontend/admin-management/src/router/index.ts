import { createRouter, createWebHistory } from 'vue-router'
import type { RouteRecordRaw } from 'vue-router'

import '@/types/router'

const routes: RouteRecordRaw[] = [
  { path: '/login', name: 'Login', component: () => import('@/views/LoginView.vue'), meta: { layout: 'blank', title: '管理员登录' } },
  { path: '/', name: 'Home', component: () => import('@/views/HomeView.vue'), meta: { navId: 'home', title: '首页概览' } },
  { path: '/users', name: 'UserManagement', component: () => import('@/views/UserManagementView.vue'), meta: { navId: 'users', title: '患者管理' } },
  { path: '/doctors', name: 'DoctorManagement', component: () => import('@/views/DoctorManagementView.vue'), meta: { navId: 'doctors', title: '医生管理' } },
  { path: '/departments', name: 'DepartmentManagement', component: () => import('@/views/DepartmentManagementView.vue'), meta: { navId: 'depts', title: '科室管理' } },
  { path: '/schedules', name: 'ScheduleManagement', component: () => import('@/views/ScheduleManagementView.vue'), meta: { navId: 'schedules', title: '排班管理' } },
  { path: '/drugs', name: 'DrugManagement', component: () => import('@/views/DrugManagementView.vue'), meta: { navId: 'drugs', title: '药品管理' } },
  { path: '/knowledge-base', name: 'KnowledgeBase', component: () => import('@/views/KnowledgeBaseView.vue'), meta: { navId: 'knowledge', title: '知识库管理' } },
  { path: '/ai-logs', name: 'AiLogs', component: () => import('@/views/AiLogsView.vue'), meta: { navId: 'ai-logs', title: 'AI 调用日志' } },
  { path: '/admin-accounts', name: 'AdminAccounts', component: () => import('@/views/AdminAccountsView.vue'), meta: { navId: 'admin-accounts', title: '管理员账号' } },
  { path: '/exam-items', name: 'ExamItems', component: () => import('@/views/ExamItemsView.vue'), meta: { navId: 'exam-items', title: '检查项目管理' } },
  { path: '/lab-items', name: 'LabItems', component: () => import('@/views/LabItemsView.vue'), meta: { navId: 'lab-items', title: '检验项目管理' } },
  { path: '/notification-templates', name: 'NotificationTemplates', component: () => import('@/views/NotificationTemplatesView.vue'), meta: { navId: 'notification-templates', title: '通知模板' } },
  { path: '/notification-audit', name: 'NotificationAudit', component: () => import('@/views/NotificationAuditView.vue'), meta: { navId: 'notification-audit', title: '通知审计' } },
  { path: '/system-config', name: 'SystemConfig', component: () => import('@/views/SystemConfigView.vue'), meta: { navId: 'system-config', title: '系统配置' } },
  { path: '/devices', name: 'Devices', component: () => import('@/views/DevicesView.vue'), meta: { navId: 'devices', title: '设备管理' } },
  { path: '/device-maintenance', name: 'DeviceMaintenance', component: () => import('@/views/DeviceMaintenanceView.vue'), meta: { navId: 'device-maintenance', title: '维保记录' } },
  { path: '/device-usage', name: 'DeviceUsage', component: () => import('@/views/DeviceUsageView.vue'), meta: { navId: 'device-usage', title: '使用记录' } },
  { path: '/device-categories', name: 'DeviceCategories', component: () => import('@/views/DeviceCategoriesView.vue'), meta: { navId: 'device-categories', title: '设备分类' } },
  { path: '/statistics/visits', name: 'StatisticsVisits', component: () => import('@/views/StatisticsVisitsView.vue'), meta: { navId: 'stat-visits', title: '门诊量趋势' } },
  { path: '/statistics/departments', name: 'StatisticsDepartments', component: () => import('@/views/StatisticsDepartmentsView.vue'), meta: { navId: 'stat-depts', title: '科室分布' } },
  { path: '/statistics/doctors', name: 'StatisticsDoctors', component: () => import('@/views/StatisticsDoctorsView.vue'), meta: { navId: 'stat-doctors', title: '医生排行' } },
  { path: '/statistics/prescriptions', name: 'StatisticsPrescriptions', component: () => import('@/views/StatisticsPrescriptionsView.vue'), meta: { navId: 'stat-prescriptions', title: '处方风险' } },
  { path: '/rbac/roles', name: 'RbacRoles', component: () => import('@/views/RbacRolesView.vue'), meta: { navId: 'rbac-roles', title: '角色管理' } },
  { path: '/rbac/menus', name: 'RbacMenus', component: () => import('@/views/RbacMenusView.vue'), meta: { navId: 'rbac-menus', title: '菜单管理' } },
  { path: '/rbac/permissions', name: 'RbacPermissions', component: () => import('@/views/RbacPermissionsView.vue'), meta: { navId: 'rbac-permissions', title: '权限点管理' } },
  { path: '/:pathMatch(.*)*', name: 'NotFound', component: () => import('@/views/NotFoundView.vue') },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior() { return { top: 0 } },
})

export default router
