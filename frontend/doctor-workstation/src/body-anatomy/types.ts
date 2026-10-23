export type MarkerStatus = 'DOCTOR_DRAFT' | 'PATIENT_PENDING' | 'CONFIRMED' | 'RETURNED'
export interface AnatomyPart {
  id: string; label: string; node: string; organ: boolean; markerX: number; markerY: number
  allowedSides: string[]; allowedSurfaces: string[]; allowedLayers: string[]
}
export interface BodyMarker {
  id: number; registrationId: number; source: 'DOCTOR' | 'PATIENT'; markerType: 'LESION' | 'SYMPTOM'
  status: MarkerStatus; anatomyId: string; anatomyLabel: string; side: string; surface: string; layer: string
  description: string; severity?: string; onset?: string; doctorNote?: string | null; returnReason?: string | null
  modelVersion: string; createdAt: string; updatedAt: string; reviewedAt?: string | null
}
export interface BodyMarkerInput {
  markerType: 'LESION' | 'SYMPTOM'; anatomyId: string; anatomyLabel: string; side: string; surface: string; layer: string
  description: string; severity?: string; onset?: string; doctorNote?: string; modelVersion: string
}
export interface MarkerAudit { id: number; action: string; actorType: string; actorId: number; snapshotJson: string; createdAt: string }
