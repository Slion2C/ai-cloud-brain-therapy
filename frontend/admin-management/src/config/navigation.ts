export type AdminDomain = 'workbench' | 'teaching' | 'people' | 'clinical' | 'devices' | 'governance'

export interface DomainTab {
  id: string
  label: string
  to: string
  description?: string
}

export interface DomainNavigation {
  id: AdminDomain
  label: string
  shortLabel: string
  icon: string
  entry: string
  description: string
  tabs: DomainTab[]
}

export const adminDomains: DomainNavigation[] = [
  {
    id: 'workbench', label: '工作台', shortLabel: '工作台', entry: '/', icon: '⌂',
    description: '查看今日运营状态、待处理事项与关键异常。',
    tabs: [
      { id: 'overview', label: '运营总览', to: '/', description: '今日业务与待办' },
      { id: 'ai', label: 'AI 管理中心', to: '/ai', description: '建议、任务与运行质量' },
      { id: 'statistics', label: '统计报表', to: '/statistics/visits', description: '门诊、科室、医生与处方分析' },
    ],
  },
  {
    id: 'teaching', label: '实训教学', shortLabel: '教学', entry: '/teaching', icon: '✎',
    description: '监督实训案例、场次邀请码和学生账号；出题仍在医生工作站。',
    tabs: [
      { id: 'teaching-overview', label: '教学总览', to: '/teaching', description: '案例、学生与作答进度' },
      { id: 'teaching-cases', label: '案例', to: '/teaching/cases', description: '发布状态与隐私确认' },
      { id: 'teaching-invites', label: '场次与邀请码', to: '/teaching/invites' },
      { id: 'teaching-students', label: '学生', to: '/teaching/students' },
    ],
  },
  {
    id: 'people', label: '人员与组织', shortLabel: '人员', entry: '/users', icon: '◎',
    description: '维护患者、医生、科室和管理员信息。',
    tabs: [
      { id: 'users', label: '患者', to: '/users' },
      { id: 'doctors', label: '医生', to: '/doctors' },
      { id: 'departments', label: '科室', to: '/departments' },
      { id: 'admins', label: '管理员', to: '/admin-accounts' },
    ],
  },
  {
    id: 'clinical', label: '诊疗业务', shortLabel: '诊疗', entry: '/schedules', icon: '＋',
    description: '管理排班、检查检验项目和药品目录。',
    tabs: [
      { id: 'schedules', label: '排班', to: '/schedules' },
      { id: 'registrations', label: '挂号与候诊', to: '/registrations', description: '签到、叫号与队列' },
      { id: 'pharmacy', label: '药房工作区', to: '/pharmacy', description: '库存与待发药' },
      { id: 'quality', label: '门诊质控', to: '/quality', description: '病历与闭环异常' },
      { id: 'exam-items', label: '检查项目', to: '/exam-items' },
      { id: 'lab-items', label: '检验项目', to: '/lab-items' },
      { id: 'drugs', label: '药品', to: '/drugs' },
    ],
  },
  {
    id: 'devices', label: '设备与检查', shortLabel: '设备', entry: '/devices', icon: '▦',
    description: '统一查看设备状态、分类、维保和使用记录。',
    tabs: [
      { id: 'device-overview', label: '设备总览', to: '/devices' },
      { id: 'device-categories', label: '设备分类', to: '/device-categories' },
      { id: 'device-maintenance', label: '维保记录', to: '/device-maintenance' },
      { id: 'device-usage', label: '使用记录', to: '/device-usage' },
      { id: 'inspection', label: '检查检验工作区', to: '/inspection', description: '待处理与异常结果' },
    ],
  },
  {
    id: 'governance', label: '系统治理', shortLabel: '治理', entry: '/knowledge-base', icon: '⚙',
    description: '维护知识、通知、AI 审计、系统配置与权限。',
    tabs: [
      { id: 'knowledge', label: '知识库', to: '/knowledge-base' },
      { id: 'notification-templates', label: '通知模板', to: '/notification-templates' },
      { id: 'notification-audit', label: '通知审计', to: '/notification-audit' },
      { id: 'ai-logs', label: 'AI 调用日志', to: '/ai-logs' },
      { id: 'system-config', label: '系统配置', to: '/system-config' },
      { id: 'rbac', label: '权限管理', to: '/rbac/roles' },
    ],
  },
]

export const aiTabs: DomainTab[] = [
  { id: 'ai-overview', label: 'AI 总览', to: '/ai', description: '健康状态与闭环进度' },
  { id: 'ai-tasks', label: '行动闭环', to: '/ai/tasks', description: '从判断、执行到验收' },
  { id: 'ai-monitoring', label: '运行监控', to: '/ai/monitoring', description: '调用质量与服务记录' },
  { id: 'ai-config', label: '应用配置', to: '/ai/config', description: '场景与分析要求' },
]

export const statisticsTabs: DomainTab[] = [
  { id: 'stat-visits', label: '门诊量', to: '/statistics/visits' },
  { id: 'stat-departments', label: '科室分布', to: '/statistics/departments' },
  { id: 'stat-doctors', label: '医生排行', to: '/statistics/doctors' },
  { id: 'stat-prescriptions', label: '处方风险', to: '/statistics/prescriptions' },
]

const allTabs = [...adminDomains.flatMap(domain => domain.tabs), ...aiTabs, ...statisticsTabs]

export function findDomain(path: string): AdminDomain {
  if (path === '/ai' || path.startsWith('/ai/') || path.startsWith('/statistics/')) return 'workbench'
  const found = adminDomains.find(domain => domain.tabs.some(tab => tab.to === path || (tab.to !== '/' && path.startsWith(`${tab.to}/`))))
  return found?.id || 'workbench'
}

export function findTab(path: string): DomainTab | undefined {
  if (path === '/ai/outcomes' || path.startsWith('/ai/outcomes/')) return aiTabs.find(tab => tab.id === 'ai-tasks')
  return [...allTabs].sort((a, b) => b.to.length - a.to.length).find(tab => tab.to === path || (tab.to !== '/' && path.startsWith(`${tab.to}/`)))
}

export function tabsForRoute(path: string, tabGroup?: string): DomainTab[] {
  if (tabGroup === 'ai' || path === '/ai' || path.startsWith('/ai/')) return aiTabs
  if (tabGroup === 'statistics' || path.startsWith('/statistics')) return statisticsTabs
  return adminDomains.find(domain => domain.id === findDomain(path))?.tabs || []
}

export function domainById(id?: string): DomainNavigation {
  return adminDomains.find(domain => domain.id === id) || adminDomains[0]
}
