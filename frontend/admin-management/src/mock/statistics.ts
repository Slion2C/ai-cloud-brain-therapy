// ================================================================
// 统计相关 mock 数据
// ================================================================

export const mockDashboardStats = {
  aiCallCount: 4892,
  aiFailCount: 37,
  totalUsers: 15420,
  totalDoctors: 86,
  todayRegistrations: 326,
  highRiskPrescriptions: 5,
}

export const mockStatisticsOverview = {
  todayRegistrations: 326,
  todayConsultations: 278,
  todayPrescriptions: 198,
  todayExamOrders: 45,
  todayLabOrders: 67,
  activeDoctors: 42,
  availableBeds: 128,
  pendingReviews: 12,
  highRiskPrescriptions: 5,
}

export const mockDoctorRankings = [
  { doctorName: '张明远', departmentName: '神经内科', consultationCount: 38, completionRate: 0.95, prescriptionCount: 52 },
  { doctorName: '李敏', departmentName: '心血管内科', consultationCount: 35, completionRate: 0.92, prescriptionCount: 48 },
  { doctorName: '王磊', departmentName: '呼吸内科', consultationCount: 32, completionRate: 0.97, prescriptionCount: 44 },
  { doctorName: '陈静', departmentName: '内分泌科', consultationCount: 28, completionRate: 0.88, prescriptionCount: 39 },
  { doctorName: '赵刚', departmentName: '骨科', consultationCount: 26, completionRate: 0.91, prescriptionCount: 36 },
  { doctorName: '刘洋', departmentName: '消化内科', consultationCount: 24, completionRate: 0.93, prescriptionCount: 33 },
  { doctorName: '黄婷', departmentName: '妇产科', consultationCount: 22, completionRate: 0.90, prescriptionCount: 30 },
  { doctorName: '周强', departmentName: '儿科', consultationCount: 20, completionRate: 0.87, prescriptionCount: 27 },
]

export const mockDepartmentStats = [
  { departmentName: '神经内科', registrationCount: 89, consultationCount: 82, revenue: 42800 },
  { departmentName: '心血管内科', registrationCount: 76, consultationCount: 70, revenue: 38500 },
  { departmentName: '呼吸内科', registrationCount: 68, consultationCount: 65, revenue: 31200 },
  { departmentName: '内分泌科', registrationCount: 55, consultationCount: 50, revenue: 26800 },
  { departmentName: '骨科', registrationCount: 52, consultationCount: 48, revenue: 35600 },
  { departmentName: '消化内科', registrationCount: 48, consultationCount: 45, revenue: 22400 },
  { departmentName: '妇产科', registrationCount: 43, consultationCount: 40, revenue: 29800 },
  { departmentName: '儿科', registrationCount: 38, consultationCount: 35, revenue: 18500 },
]

export const mockPharmacyStats = {
  dispenseCount: 856,
  returnCount: 23,
  inventoryWarningCount: 7,
  nearExpireBatchCount: 3,
  expiredBatchCount: 0,
}
