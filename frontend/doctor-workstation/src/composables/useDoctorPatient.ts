import {
  fetchDoctorPatientQueue, fetchDoctorPatientDetail,
  saveCurrentPatientContext, getCurrentPatientContext, clearCurrentPatientContext,
  completeDoctorVisit,
} from '@/api/client'

export function useDoctorPatient() {
  return {
    fetchDoctorPatientQueue, fetchDoctorPatientDetail,
    saveCurrentPatientContext, getCurrentPatientContext, clearCurrentPatientContext,
    completeDoctorVisit,
  }
}
