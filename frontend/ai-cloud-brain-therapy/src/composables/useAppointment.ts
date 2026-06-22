import { ref } from 'vue'
import type { DoctorSelection, DeptCategory, DoctorCard } from '@/types'
import { getJson } from '@/api/client'

export function useAppointment() {
  const deptCategories = ref<DeptCategory[]>([])
  const mockDoctorList = ref<DoctorCard[]>([])
  const loading = ref(false)
  const currentStep = ref(1)
  const selectedDept = ref<string | null>(null)
  const selectedDoctor = ref<DoctorSelection | null>(null)
  const selectedDate = ref<string | null>(null)
  const selectedTime = ref<string | null>(null)
  const currentWeekOffset = ref(0)
  const paymentMethod = ref('医保支付')
  const symptomDesc = ref('')

  async function init() {
    loading.value = true
    try {
      const [depts, doctors] = await Promise.all([
        getJson('/api/departments/categories'),
        getJson('/api/doctors'),
      ])
      deptCategories.value = depts || []
      mockDoctorList.value = doctors || []
    } catch {
      // 静默失败，不影响后续操作
    } finally {
      loading.value = false
    }
  }

  function goToStep(n: number) {
    currentStep.value = n
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }

  function selectDept(name: string) { selectedDept.value = name }
  function selectDoctor(name: string, time: string) {
    selectedDoctor.value = { name, time }
    selectedTime.value = time
  }
  function selectDate(dateStr: string) { selectedDate.value = dateStr }

  function getWeekDates(offset: number): Date[] {
    const now = new Date()
    const day = now.getDay() || 7
    const monday = new Date(now)
    monday.setDate(now.getDate() - (day - 1) + offset * 7)
    const dates: Date[] = []
    for (let i = 0; i < 7; i++) {
      const d = new Date(monday)
      d.setDate(monday.getDate() + i)
      dates.push(d)
    }
    return dates
  }

  function formatDateISO(d: Date): string {
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
  }

  function isToday(d: Date): boolean {
    const t = new Date()
    return d.getDate() === t.getDate() && d.getMonth() === t.getMonth() && d.getFullYear() === t.getFullYear()
  }

  function isPast(d: Date): boolean {
    const t = new Date()
    t.setHours(0, 0, 0, 0)
    return d < t
  }

  function changeWeek(delta: number) {
    currentWeekOffset.value += delta
    selectedDate.value = null
    selectedDoctor.value = null
    selectedTime.value = null
  }

  return {
    deptCategories, mockDoctorList, loading,
    currentStep, selectedDept, selectedDoctor, selectedDate, selectedTime,
    currentWeekOffset, paymentMethod, symptomDesc,
    goToStep, selectDept, selectDoctor, selectDate,
    getWeekDates, formatDateISO, isToday, isPast, changeWeek, init,
  }
}
