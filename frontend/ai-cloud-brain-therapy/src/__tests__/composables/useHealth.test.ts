import { describe, it, expect, vi, beforeEach } from 'vitest'

vi.mock('@/api/client', () => ({
  getJson: vi.fn(),
  postJson: vi.fn(),
}))

import { useHealth } from '@/composables/useHealth'
import * as client from '@/api/client'

describe('useHealth()', () => {
  beforeEach(() => vi.clearAllMocks())

  it('getLatestAdvice calls getJson', async () => {
    vi.mocked(client.getJson).mockResolvedValue({ dietAdvice: '清淡饮食' })
    const result = await useHealth().getLatestAdvice()
    expect(client.getJson).toHaveBeenCalledWith('/api/health-advice/latest')
    expect(result?.dietAdvice).toBe('清淡饮食')
  })

  it('generateAdvice calls postJson with focus', async () => {
    vi.mocked(client.postJson).mockResolvedValue({ exerciseAdvice: '散步' })
    const result = await useHealth().generateAdvice('运动')
    expect(client.postJson).toHaveBeenCalledWith('/api/ai/health-advice/generate', { focus: '运动' })
    expect(result?.exerciseAdvice).toBe('散步')
  })

  it('generateAdvice with empty focus sends empty string', async () => {
    vi.mocked(client.postJson).mockResolvedValue({})
    await useHealth().generateAdvice()
    expect(client.postJson).toHaveBeenCalledWith('/api/ai/health-advice/generate', { focus: '' })
  })

  it('getHealthTrend calls getJson', async () => {
    vi.mocked(client.getJson).mockResolvedValue([])
    const result = await useHealth().getHealthTrend()
    expect(client.getJson).toHaveBeenCalledWith('/api/patient/health-trend')
    expect(result).toEqual([])
  })

  it('getHealthTrend serializes date range filters', async () => {
    vi.mocked(client.getJson).mockResolvedValue([])
    await useHealth().getHealthTrend({ metric: 'heartRate', from: '2026-05-25', to: '2026-06-23' })
    expect(client.getJson).toHaveBeenCalledWith('/api/patient/health-trend?metric=heartRate&from=2026-05-25&to=2026-06-23')
  })

  it('renders array advice returned by the AI service as separate lines', async () => {
    vi.mocked(client.getJson).mockResolvedValue({ dietAdvice:['清淡饮食','规律进餐'], exerciseAdvice:['散步'], lifestyleAdvice:['规律作息'] })
    expect(await useHealth().getLatestAdvice()).toMatchObject({ dietAdvice:'清淡饮食\n规律进餐', exerciseAdvice:'散步', lifestyleAdvice:'规律作息' })
  })

  it('preserves missing advice as an empty state', async () => {
    vi.mocked(client.getJson).mockResolvedValue(null)
    expect(await useHealth().getLatestAdvice()).toBeNull()
  })

  it('getHomeSummary calls getJson', async () => {
    vi.mocked(client.getJson).mockResolvedValue({ patientName: '小明' })
    const result = await useHealth().getHomeSummary()
    expect(client.getJson).toHaveBeenCalledWith('/api/patient/home/summary')
    expect(result.patientName).toBe('小明')
  })

  it('exposes all 4 functions', () => {
    const keys = Object.keys(useHealth()).sort()
    expect(keys).toEqual(['generateAdvice', 'getHealthTrend', 'getHomeSummary', 'getLatestAdvice'])
  })
})
