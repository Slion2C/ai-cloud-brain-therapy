import { describe, it, expect } from 'vitest'
import { groupSchedules } from '@/utils/booking'
import type { Schedule } from '@/types'

describe('booking schedule selection', () => {
  const schedule = (scheduleId: number, doctorId: number, slotId: number, left = 2, enabled = true) => ({
    scheduleId, doctorId, doctorName:`doctor-${doctorId}`, status:'OPEN',
    slots:[{slotId, timeSlot:'14:00-14:30', enabled, leftVisitCount:left}],
  } as Schedule)
  it('keeps each slot attached to its own schedule when a doctor works two shifts', () => {
    const doctors = groupSchedules([schedule(10,1,100), schedule(20,1,200)])
    expect(doctors).toHaveLength(1)
    expect(doctors[0]!.slots.map(slot => [slot.slotId, slot.scheduleId])).toEqual([[100,10],[200,20]])
  })
  it('excludes full, disabled and closed slots and prioritizes the recommendation', () => {
    const closed = {...schedule(4,4,4), status:'CLOSED'}
    const doctors = groupSchedules([schedule(1,1,1), schedule(2,2,2), schedule(3,3,3,0), closed, schedule(5,5,5,2,false)], 'doctor-2')
    expect(doctors.map(doctor => doctor.doctorId)).toEqual([2,1])
  })
})
