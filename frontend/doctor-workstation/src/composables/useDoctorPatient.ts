import {
  fetchDoctorPatientQueue, fetchDoctorPatientDetail,
  fetchDoctorPatientHistory,
  saveCurrentPatientContext, getCurrentPatientContext, clearCurrentPatientContext,
  completeDoctorVisit,
} from '@/api/client'

export function useDoctorPatient() {
  return {
    fetchDoctorPatientQueue, fetchDoctorPatientHistory, fetchDoctorPatientDetail,
    saveCurrentPatientContext, getCurrentPatientContext, clearCurrentPatientContext,
    completeDoctorVisit,
  }
}
