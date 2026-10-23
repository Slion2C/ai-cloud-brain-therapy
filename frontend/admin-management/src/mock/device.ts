// ─── 设备分类数据 ───
export const mockDeviceCategories = [
  { categoryId: 1, categoryName: '影像设备', categoryCode: 'IMG', enabled: true, deviceCount: 8, remark: 'CT、MRI、超声等' },
  { categoryId: 2, categoryName: '检验设备', categoryCode: 'LAB', enabled: true, deviceCount: 5, remark: '生化分析仪、血细胞分析仪等' },
  { categoryId: 3, categoryName: '监护设备', categoryCode: 'MON', enabled: true, deviceCount: 4, remark: '心电监护仪、血压监护仪等' },
  { categoryId: 4, categoryName: '治疗设备', categoryCode: 'TREAT', enabled: false, deviceCount: 3, remark: '呼吸机、透析机等' },
]

export const mockDeviceGroups = [
  { groupCode: 'CT', groupName: 'CT 设备', resourceKind: 'EXAM', requiredDeviceCount: 1, totalCount: 1, availableCount: 1, busyCount: 0, unavailableCount: 0 },
  { groupCode: 'MRI', groupName: 'MRI 设备', resourceKind: 'EXAM', requiredDeviceCount: 1, totalCount: 1, availableCount: 1, busyCount: 0, unavailableCount: 0 },
  { groupCode: 'US_GENERAL', groupName: '通用超声设备', resourceKind: 'EXAM', requiredDeviceCount: 1, totalCount: 1, availableCount: 0, busyCount: 0, unavailableCount: 1 },
  { groupCode: 'ECG_REST', groupName: '常规心电设备', resourceKind: 'EXAM', requiredDeviceCount: 1, totalCount: 1, availableCount: 1, busyCount: 0, unavailableCount: 0 },
  { groupCode: 'LAB_CBC', groupName: '血液分析设备', resourceKind: 'LAB', requiredDeviceCount: 1, totalCount: 1, availableCount: 1, busyCount: 0, unavailableCount: 0 },
  { groupCode: 'LAB_CHEMISTRY', groupName: '生化分析设备', resourceKind: 'LAB', requiredDeviceCount: 1, totalCount: 1, availableCount: 1, busyCount: 0, unavailableCount: 0 },
]

// ─── 设备数据 ───
export const mockDevices = [
  { deviceId: 1, deviceCode: 'CT-001', deviceName: '西门子 SOMATOM CT', groupCode: 'CT', groupName: 'CT 设备', resourceKind: 'EXAM', categoryId: 1, categoryName: '影像设备', departmentId: 6, departmentName: '影像科', manufacturer: '西门子医疗', model: 'SOMATOM go.Top', location: '门诊楼 3 层 CT 室', status: 'ENABLED', purchaseDate: '2024-06-01', lastMaintenanceAt: '2026-06-20T10:00:00', usageCount: 1280, maintenanceCount: 3, abnormalCount: 1, remark: '常规检查设备', createdAt: '2024-06-01', updatedAt: '2026-06-24' },
  { deviceId: 2, deviceCode: 'MRI-001', deviceName: 'GE Signa MRI', groupCode: 'MRI', groupName: 'MRI 设备', resourceKind: 'EXAM', categoryId: 1, categoryName: '影像设备', departmentId: 6, departmentName: '影像科', manufacturer: 'GE 医疗', model: 'Signa Architect', location: '门诊楼 2 层 MRI 室', status: 'ENABLED', purchaseDate: '2024-08-15', lastMaintenanceAt: '2026-06-18T14:00:00', usageCount: 856, maintenanceCount: 2, abnormalCount: 0, remark: '', createdAt: '2024-08-15', updatedAt: '2026-06-24' },
  { deviceId: 3, deviceCode: 'US-001', deviceName: '飞利浦超声诊断仪', groupCode: 'US_GENERAL', groupName: '通用超声设备', resourceKind: 'EXAM', categoryId: 1, categoryName: '影像设备', departmentId: 6, departmentName: '影像科', manufacturer: '飞利浦医疗', model: 'EPIQ 7C', location: '门诊楼 3 层超声室', status: 'MAINTENANCE', purchaseDate: '2023-12-01', lastMaintenanceAt: '2026-06-24T09:00:00', usageCount: 2100, maintenanceCount: 5, abnormalCount: 2, remark: '探头需更换', createdAt: '2023-12-01', updatedAt: '2026-06-24' },
  { deviceId: 4, deviceCode: 'LAB-001', deviceName: '罗氏生化分析仪', groupCode: 'LAB_CHEMISTRY', groupName: '生化分析设备', resourceKind: 'LAB', categoryId: 2, categoryName: '检验设备', departmentId: 7, departmentName: '检验科', manufacturer: '罗氏诊断', model: 'Cobas 8000', location: '检验楼 2 层生化室', status: 'ENABLED', purchaseDate: '2025-03-01', lastMaintenanceAt: '2026-06-15T11:00:00', usageCount: 3200, maintenanceCount: 4, abnormalCount: 1, remark: '', createdAt: '2025-03-01', updatedAt: '2026-06-24' },
  { deviceId: 5, deviceCode: 'MON-001', deviceName: '迈瑞心电监护仪', groupCode: '', groupName: '', resourceKind: 'EXAM', categoryId: 3, categoryName: '监护设备', departmentId: 1, departmentName: '神经内科', manufacturer: '迈瑞医疗', model: 'iPM 9800', location: '住院楼 5 层护士站', status: 'ABNORMAL', purchaseDate: '2024-01-15', lastMaintenanceAt: '2026-06-10T15:00:00', usageCount: 560, maintenanceCount: 6, abnormalCount: 3, remark: '心电导联线接触不良', createdAt: '2024-01-15', updatedAt: '2026-06-23' },
]

