import type { Schedule, Slot } from '@/types'
export type BookingSlot = Slot & { scheduleId: number }
export type BookingDoctor = Pick<Schedule, 'doctorId' | 'doctorName' | 'title' | 'specialty'> & { slots: BookingSlot[] }
export function groupSchedules(schedules: Schedule[], recommendedDoctor = ''): BookingDoctor[] {
  const doctors = new Map<number, BookingDoctor>()
  for (const schedule of schedules) {
    if (schedule.status !== 'OPEN') continue
    const slots = schedule.slots.filter(slot => slot.enabled && slot.leftVisitCount > 0).map(slot => ({ ...slot, scheduleId: schedule.scheduleId }))
    if (!slots.length) continue
    const doctor = doctors.get(schedule.doctorId) || { doctorId: schedule.doctorId, doctorName: schedule.doctorName, title: schedule.title, specialty: schedule.specialty, slots: [] }
    doctor.slots.push(...slots)
    doctors.set(doctor.doctorId, doctor)
  }
  return [...doctors.values()].sort((a,b) => Number(b.doctorName === recommendedDoctor) - Number(a.doctorName === recommendedDoctor))
}
export function dateAfter(days: number): string {
  const date = new Date(); date.setDate(date.getDate() + days)
  return `${date.getFullYear()}-${String(date.getMonth()+1).padStart(2,'0')}-${String(date.getDate()).padStart(2,'0')}`
}
