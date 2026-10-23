import { createRouter, createWebHistory } from 'vue-router'
import type { RouteRecordRaw } from 'vue-router'
import '@/types/router'
import { getAdminToken, clearAdminSession } from '@/api/client'
import { firstAccessiblePath, hasAdminPermission, permissionForPath } from '@/auth/access'

const pageMeta = (navId: string, title: string, domain: 'workbench' | 'teaching' | 'people' | 'clinical' | 'devices' | 'governance', tab: string, extra: Record<string, unknown> = {}) => ({ navId, title, domain, tab, ...extra })

const routes: RouteRecordRaw[] = [
  { path: '/login', name: 'Login', component: () => import('@/views/LoginView.vue'), meta: { layout: 'blank', title: '管理员登录' } },
  { path: '/forbidden', name: 'Forbidden', component: () => import('@/views/ForbiddenView.vue'), meta: { title: '无访问权限' } },
  { path: '/', name: 'Home', component: () => import('@/views/HomeView.vue'), meta: pageMeta('home', '运营总览', 'workbench', 'overview') },
  { path: '/ai', name: 'AiCenter', component: () => import('@/views/ManagementAiCenterView.vue'), meta: pageMeta('ai-center', 'AI 管理中心', 'workbench', 'ai', { tabGroup: 'ai' }) },
  { path: '/ai/tasks', name: 'AiTasks', component: () => import('@/views/ManagementTasksView.vue'), meta: pageMeta('ai-tasks', '建议与任务', 'workbench', 'ai-tasks', { tabGroup: 'ai' }) },
  { path: '/ai/config', name: 'AiConfig', component: () => import('@/views/ManagementAiConfigView.vue'), meta: pageMeta('ai-config', '应用配置', 'workbench', 'ai-config', { tabGroup: 'ai' }) },
  { path: '/ai/monitoring', name: 'AiMonitoring', component: () => import('@/views/ManagementMonitoringView.vue'), meta: pageMeta('ai-monitoring', '运行监控', 'workbench', 'ai-monitoring', { tabGroup: 'ai' }) },
  { path: '/ai/outcomes', name: 'AiOutcomes', component: () => import('@/views/ManagementTasksView.vue'), meta: pageMeta('ai-tasks', '行动闭环', 'workbench', 'ai-tasks', { tabGroup: 'ai', legacyView: 'outcomes' }) },
  { path: '/statistics/visits', name: 'StatisticsVisits', component: () => import('@/views/OperationsAnalyticsView.vue'), meta: pageMeta('stat-visits', '门诊量', 'workbench', 'statistics', { tabGroup: 'statistics' }) },
  { path: '/statistics/departments', name: 'StatisticsDepartments', component: () => import('@/views/StatisticsDepartmentsView.vue'), meta: pageMeta('stat-depts', '科室分布', 'workbench', 'statistics', { tabGroup: 'statistics' }) },
  { path: '/statistics/doctors', name: 'StatisticsDoctors', component: () => import('@/views/StatisticsDoctorsView.vue'), meta: pageMeta('stat-doctors', '医生排行', 'workbench', 'statistics', { tabGroup: 'statistics' }) },
  { path: '/statistics/prescriptions', name: 'StatisticsPrescriptions', component: () => import('@/views/StatisticsPrescriptionsView.vue'), meta: pageMeta('stat-prescriptions', '处方风险', 'workbench', 'statistics', { tabGroup: 'statistics' }) },
  { path: '/teaching', name: 'TeachingOverview', component: () => import('@/views/TeachingOverviewView.vue'), meta: pageMeta('teaching', '教学总览', 'teaching', 'teaching-overview') },
  { path: '/teaching/cases', name: 'TeachingCases', component: () => import('@/views/TeachingCasesView.vue'), meta: pageMeta('teaching-cases', '实训案例', 'teaching', 'teaching-cases') },
  { path: '/teaching/invites', name: 'TeachingInvites', component: () => import('@/views/TeachingInvitesView.vue'), meta: pageMeta('teaching-invites', '场次与邀请码', 'teaching', 'teaching-invites') },
  { path: '/teaching/students', name: 'StudentAccounts', component: () => import('@/views/StudentAccountsView.vue'), meta: pageMeta('teaching-students', '实训学生', 'teaching', 'teaching-students') },
  { path: '/users', name: 'UserManagement', component: () => import('@/views/UserManagementView.vue'), meta: pageMeta('users', '患者', 'people', 'users') },
  { path: '/doctors', name: 'DoctorManagement', component: () => import('@/views/DoctorManagementView.vue'), meta: pageMeta('doctors', '医生', 'people', 'doctors') },
  { path: '/students', redirect: '/teaching/students' },
  { path: '/departments', name: 'DepartmentManagement', component: () => import('@/views/DepartmentManagementView.vue'), meta: pageMeta('depts', '科室', 'people', 'departments') },
  { path: '/admin-accounts', name: 'AdminAccounts', component: () => import('@/views/AdminAccountsView.vue'), meta: pageMeta('admin-accounts', '管理员', 'people', 'admins') },
  { path: '/schedules', name: 'ScheduleManagement', component: () => import('@/views/ScheduleManagementView.vue'), meta: pageMeta('schedules', '排班', 'clinical', 'schedules') },
  { path: '/registrations', name: 'RegistrationManagement', component: () => import('@/views/RegistrationManagementView.vue'), meta: pageMeta('registrations', '挂号与候诊', 'clinical', 'registrations') },
  { path: '/pharmacy', name: 'PharmacyManagement', component: () => import('@/views/PharmacyManagementView.vue'), meta: pageMeta('pharmacy', '药房工作区', 'clinical', 'pharmacy') },
  { path: '/quality', name: 'OutpatientQuality', component: () => import('@/views/OutpatientQualityView.vue'), meta: pageMeta('quality', '门诊质控', 'clinical', 'quality') },
  { path: '/exam-items', name: 'ExamItems', component: () => import('@/views/ExamItemsView.vue'), meta: pageMeta('exam-items', '检查项目', 'clinical', 'exam-items') },
  { path: '/lab-items/critical-rules', name: 'LabCriticalRules', component: () => import('@/views/LabCriticalRulesView.vue'), meta: pageMeta('lab-items', '检验危急值', 'clinical', 'lab-items') },
  { path: '/lab-items', name: 'LabItems', component: () => import('@/views/LabItemsView.vue'), meta: pageMeta('lab-items', '检验项目', 'clinical', 'lab-items') },
  { path: '/drugs/knowledge', name: 'DrugKnowledge', component: () => import('@/views/DrugKnowledgeView.vue'), meta: pageMeta('drugs', '处方审核药品知识', 'clinical', 'drugs') },
  { path: '/drugs', name: 'DrugManagement', component: () => import('@/views/DrugManagementView.vue'), meta: pageMeta('drugs', '药品', 'clinical', 'drugs') },
  { path: '/devices', name: 'Devices', component: () => import('@/views/DevicesView.vue'), meta: pageMeta('devices', '设备总览', 'devices', 'device-overview') },
  { path: '/device-categories', name: 'DeviceCategories', component: () => import('@/views/DeviceCategoriesView.vue'), meta: pageMeta('device-categories', '设备分类', 'devices', 'device-categories') },
  { path: '/device-maintenance', name: 'DeviceMaintenance', component: () => import('@/views/DeviceMaintenanceView.vue'), meta: pageMeta('device-maintenance', '维保记录', 'devices', 'device-maintenance') },
  { path: '/device-usage', name: 'DeviceUsage', component: () => import('@/views/DeviceUsageView.vue'), meta: pageMeta('device-usage', '使用记录', 'devices', 'device-usage') },
  { path: '/inspection', name: 'InspectionManagement', component: () => import('@/views/InspectionManagementView.vue'), meta: pageMeta('inspection', '检查检验工作区', 'devices', 'inspection') },
  { path: '/knowledge-base', name: 'KnowledgeBase', component: () => import('@/views/KnowledgeBaseView.vue'), meta: pageMeta('knowledge', '知识库', 'governance', 'knowledge') },
  { path: '/notification-templates', name: 'NotificationTemplates', component: () => import('@/views/NotificationTemplatesView.vue'), meta: pageMeta('notification-templates', '通知模板', 'governance', 'notification-templates') },
  { path: '/notification-audit', name: 'NotificationAudit', component: () => import('@/views/NotificationAuditView.vue'), meta: pageMeta('notification-audit', '通知审计', 'governance', 'notification-audit') },
  { path: '/ai-logs', name: 'AiLogs', component: () => import('@/views/AiLogsView.vue'), meta: pageMeta('ai-logs', 'AI 调用日志', 'governance', 'ai-logs') },
  { path: '/system-config', name: 'SystemConfig', component: () => import('@/views/SystemConfigView.vue'), meta: pageMeta('system-config', '系统配置', 'governance', 'system-config') },
  { path: '/rbac/roles', name: 'RbacRoles', component: () => import('@/views/RbacRolesView.vue'), meta: pageMeta('rbac-roles', '角色管理', 'governance', 'rbac') },
  { path: '/rbac/menus', name: 'RbacMenus', component: () => import('@/views/RbacMenusView.vue'), meta: pageMeta('rbac-menus', '菜单管理', 'governance', 'rbac') },
  { path: '/rbac/permissions', name: 'RbacPermissions', component: () => import('@/views/RbacPermissionsView.vue'), meta: pageMeta('rbac-permissions', '权限点管理', 'governance', 'rbac') },
  { path: '/:pathMatch(.*)*', name: 'NotFound', component: () => import('@/views/NotFoundView.vue'), meta: { title: '页面未找到' } },
]

routes.forEach(route => {
  if (!route.redirect && route.path !== '/login' && route.path !== '/forbidden' && !route.path.includes(':pathMatch')) {
    route.meta = { ...route.meta, permission: permissionForPath(route.path) }
  }
})

const router = createRouter({ history: createWebHistory(import.meta.env.BASE_URL), routes, scrollBehavior: () => ({ top: 0 }) })

router.beforeEach((to) => {
  const token = getAdminToken()
  if (to.path === '/login') {
    return token ? firstAccessiblePath() : true
  }
  if (!token) {
    clearAdminSession()
    return { name: 'Login', query: { redirect: to.fullPath } }
  }
  const permission = (to.meta.permission as string | undefined) || permissionForPath(to.path)
  if (permission && !hasAdminPermission(permission)) {
    return { name: 'Forbidden', query: { from: to.fullPath } }
  }
  return true
})

export default router