// ─── 设备维保记录数据 ───
export const mockDeviceMaintenanceRecords = [
  { recordId: 1, deviceId: 1, deviceName: '西门子 SOMATOM CT', type: 'MAINTENANCE', description: '定期保养 - 球管检查、探测器校准', handler: '张工', cost: 5000, happenedAt: '2026-06-20', createdAt: '2026-06-20' },
  { recordId: 2, deviceId: 3, deviceName: '飞利浦超声诊断仪', type: 'REPAIR', description: '更换超声探头连接线缆', handler: '李工', cost: 3500, happenedAt: '2026-06-24', createdAt: '2026-06-24' },
  { recordId: 3, deviceId: 1, deviceName: '西门子 SOMATOM CT', type: 'INSPECTION', description: '年度计量检测', handler: '计量院', cost: 2000, happenedAt: '2026-06-01', createdAt: '2026-06-01' },
]

// ─── 设备使用记录数据 ───
export const mockDeviceUsageRecords = [
  { recordId: 1, deviceId: 1, deviceName: '西门子 SOMATOM CT', examOrderId: 1001, patientName: '王小明', doctorName: '张明远', usedAt: '2026-06-25 09:30', duration: 15 },
  { recordId: 2, deviceId: 1, deviceName: '西门子 SOMATOM CT', examOrderId: 1002, patientName: '李芳', doctorName: '李慧文', usedAt: '2026-06-25 10:00', duration: 20 },
  { recordId: 3, deviceId: 2, deviceName: 'GE Signa MRI', examOrderId: 1003, patientName: '赵强', doctorName: '张明远', usedAt: '2026-06-25 08:45', duration: 30 },
]

// ─── 设备统计数据 ───
export const mockDeviceStatistics = {
  totalDevices: 20,
  usageCount: 128,
  maintenanceCount: 12,
  abnormalCount: 3,
  usageRate: 0.76,
  categoryDistribution: [
    { categoryName: '影像设备', count: 8 },
    { categoryName: '检验设备', count: 5 },
    { categoryName: '监护设备', count: 4 },
    { categoryName: '治疗设备', count: 3 },
  ],
  monthlyUsageTrend: [
    { month: '2026-01', count: 980 },
    { month: '2026-02', count: 1050 },
    { month: '2026-03', count: 1120 },
    { month: '2026-04', count: 1080 },
    { month: '2026-05', count: 1200 },
    { month: '2026-06', count: 1280 },
  ],
}

