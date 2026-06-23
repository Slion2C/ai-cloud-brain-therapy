import {
  saveConsultation, generateMedicalRecord, saveMedicalRecord,
  fetchDoctorMedicalRecords, fetchDoctorMedicalRecordDetail,
  fetchDoctorWorkbench, fetchDoctorTodayStatistics,
} from '@/api/client'

export function useDoctorConsultation() {
  return {
    saveConsultation, generateMedicalRecord, saveMedicalRecord,
    fetchDoctorMedicalRecords, fetchDoctorMedicalRecordDetail,
    fetchDoctorWorkbench, fetchDoctorTodayStatistics,
  }
}
