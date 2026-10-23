import { checkPrescription, createPrescription, fetchDoctorPrescriptionDetail, generatePrescription } from '@/api/client'

export function useDoctorPrescription() {
  return { checkPrescription, createPrescription, fetchDoctorPrescriptionDetail, generatePrescription }
}
