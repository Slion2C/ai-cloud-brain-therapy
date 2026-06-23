import { ref } from 'vue'
import type { MedicalRecord } from '@/types'
import { fetchDoctorMedicalRecords, fetchDoctorMedicalRecordDetail } from '@/api/client'

/**
 * 模块级共享状态
 */
const records = ref<MedicalRecord[]>([])

/**
 * 病历查询 composable（基于 API）
 */
export function useMedicalRecord() {
  async function getByPatient(patientId: number): Promise<MedicalRecord[]> {
    try {
      // 尝试从 API 获取
      const apiRecords = await fetchDoctorMedicalRecords(patientId)
      if (apiRecords && apiRecords.length > 0) {
        // 转换为兼容的 MedicalRecord 格式
        records.value = apiRecords.map((r: any) => ({
          id: 'rec-' + r.recordId,
          patientId,
          patientName: '',
          queNo: '',
          doctorId: 0,
          doctorName: r.doctorName || '',
          createdAt: r.visitTime || '',
          status: 'confirmed',
          fields: {
            chiefComplaint: r.chiefComplaint || '',
            presentHistory: '',
            pastHistory: '',
            physicalExam: '',
            diagnosis: r.diagnosis || '',
          },
        }))
        return records.value
      }
    } catch {
      // API 失败时返回已有缓存
    }
    return records.value.filter(r => r.patientId === patientId)
      .sort((a, b) => b.createdAt.localeCompare(a.createdAt))
  }

  function getById(id: string): MedicalRecord | undefined {
    return records.value.find(r => r.id === id)
  }

  return { records, getByPatient, getById }
}
