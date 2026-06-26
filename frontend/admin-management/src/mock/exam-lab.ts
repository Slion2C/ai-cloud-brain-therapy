// ─── 检查项目数据 ───
export const mockExamItems = [
  { id: 1, name: '胸部 CT 平扫', departmentId: 'dept-006', departmentName: '影像科', category: 'CT', duration: 15, price: 280, status: 'active', createdAt: '2026-01-10' },
  { id: 2, name: '头颅 MRI 平扫', departmentId: 'dept-006', departmentName: '影像科', category: 'MRI', duration: 30, price: 560, status: 'active', createdAt: '2026-01-10' },
  { id: 3, name: '腹部超声', departmentId: 'dept-006', departmentName: '影像科', category: '超声', duration: 20, price: 180, status: 'active', createdAt: '2026-01-15' },
  { id: 4, name: '心脏彩超', departmentId: 'dept-006', departmentName: '影像科', category: '超声', duration: 30, price: 320, status: 'active', createdAt: '2026-02-01' },
  { id: 5, name: '颈椎 X 线正侧位', departmentId: 'dept-006', departmentName: '影像科', category: 'X 线', duration: 10, price: 120, status: 'inactive', createdAt: '2026-02-20' },
  { id: 6, name: '冠脉 CTA', departmentId: 'dept-006', departmentName: '影像科', category: 'CT', duration: 40, price: 980, status: 'active', createdAt: '2026-03-01' },
]

// ─── 检验项目数据 ───
export const mockLabItems = [
  { id: 1, name: '血常规', departmentId: 'dept-007', departmentName: '检验科', category: '血液学', sampleType: '全血', turnaroundTime: 60, price: 25, status: 'active', createdAt: '2026-01-10' },
  { id: 2, name: '肝功能全套', departmentId: 'dept-007', departmentName: '检验科', category: '生化', sampleType: '血清', turnaroundTime: 120, price: 120, status: 'active', createdAt: '2026-01-10' },
  { id: 3, name: '肾功能三项', departmentId: 'dept-007', departmentName: '检验科', category: '生化', sampleType: '血清', turnaroundTime: 120, price: 60, status: 'active', createdAt: '2026-01-15' },
  { id: 4, name: '甲状腺功能五项', departmentId: 'dept-007', departmentName: '检验科', category: '免疫', sampleType: '血清', turnaroundTime: 240, price: 200, status: 'active', createdAt: '2026-02-01' },
  { id: 5, name: '尿常规', departmentId: 'dept-007', departmentName: '检验科', category: '尿液学', sampleType: '尿液', turnaroundTime: 60, price: 15, status: 'active', createdAt: '2026-02-01' },
  { id: 6, name: '凝血四项', departmentId: 'dept-007', departmentName: '检验科', category: '血液学', sampleType: '血浆', turnaroundTime: 90, price: 80, status: 'inactive', createdAt: '2026-03-01' },
]

