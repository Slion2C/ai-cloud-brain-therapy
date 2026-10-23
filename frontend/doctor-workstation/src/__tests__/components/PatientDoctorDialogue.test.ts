import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import PatientDoctorDialogue from '@/components/training/PatientDoctorDialogue.vue'

describe('PatientDoctorDialogue', () => {
  it('renders an authorized case as a transcript instead of a question list', () => {
    const wrapper = mount(PatientDoctorDialogue, {
      props: {
        record: {
          age: 52, gender: '女', allergyHistory: '无', chiefComplaint: '反复胸闷两周',
          presentIllness: '活动后明显，休息可缓解。', pastHistory: '高血压史。', physicalExam: '心率 88 次/分，律齐。',
        },
      },
    })

    expect(wrapper.get('[aria-label="医患对话"]').text()).toContain('反复胸闷两周')
    expect(wrapper.text()).toContain('真实病例挑战')
    expect(wrapper.text()).toContain('已脱敏 · 内部教学')
    expect(wrapper.findAll('.line.patient')).toHaveLength(3)
    expect(wrapper.findAll('.line.doctor')).toHaveLength(1)
  })

  it('keeps the teacher conversation order when a real case contains scripted turns', () => {
    const wrapper = mount(PatientDoctorDialogue, {
      props: {
        record: { age: 46, gender: '男', allergyHistory: null, chiefComplaint: '咳嗽', presentIllness: null, pastHistory: null, physicalExam: null },
        questions: [
          { id: 'q1', category: '问诊', prompt: '痰是什么颜色？', answer: '黄痰。' },
          { id: 'q2', category: '查体', prompt: '听诊肺部', answer: '右下肺湿啰音。' },
        ],
      },
    })

    const lines = wrapper.findAll('.line').map(line => line.text())
    expect(lines).toEqual(expect.arrayContaining(['医医生痰是什么颜色？', '患患者黄痰。', '医医生听诊肺部', '患患者右下肺湿啰音。']))
  })
})
