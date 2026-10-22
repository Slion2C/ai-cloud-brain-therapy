import { describe, expect, it } from 'vitest'
import { buildStudentRegisterLink } from '@/config'

describe('student registration share links', () => {
  it('resolves the production doctor path to a full URL that students can open', () => {
    expect(buildStudentRegisterLink('DEMO1-TRAIN', '/doctor/', 'https://demo.example'))
      .toBe('https://demo.example/doctor/student-register/DEMO1-TRAIN?invite=DEMO1-TRAIN')
  })

  it('supports a separately configured doctor application and encodes the invitation', () => {
    const link = buildStudentRegisterLink('AB&C=DE', 'https://doctor.example/doctor///', 'https://admin.example')
    const url = new URL(link)
    expect(url.origin).toBe('https://doctor.example')
    expect(decodeURIComponent(url.pathname)).toBe('/doctor/student-register/AB&C=DE')
    expect(url.searchParams.get('invite')).toBe('AB&C=DE')
    expect(url.searchParams.size).toBe(1)
  })
})
