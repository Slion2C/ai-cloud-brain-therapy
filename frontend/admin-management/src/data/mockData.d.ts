import type { AdminUser, Doctor, Department, Schedule, Drug, KnowledgeEntry, AiLog, SystemConfig, AdminAccount, ExamItem, LabItem, NotificationTemplate, NotificationAuditLog, AiPrompt, DiseaseRule, IndicatorRule, DeviceCategory, Device, DeviceMaintenanceRecord, DeviceUsageRecord, DeviceStatistics, RbacRole, RbacMenu, RbacPermission, StatisticsOverview, DoctorRanking, DepartmentStats, PharmacyStats } from '@/types'

export const mockUsers: AdminUser[]
export const mockDoctors: Doctor[]
export const mockDepartments: Department[]
export const mockSchedules: Schedule[]
export const mockDrugs: Drug[]
export const mockKnowledge: KnowledgeEntry[]
export const mockAiLogs: AiLog[]
export const mockSystemConfigs: SystemConfig[]
export const mockDocuments: Record<string, any>[]
export const mockAdminAccounts: AdminAccount[]
export const mockExamItems: ExamItem[]
export const mockLabItems: LabItem[]
export const mockNotificationTemplates: NotificationTemplate[]
export const mockNotificationAudit: NotificationAuditLog[]
export const mockDashboardStats: Record<string, any>
export const mockAiPrompts: AiPrompt[]
export const mockDiseaseRules: DiseaseRule[]
export const mockIndicatorRules: IndicatorRule[]
export const mockDeviceCategories: DeviceCategory[]
export const mockDevices: Device[]
export const mockDeviceMaintenanceRecords: DeviceMaintenanceRecord[]
export const mockDeviceUsageRecords: DeviceUsageRecord[]
export const mockDeviceStatistics: DeviceStatistics & { categoryDistribution: { categoryName: string; count: number }[]; monthlyUsageTrend: { month: string; count: number }[] }
export const mockRbacRoles: RbacRole[]
export const mockRbacMenus: RbacMenu[]
export const mockRbacPermissions: RbacPermission[]
export const mockStatisticsOverview: StatisticsOverview
export const mockDoctorRankings: DoctorRanking[]
export const mockDepartmentStats: DepartmentStats[]
export const mockPharmacyStats: PharmacyStats
