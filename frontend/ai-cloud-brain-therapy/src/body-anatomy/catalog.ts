// The server catalog is the sole source of anatomy IDs, node names and allowed locations.
export type { AnatomyPart } from './types'
import type { BodyMarker } from './types'
export const locationLabels: Record<string, string> = {
  LEFT: '左侧', RIGHT: '右侧', MIDLINE: '正中', BILATERAL: '双侧', NONE: '不适用',
  FRONT: '前侧', BACK: '后侧', INTERNAL: '内部', SUPERFICIAL: '浅表', DEEP: '深部',
  MILD: '轻度', MODERATE: '中度', SEVERE: '重度',
  DOCTOR_DRAFT: '医生草稿 · 尚未发布', PATIENT_PENDING: '待医生确认', CONFIRMED: '医生已确认', RETURNED: '已退回，待补充',
}
export function markerColor(marker: Pick<BodyMarker, 'status' | 'markerType'>): string {
  if (marker.status === 'PATIENT_PENDING' || marker.status === 'DOCTOR_DRAFT') return '#e58a14'
  return marker.markerType === 'LESION' ? '#d93025' : '#2574d9'
}
