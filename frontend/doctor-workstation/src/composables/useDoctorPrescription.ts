import { checkPrescription, createPrescription, fetchDoctorPrescriptionDetail } from '@/api/client'

export function useDoctorPrescription() {
  return { checkPrescription, createPrescription, fetchDoctorPrescriptionDetail }
}
