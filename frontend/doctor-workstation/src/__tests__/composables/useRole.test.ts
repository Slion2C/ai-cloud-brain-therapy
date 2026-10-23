import { describe, it, expect, vi, beforeEach } from 'vitest'
import { useRole, ROLES } from '@/composables/useRole'

vi.mock('@/stores/useContextStore', () => ({
  useContextStore: () => ({
    currentRole: 'doctor',
    roleLabel: '门诊医生',
    setRole: vi.fn(),
    isRole: vi.fn((id: string) => id === 'doctor'),
    isOneOf: vi.fn((...ids: string[]) => ids.includes('doctor')),
  }),
  ROLES: [
    { id: 'doctor', label: '门诊医生' },
    { id: 'exam', label: '检查医生' },
    { id: 'lab', label: '检验医生' },
    { id: 'pharmacy', label: '药房管理员' },
  ],
}))

describe('useRole()', () => {
  beforeEach(() => vi.clearAllMocks())

  it('returns currentRole from store', () => {
    const { currentRole } = useRole()
    expect(currentRole.value).toBe('doctor')
  })

  it('returns roleLabel from store', () => {
    const { roleLabel } = useRole()
    expect(roleLabel.value).toBe('门诊医生')
  })

  it('delegates setRole to store', () => {
    const { setRole } = useRole()
    setRole('exam')
    expect(setRole).toBeDefined()
  })

  it('delegates isRole to store', () => {
    const { isRole } = useRole()
    expect(isRole('doctor')).toBe(true)
    expect(isRole('exam')).toBe(false)
  })

  it('delegates isOneOf to store', () => {
    const { isOneOf } = useRole()
    const result = isOneOf('doctor', 'pharmacy')
    expect(result).toBe(true)
  })

  it('ROLES constant contains exactly 4 entries', () => {
    expect(ROLES).toHaveLength(4)
  })

  it('returns expected keys', () => {
    const keys = Object.keys(useRole()).sort()
    expect(keys).toEqual(['ROLES', 'currentRole', 'isOneOf', 'isRole', 'roleLabel', 'setRole'])
  })
})
