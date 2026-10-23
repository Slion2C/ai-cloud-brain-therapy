export type ExamType = 'CT' | 'ECG' | 'US' | 'MRI' | 'XRAY' | 'OTHER'

export const EXAM_TYPE_OPTIONS: Array<{ value: ExamType; label: string }> = [
  { value: 'CT', label: 'CT / 计算机断层' },
  { value: 'ECG', label: 'ECG / 心电图' },
  { value: 'US', label: 'US / 超声' },
  { value: 'MRI', label: 'MRI / 磁共振' },
  { value: 'XRAY', label: 'X 光 / 摄片' },
  { value: 'OTHER', label: '其他' },
]

export function inferExamType(itemName?: string | null, category?: string | null): ExamType {
  const source = `${itemName || ''} ${category || ''}`.toUpperCase()
  if (source.includes('CT')) return 'CT'
  if (source.includes('ECG') || source.includes('心电')) return 'ECG'
  if (source.includes('MRI') || source.includes('磁共振')) return 'MRI'
  if (source.includes('超声') || source.includes('B超') || /\bUS\b/.test(source)) return 'US'
  if (source.includes('X光') || source.includes('X 光') || source.includes('XRAY') || source.includes('X-RAY') || source.includes('摄片')) return 'XRAY'
  return 'OTHER'
}

export function examTypeLabel(t?: string | null): string {
  const opt = EXAM_TYPE_OPTIONS.find(o => o.value === t)
  return opt ? opt.label : (t || '其他')
}
