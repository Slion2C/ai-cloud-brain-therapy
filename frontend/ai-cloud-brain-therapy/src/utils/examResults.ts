/** Returns true when a patient exam should request the chest CT lesion view. */
export function isChestCtExam(item: { examItem?: string | null; examType?: string | null } | null | undefined): boolean {
  const examItem = String(item?.examItem || '').replace(/\s+/g, '')
  const examType = String(item?.examType || '').trim().toUpperCase()
  // The backend determines lesion-view support from the exam item. Real records
  // may expose the item's category as “CT平扫”, “影像检查”, or RADIOLOGY.
  // Keep an explicit lab exclusion while accepting those imaging variants.
  const isLab = ['检验', 'LAB', 'LABORATORY'].some((value) => examType.includes(value))
  const isImaging = !examType
    || ['RADIOLOGY', 'IMAGING', '影像', '影像检查'].some((value) => examType.includes(value))
    || examType.includes('CT')
  return /胸部CT/i.test(examItem) && !isLab && isImaging
}
