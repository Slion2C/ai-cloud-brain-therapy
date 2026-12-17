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


export interface BodyMarkersApi {
  catalog: () => Promise<AnatomyPart[]>
  list: (id: string | number) => Promise<BodyMarker[]>
  create: (id: string | number, input: BodyMarkerInput) => Promise<BodyMarker>
  update: (id: number, input: BodyMarkerInput) => Promise<BodyMarker>
  review: (id: number, action: 'CONFIRM' | 'RETURN', reason?: string) => Promise<BodyMarker>
  remove: (id: number) => Promise<void>
  history: (id: number) => Promise<MarkerAudit[]>
}
