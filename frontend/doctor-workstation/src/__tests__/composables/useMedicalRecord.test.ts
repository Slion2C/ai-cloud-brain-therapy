import { describe, it, expect, vi, beforeEach } from 'vitest'
import type { MedicalRecord } from '@/types'

vi.mock('@/api/client', () => ({
  fetchDoctorMedicalRecords: vi.fn(),
  fetchDoctorMedicalRecordDetail: vi.fn(),
}))

const mockRecordsModule = vi.hoisted(() => ({
  records: [] as MedicalRecord[],
}))

describe('useMedicalRecord()', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  // ── NORMAL ──

  it('create adds a record to the local cache and returns it', async () => {
    vi.resetModules()
    const { useMedicalRecord } = await import('@/composables/useMedicalRecord')
    const mr = useMedicalRecord()

    const result = mr.create({ patientId: 1, fields: { chiefComplaint: '头痛' } })
    expect(result.patientId).toBe(1)
    expect(result.fields.chiefComplaint).toBe('头痛')
    expect(result.status).toBe('confirmed')
    expect(mr.records.value).toHaveLength(1)
  })

  it('create fills default field values when fields are partial', async () => {
    vi.resetModules()
    const { useMedicalRecord } = await import('@/composables/useMedicalRecord')
    const mr = useMedicalRecord()

    const result = mr.create({ patientId: 2, fields: {} })
    expect(result.fields.chiefComplaint).toBe('')
    expect(result.fields.presentHistory).toBe('')
    expect(result.fields.pastHistory).toBe('')
    expect(result.fields.physicalExam).toBe('')
    expect(result.fields.diagnosis).toBe('')
  })

  it('getByPatient returns records sorted by createdAt descending', async () => {
    vi.resetModules()
    const { useMedicalRecord } = await import('@/composables/useMedicalRecord')
    const mr = useMedicalRecord()

    mr.create({ patientId: 1, fields: { diagnosis: 'A' } })
    // Wait a tick to ensure different timestamps
    await new Promise(r => setTimeout(r, 10))
    mr.create({ patientId: 1, fields: { diagnosis: 'B' } })

    const results = mr.getByPatient(1)
    expect(results).toHaveLength(2)
    // Most recent first
    expect(results[0].fields.diagnosis).toBe('B')
  })

  it('getByPatient returns empty array for patient with no records', async () => {
    vi.resetModules()
    const { useMedicalRecord } = await import('@/composables/useMedicalRecord')
    const mr = useMedicalRecord()

    const results = mr.getByPatient(999)
    expect(results).toEqual([])
  })

  it('getById returns the matching record', async () => {
    vi.resetModules()
    const { useMedicalRecord } = await import('@/composables/useMedicalRecord')
    const mr = useMedicalRecord()

    const created = mr.create({ patientId: 1, fields: { diagnosis: '感冒' } })
    const found = mr.getById(created.id)
    expect(found).toBeDefined()
    expect(found!.id).toBe(created.id)
  })

  it('getById returns undefined for non-existent id', async () => {
    vi.resetModules()
    const { useMedicalRecord } = await import('@/composables/useMedicalRecord')
    const mr = useMedicalRecord()

    expect(mr.getById('non-existent')).toBeUndefined()
  })

  it('syncFromApi fetches and merges records into cache', async () => {
    const { fetchDoctorMedicalRecords } = await import('@/api/client')
    vi.mocked(fetchDoctorMedicalRecords).mockResolvedValue([
      { recordId: 1, registrationId: 1, departmentName: '', chiefComplaint: '发烧', diagnosis: '感冒', doctorName: '王医生', visitTime: '2025-01-01T00:00:00Z' },
      { recordId: 2, registrationId: 1, departmentName: '', chiefComplaint: '咳嗽', diagnosis: '支气管炎', doctorName: '李医生', visitTime: '2025-01-02T00:00:00Z' },
    ])

    vi.resetModules()
    const { useMedicalRecord } = await import('@/composables/useMedicalRecord')
    const mr = useMedicalRecord()

    await mr.syncFromApi(1)
    expect(mr.records.value).toHaveLength(2)
    expect(mr.records.value[0].id).toBe('rec-1')
    expect(mr.records.value[0].fields.chiefComplaint).toBe('发烧')
    expect(mr.records.value[1].fields.diagnosis).toBe('支气管炎')
  })

  it('syncFromApi merges without duplicating existing records', async () => {
    const { fetchDoctorMedicalRecords } = await import('@/api/client')
    vi.mocked(fetchDoctorMedicalRecords).mockResolvedValue([
      { recordId: 1, registrationId: 1, departmentName: '', chiefComplaint: '发烧', diagnosis: '感冒', doctorName: '王医生', visitTime: '2025-01-01T00:00:00Z' },
    ])

    vi.resetModules()
    const { useMedicalRecord } = await import('@/composables/useMedicalRecord')
    const mr = useMedicalRecord()

    // First sync adds the record
    await mr.syncFromApi(1)
    expect(mr.records.value).toHaveLength(1)

    // Second sync with same data should not duplicate
    await mr.syncFromApi(1)
    expect(mr.records.value).toHaveLength(1)
  })

  // ── BOUNDARY ──

  it('syncFromApi handles empty API response', async () => {
    const { fetchDoctorMedicalRecords } = await import('@/api/client')
    vi.mocked(fetchDoctorMedicalRecords).mockResolvedValue([])

    vi.resetModules()
    const { useMedicalRecord } = await import('@/composables/useMedicalRecord')
    const mr = useMedicalRecord()
    mr.create({ patientId: 5, fields: { diagnosis: 'existing' } })

    await mr.syncFromApi(5)
    // Existing local record preserved, nothing added
    expect(mr.records.value).toHaveLength(1)
  })

  it('syncFromApi handles records belonging to different patients', async () => {
    const { fetchDoctorMedicalRecords } = await import('@/api/client')
    vi.mocked(fetchDoctorMedicalRecords).mockResolvedValue([
      { recordId: 10, registrationId: 1, departmentName: '', chiefComplaint: '背痛', diagnosis: '肌肉拉伤', doctorName: '赵医生', visitTime: '2025-03-01T00:00:00Z' },
    ])

    vi.resetModules()
    const { useMedicalRecord } = await import('@/composables/useMedicalRecord')
    const mr = useMedicalRecord()

    mr.create({ patientId: 1, fields: { diagnosis: '本地' } })
    await mr.syncFromApi(2)

    expect(mr.records.value).toHaveLength(2)
    expect(mr.getByPatient(1)).toHaveLength(1)
    expect(mr.getByPatient(2)).toHaveLength(1)
  })

  it('getByPatient does not return records for other patients', async () => {
    vi.resetModules()
    const { useMedicalRecord } = await import('@/composables/useMedicalRecord')
    const mr = useMedicalRecord()

    mr.create({ patientId: 1, fields: { diagnosis: '仅患者1' } })
    expect(mr.getByPatient(2)).toHaveLength(0)
  })

  // ── EXCEPTION ──

  it('syncFromApi does not throw when API call fails (silent catch)', async () => {
    const { fetchDoctorMedicalRecords } = await import('@/api/client')
    vi.mocked(fetchDoctorMedicalRecords).mockRejectedValueOnce(new Error('Network error'))

    vi.resetModules()
    const { useMedicalRecord } = await import('@/composables/useMedicalRecord')
    const mr = useMedicalRecord()

    // Should not throw; error is caught internally
    await expect(mr.syncFromApi(1)).resolves.toBeUndefined()
    expect(mr.records.value).toHaveLength(0)
  })

  it('syncFromApi preserves existing cache on API failure', async () => {
    const { fetchDoctorMedicalRecords } = await import('@/api/client')
    vi.mocked(fetchDoctorMedicalRecords).mockResolvedValue([
      { recordId: 1, registrationId: 1, departmentName: '', chiefComplaint: 'A', diagnosis: 'B', doctorName: 'D', visitTime: '2025-01-01T00:00:00Z' },
    ])

    vi.resetModules()
    const { useMedicalRecord } = await import('@/composables/useMedicalRecord')
    const mr = useMedicalRecord()

    await mr.syncFromApi(1)
    expect(mr.records.value).toHaveLength(1)

    // Second call fails
    vi.mocked(fetchDoctorMedicalRecords).mockRejectedValueOnce(new Error('Timeout'))
    await mr.syncFromApi(1)
    // Existing records preserved
    expect(mr.records.value).toHaveLength(1)
  })

  // ── STRUCTURE ──

  it('returns all 5 expected keys', async () => {
    vi.resetModules()
    const { useMedicalRecord } = await import('@/composables/useMedicalRecord')
    const keys = Object.keys(useMedicalRecord()).sort()
    expect(keys).toEqual(['create', 'getById', 'getByPatient', 'records', 'syncFromApi'])
  })
})
