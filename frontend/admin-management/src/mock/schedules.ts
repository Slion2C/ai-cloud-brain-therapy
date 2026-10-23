// ─── 排班数据（覆盖 2026-06-29 周一 ~ 07-05 周日 一整周） ───
export const mockSchedules = [
  // ─── 周一 06-29 ───
  { id: 'sch-001', dept: '神经内科', doctor: '张明远', date: '2026-06-29', timeSlot: '08:00-12:00', maxCount: 20, booked: 8,  status: 'active' },
  { id: 'sch-002', dept: '心血管内科', doctor: '王建国', date: '2026-06-29', timeSlot: '08:00-12:00', maxCount: 20, booked: 18, status: 'active' },
  { id: 'sch-003', dept: '呼吸内科', doctor: '陈晓红', date: '2026-06-29', timeSlot: '08:00-12:00', maxCount: 15, booked: 6,  status: 'active' },
  { id: 'sch-004', dept: '神经内科', doctor: '李慧文', date: '2026-06-29', timeSlot: '13:00-17:00', maxCount: 15, booked: 9,  status: 'active' },
  { id: 'sch-005', dept: '消化内科', doctor: '刘志强', date: '2026-06-29', timeSlot: '13:00-17:00', maxCount: 12, booked: 4,  status: 'active' },

  // ─── 周二 06-30 ───
  { id: 'sch-006', dept: '神经内科', doctor: '张明远', date: '2026-06-30', timeSlot: '08:00-12:00', maxCount: 20, booked: 14, status: 'active' },
  { id: 'sch-007', dept: '心血管内科', doctor: '王建国', date: '2026-06-30', timeSlot: '08:00-12:00', maxCount: 20, booked: 20, status: 'active' },
  { id: 'sch-008', dept: '内分泌科', doctor: '赵丽华', date: '2026-06-30', timeSlot: '08:00-12:00', maxCount: 15, booked: 5,  status: 'active' },
  { id: 'sch-009', dept: '消化内科', doctor: '刘志强', date: '2026-06-30', timeSlot: '08:00-12:00', maxCount: 12, booked: 7,  status: 'active' },
  { id: 'sch-010', dept: '心血管内科', doctor: '吴芳', date: '2026-06-30', timeSlot: '13:00-17:00', maxCount: 12, booked: 3,  status: 'active' },
  { id: 'sch-011', dept: '内分泌科', doctor: '赵丽华', date: '2026-06-30', timeSlot: '13:00-17:00', maxCount: 15, booked: 11, status: 'active' },

  // ─── 周三 07-01 ───
  { id: 'sch-012', dept: '心血管内科', doctor: '王建国', date: '2026-07-01', timeSlot: '08:00-12:00', maxCount: 20, booked: 16, status: 'active' },
  { id: 'sch-013', dept: '内分泌科', doctor: '赵丽华', date: '2026-07-01', timeSlot: '08:00-12:00', maxCount: 15, booked: 6,  status: 'active' },
  { id: 'sch-014', dept: '呼吸内科', doctor: '陈晓红', date: '2026-07-01', timeSlot: '13:00-17:00', maxCount: 15, booked: 10, status: 'active' },

  // ─── 周四 07-02 (今天) ───
  { id: 'sch-015', dept: '心血管内科', doctor: '王建国', date: '2026-07-02', timeSlot: '08:00-12:00', maxCount: 20, booked: 12, status: 'active' },
  { id: 'sch-016', dept: '消化内科', doctor: '刘志强', date: '2026-07-02', timeSlot: '08:00-12:00', maxCount: 12, booked: 5,  status: 'active' },
  { id: 'sch-017', dept: '神经内科', doctor: '张明远', date: '2026-07-02', timeSlot: '13:00-17:00', maxCount: 20, booked: 9,  status: 'active' },
  { id: 'sch-018', dept: '心血管内科', doctor: '吴芳', date: '2026-07-02', timeSlot: '13:00-17:00', maxCount: 12, booked: 6,  status: 'active' },

  // ─── 周五 07-03 ───
  { id: 'sch-019', dept: '神经内科', doctor: '张明远', date: '2026-07-03', timeSlot: '08:00-12:00', maxCount: 20, booked: 17, status: 'active' },
  { id: 'sch-020', dept: '心血管内科', doctor: '王建国', date: '2026-07-03', timeSlot: '08:00-12:00', maxCount: 20, booked: 14, status: 'active' },
  { id: 'sch-021', dept: '呼吸内科', doctor: '陈晓红', date: '2026-07-03', timeSlot: '08:00-12:00', maxCount: 15, booked: 8,  status: 'active' },
  { id: 'sch-022', dept: '神经内科', doctor: '李慧文', date: '2026-07-03', timeSlot: '13:00-17:00', maxCount: 15, booked: 7,  status: 'active' },
  { id: 'sch-023', dept: '内分泌科', doctor: '赵丽华', date: '2026-07-03', timeSlot: '13:00-17:00', maxCount: 15, booked: 11, status: 'active' },

  // ─── 周六 07-04 ───
  { id: 'sch-024', dept: '神经内科', doctor: '李慧文', date: '2026-07-04', timeSlot: '08:00-12:00', maxCount: 15, booked: 9,  status: 'active' },
  { id: 'sch-025', dept: '神经内科', doctor: '孙明', date: '2026-07-04', timeSlot: '08:00-12:00', maxCount: 10, booked: 0,  status: 'inactive' },

  // ─── 周日 07-05 ───
  { id: 'sch-026', dept: '呼吸内科', doctor: '陈晓红', date: '2026-07-05', timeSlot: '08:00-12:00', maxCount: 10, booked: 4,  status: 'active' },
]

