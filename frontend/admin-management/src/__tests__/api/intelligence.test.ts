import { beforeEach, describe, expect, it, vi } from 'vitest'
vi.mock('@/api/client',()=>({apiRequest:vi.fn()}))
import { apiRequest } from '@/api/client'
import { getReport, explain, requestData, formatMetric } from '@/api/intelligence'
describe('management intelligence API',()=>{
  beforeEach(()=>vi.clearAllMocks())
  it('rejects network and expired-session responses instead of presenting zero metrics',async()=>{
    vi.mocked(apiRequest).mockResolvedValueOnce({code:0,message:'网络异常'})
    await expect(requestData('GET','/test')).rejects.toThrow('网络异常')
    vi.mocked(apiRequest).mockResolvedValueOnce({code:401,message:'登录已过期'})
    await expect(requestData('GET','/test')).rejects.toThrow('登录已过期')
    vi.mocked(apiRequest).mockResolvedValueOnce({code:200})
    await expect(requestData('GET','/test')).rejects.toThrow('服务未返回有效数据')
  })
  it('passes selected dates and department to the report backend',async()=>{
    vi.mocked(apiRequest).mockResolvedValue({code:200,data:{}})
    const scope={scene:'VISITS' as const,startDate:'2026-09-01',endDate:'2026-09-22',departmentId:12}
    await getReport(scope)
    expect(apiRequest).toHaveBeenCalledWith('POST','/api/admin/intelligence/report',scope,30000)
    await explain(scope,'请说明数据依据')
    expect(apiRequest).toHaveBeenLastCalledWith('POST','/api/admin/intelligence/explain',{scope,question:'请说明数据依据'},120000)
  })
  it('shows actual zero and missing values differently',()=>{expect(formatMetric(0,'%')).toBe('0%');expect(formatMetric(null,'%')).toBe('—');expect(formatMetric(undefined)).toBe('—');expect(formatMetric(98.25,'%')).toBe('98.3%')})
})
