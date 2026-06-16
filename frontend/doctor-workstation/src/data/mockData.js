// 检查/检验项目模板
export const EXAM_CATEGORIES = {
  lab: [
    { id: 'cbc', name: '血常规', dept: '检验科' },
    { id: 'bmp', name: '生化全套', dept: '检验科' },
    { id: 'coag', name: '凝血功能', dept: '检验科' },
    { id: 'tnt', name: '肌钙蛋白', dept: '检验科' },
  ],
  imaging: [
    { id: 'ct-head', name: '头颅 CT', dept: '影像科' },
    { id: 'mri-brain', name: '头颅 MRI', dept: '影像科' },
    { id: 'cxr', name: '胸部 X 线', dept: '影像科' },
    { id: 'us-abd', name: '腹部超声', dept: '影像科' },
  ],
}

// Mock 检查/检验单数据
export const mockOrders = [
  {
    id: 'ord-001', patientId: 1, doctorId: 'doc1',
    type: 'lab', category: '血常规',
    status: 'completed', result: 'WBC 7.8×10⁹/L, RBC 4.5×10¹²/L, PLT 220×10⁹/L',
    resultFile: null, notes: '急诊',
    createdAt: '2026-06-16T09:30', completedAt: '2026-06-16T10:15',
  },
  {
    id: 'ord-002', patientId: 1, doctorId: 'doc1',
    type: 'imaging', category: '头颅 CT',
    status: 'pending', result: '', resultFile: null, notes: '',
    createdAt: '2026-06-16T09:35', completedAt: null,
  },
  {
    id: 'ord-003', patientId: 5, doctorId: 'doc1',
    type: 'lab', category: '凝血功能',
    status: 'pending', result: '', resultFile: null, notes: '',
    createdAt: '2026-06-16T08:00', completedAt: null,
  },
]

export function getOrdersByRole(role) {
  if (role === 'lab') return mockOrders.filter(o => o.type === 'lab' && o.status === 'pending')
  if (role === 'imaging') return mockOrders.filter(o => o.type === 'imaging' && o.status === 'pending')
  return mockOrders
}
