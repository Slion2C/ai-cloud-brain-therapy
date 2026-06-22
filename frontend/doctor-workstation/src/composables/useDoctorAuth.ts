import { doctorLogin, saveDoctorSession, clearDoctorSession, getDoctorToken } from '@/api/client'
import { setRole } from './useRole'

export function useDoctorAuth() {
  return { doctorLogin, saveDoctorSession, clearDoctorSession, getDoctorToken, setRole }
}
