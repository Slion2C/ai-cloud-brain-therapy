import { ref } from 'vue'
import { mockPatients, mockMedicalRecords } from '@/data/mockData'

/**
 * 模块级共享状态。
 * 同一进程多次调用 useMedicalRecord() 都引用同一份 records。
 */
const records = ref([...mockMedicalRecords])

/**
 * 病历 CRUD composable
 *
 * MedicalRecord shape:
 * {
 *   id, patientId, patientName, queNo,
 *   doctorId, doctorName,
 *   createdAt, status, fields: { ... },
 *   history: [{ at, by, action, snapshot? }]   // 审计 trail
 * }
 *
 * @returns {{
 *   records: import('vue').Ref<Array>,
 *   create: (payload: object) => object,
 *   update: (id: string, patch: object, by?: object) => object | undefined,
 *   getByPatient: (patientId: number) => Array,
 *   getById: (id: string) => object | undefined,
 * }}
 */
export function useMedicalRecord() {
  function create(payload) {
    const patient = mockPatients.find(p => p.id === Number(payload.patientId))
    const now = new Date().toISOString()
    const record = {
      id: 'rec-' + Date.now(),
      patientId: Number(payload.patientId),
      patientName: patient?.name || '未知患者',
      queNo: patient?.queNo || '',
      doctorId: 1,
      doctorName: '张明远',
      createdAt: now,
      status: 'confirmed',
      fields: {
        chiefComplaint: payload.fields.chiefComplaint || '',
        presentHistory: payload.fields.presentHistory || '',
        pastHistory: payload.fields.pastHistory || '',
        physicalExam: payload.fields.physicalExam || '',
        diagnosis: payload.fields.diagnosis || '',
      },
      // 审计 trail 预留字段：每次创建/更新/确认/作废都追加一条
      history: [
        {
          at: now,
          by: { id: 1, name: '张明远' },
          action: 'created',
          source: payload.source || 'manual', // 'ai' | 'manual' | 'template'
        },
      ],
    }
    records.value.unshift(record)
    return record
  }

  function update(id, patch, by = { id: 1, name: '张明远' }) {
    const rec = records.value.find(r => r.id === id)
    if (!rec) return undefined
    const before = JSON.parse(JSON.stringify(rec.fields))
    Object.assign(rec.fields, patch)
    rec.history.push({
      at: new Date().toISOString(),
      by,
      action: 'updated',
      changes: Object.keys(patch),
      before,
      after: { ...rec.fields },
    })
    return rec
  }

  function getByPatient(patientId) {
    return records.value
      .filter(r => r.patientId === Number(patientId))
      .sort((a, b) => b.createdAt.localeCompare(a.createdAt))
  }

  function getById(id) {
    return records.value.find(r => r.id === id)
  }

  return { records, create, update, getByPatient, getById }
}
