import {
  saveConsultation, generateMedicalRecord, saveMedicalRecord,
  attributeSegments,
  fetchDoctorMedicalRecords, fetchDoctorMedicalRecordDetail,
  fetchDoctorWorkbench, fetchDoctorTodayStatistics,
} from '@/api/client'

export function useDoctorConsultation() {
  return {
    saveConsultation, generateMedicalRecord, saveMedicalRecord,
    attributeSegments,
    fetchDoctorMedicalRecords, fetchDoctorMedicalRecordDetail,
    fetchDoctorWorkbench, fetchDoctorTodayStatistics,
  }
}
