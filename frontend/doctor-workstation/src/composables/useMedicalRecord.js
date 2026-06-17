import { ref } from 'vue'
import { mockPatients, mockMedicalRecords } from '@/data/mockData'

/**
 * 模块级共享状态。
 * 同一进程多次调用 useMedicalRecord() 都引用同一份 records。
 */
const records = ref([...mockMedicalRecords])

/**
 * 病历 CRUD composable
 * @returns {{
 *   records: import('vue').Ref<Array>,
 *   create: (payload: object) => object,
 *   getByPatient: (patientId: number) => Array,
 *   getById: (id: string) => object | undefined,
 * }}
 */
export function useMedicalRecord() {
  function create(payload) {
    const patient = mockPatients.find(p => p.id === Number(payload.patientId))
    const record = {
      id: 'rec-' + Date.now(),
      patientId: Number(payload.patientId),
      patientName: patient?.name || '未知患者',
      queNo: patient?.queNo || '',
      doctorId: 1,
      doctorName: '张明远',
      createdAt: new Date().toISOString(),
      status: 'confirmed',
      fields: {
        chiefComplaint: payload.fields.chiefComplaint || '',
        presentHistory: payload.fields.presentHistory || '',
        pastHistory: payload.fields.pastHistory || '',
        physicalExam: payload.fields.physicalExam || '',
        diagnosis: payload.fields.diagnosis || '',
      },
    }
    records.value.unshift(record)
    return record
  }

  function getByPatient(patientId) {
    return records.value
      .filter(r => r.patientId === Number(patientId))
      .sort((a, b) => b.createdAt.localeCompare(a.createdAt))
  }

  function getById(id) {
    return records.value.find(r => r.id === id)
  }

  return { records, create, getByPatient, getById }
}
