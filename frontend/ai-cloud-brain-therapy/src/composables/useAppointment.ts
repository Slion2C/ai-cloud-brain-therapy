import { ref } from 'vue'
import type { DeptCategory, DoctorSelection } from '@/types'

export const deptCategories: DeptCategory[] = [
  { name: '内科系统', depts: [
    { name: '呼吸内科', sub: '呼吸道感染、哮喘、慢阻肺', count: 8 },
    { name: '消化内科', sub: '胃肠疾病、肝胆疾病', count: 6 },
    { name: '心血管内科', sub: '高血压、冠心病、心律不齐', count: 5 },
    { name: '神经内科', sub: '头痛、头晕、脑血管疾病', count: 4 },
    { name: '内分泌科', sub: '糖尿病、甲状腺、代谢疾病', count: 3 },
  ]},
  { name: '外科系统', depts: [
    { name: '普外科', sub: '阑尾炎、疝气、胆囊疾病', count: 4 },
    { name: '骨科', sub: '骨折、关节疼痛、腰椎间盘', count: 5 },
    { name: '泌尿外科', sub: '泌尿系统疾病、结石', count: 3 },
  ]},
  { name: '专科', depts: [
    { name: '儿科', sub: '儿童常见病、生长发育', count: 6 },
    { name: '妇科', sub: '妇科炎症、月经不调', count: 4 },
    { name: '眼科', sub: '近视、白内障、眼底疾病', count: 3 },
    { name: '耳鼻喉科', sub: '鼻炎、咽炎、听力障碍', count: 4 },
    { name: '皮肤科', sub: '皮炎、湿疹、痤疮', count: 3 },
    { name: '口腔科', sub: '龋齿、牙周炎、正畸', count: 4 },
  ]},
  { name: '其他', depts: [
    { name: '急诊科', sub: '急危重症、外伤', count: 10 },
    { name: '精神科', sub: '失眠、焦虑、抑郁', count: 2 },
  ]},
]

export const mockDoctorList = [
  { name: '李敏', title: '副主任医师', dept: '呼吸内科', tags: ['呼吸道感染', '慢性咳嗽'], rating: 4.8 },
  { name: '张明华', title: '主任医师', dept: '呼吸内科', tags: ['肺部疾病', '支气管镜'], rating: 4.9 },
  { name: '王丽', title: '主治医师', dept: '呼吸内科', tags: ['感冒发热', '咽炎'], rating: 4.6 },
  { name: '陈建国', title: '主任医师', dept: '消化内科', tags: ['胃肠镜', '肝胆疾病'], rating: 4.7 },
  { name: '刘芳', title: '副主任医师', dept: '消化内科', tags: ['胃炎', '肠易激'], rating: 4.5 },
  { name: '赵强', title: '主治医师', dept: '心血管内科', tags: ['高血压', '冠心病'], rating: 4.8 },
  { name: '孙静', title: '副主任医师', dept: '心血管内科', tags: ['心律不齐', '心衰'], rating: 4.6 },
  { name: '周伟', title: '主治医师', dept: '神经内科', tags: ['头痛', '失眠'], rating: 4.4 },
  { name: '吴晓', title: '主任医师', dept: '儿科', tags: ['儿童发热', '呼吸道'], rating: 4.9 },
  { name: '郑丽华', title: '副主任医师', dept: '妇科', tags: ['妇科炎症', '月经不调'], rating: 4.7 },
]

export function useAppointment() {
  const currentStep = ref(1)
  const selectedDept = ref<string | null>(null)
  const selectedDoctor = ref<DoctorSelection | null>(null)
  const selectedDate = ref<string | null>(null)
  const selectedTime = ref<string | null>(null)
  const currentWeekOffset = ref(0)
  const paymentMethod = ref('医保支付')
  const symptomDesc = ref('')

  function goToStep(n: number) {
    currentStep.value = n
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }

  function selectDept(name: string) {
    selectedDept.value = name
  }

  function selectDoctor(name: string, time: string) {
    selectedDoctor.value = { name, time }
    selectedTime.value = time
  }

  function selectDate(dateStr: string) {
    selectedDate.value = dateStr
  }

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
    currentStep, selectedDept, selectedDoctor, selectedDate, selectedTime,
    currentWeekOffset, paymentMethod, symptomDesc,
    goToStep, selectDept, selectDoctor, selectDate,
    getWeekDates, formatDateISO, isToday, isPast, changeWeek,
  }
}
