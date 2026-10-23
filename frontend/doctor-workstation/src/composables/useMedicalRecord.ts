import { ref } from 'vue'
import type { MedicalRecord } from '@/types'
import { fetchDoctorMedicalRecords, fetchDoctorMedicalRecordDetail } from '@/api/client'

/**
 * 模块级共享状态
 */
const records = ref<MedicalRecord[]>([])

/**
 * 病历查询 composable（基于 API + 本地缓存）
 */
export function useMedicalRecord() {
  /**
   * 从远端同步病历数据到本地缓存
   */
  async function syncFromApi(patientId: number): Promise<void> {
    try {
      const apiRecords = await fetchDoctorMedicalRecords(patientId)
      if (apiRecords && apiRecords.length > 0) {
        const mapped = apiRecords.map((r: any) => ({
          id: 'rec-' + r.recordId,
          patientId,
          registrationId: r.registrationId,
          patientName: '',
          queNo: '',
          doctorId: 0,
          doctorName: r.doctorName || '',
          createdAt: r.visitTime || '',
          status: 'confirmed' as const,
          fields: {
            chiefComplaint: r.chiefComplaint || '',
            presentHistory: '',
            pastHistory: '',
            physicalExam: '',
            diagnosis: r.diagnosis || '',
          },
        }))
        // 合并到缓存（去重）
        const existingIds = new Set(records.value.map(r => r.id))
        mapped.forEach(r => {
          if (!existingIds.has(r.id)) {
            records.value.push(r)
            existingIds.add(r.id)
          }
        })
      }
    } catch {
      // API 失败时静默使用已有缓存
    }
  }

  /**
   * 从本地缓存按患者查询（同步，可安全用于 computed）
   */
  function getByPatient(patientId: number): MedicalRecord[] {
    return records.value
      .filter(r => r.patientId === patientId)
      .sort((a, b) => b.createdAt.localeCompare(a.createdAt))
  }

    /**
   * 创建一条本地病历记录（用于工作台草稿保存）
   */
  function create(payload: { patientId: number; registrationId?: number; fields: Partial<MedicalRecord['fields']> }): MedicalRecord {
    const record: MedicalRecord = {
      id: 'rec-' + Date.now(),
      patientId: Number(payload.patientId),
      registrationId: payload.registrationId,
      patientName: '',
      queNo: '',
      doctorId: 0,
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

  function getById(id: string): MedicalRecord | undefined {
    return records.value.find(r => r.id === id)
  }

  return { records, getByPatient, getById, create, syncFromApi }
}
