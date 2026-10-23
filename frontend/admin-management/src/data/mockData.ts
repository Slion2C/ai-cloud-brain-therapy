// ================================================================
// Mock 数据（向后兼容 - 实际数据已拆分到 src/mock/）
// 新代码请直接从 @/mock/ 或 @/composables/ 引用
// ================================================================

export { mockUsers } from '@/mock/users'
export { mockDoctors } from '@/mock/doctors'
export { mockDepartments } from '@/mock/departments'
export { mockSchedules } from '@/mock/schedules'
export { mockDrugs } from '@/mock/drugs'
export { mockDocuments } from '@/mock/documents'
export { mockAiLogs } from '@/mock/ai-logs'
export { mockExamItems, mockLabItems } from '@/mock/exam-lab'
export { mockNotificationTemplates, mockNotificationAudit } from '@/mock/notification'
export {
  mockDeviceCategories,
  mockDevices,
  mockDeviceMaintenanceRecords,
  mockDeviceUsageRecords,
  mockDeviceStatistics,
} from '@/mock/device'
export {
  mockDashboardStats,
  mockStatisticsOverview,
  mockDoctorRankings,
  mockDepartmentStats,
  mockPharmacyStats,
} from '@/mock/statistics'
export { mockAdminAccounts } from '@/mock/admin-accounts'
export { mockAiPrompts, mockDiseaseRules, mockIndicatorRules } from '@/mock/system'
export { mockRbacRoles, mockRbacMenus, mockRbacPermissions } from '@/mock/rbac'
