export type CopilotSessionStatus = 'ACTIVE' | 'COMPLETED' | 'STALE'
export type CopilotSpeaker = 'DOCTOR' | 'PATIENT' | 'UNKNOWN'
export type TranscriptSource = 'TYPED' | 'ASR'
export type CopilotDraftStatus = 'GENERATED' | 'EDITED' | 'CONFIRMED' | 'STALE' | 'FAILED'
export type CopilotAlertSeverity = 'INFO' | 'WARNING' | 'CRITICAL'

export interface TranscriptSegment {
  id: string
  speaker: CopilotSpeaker
  text: string
  source: TranscriptSource
  confidence?: number
  startMs?: number
  endMs?: number
  edited: boolean
}

export interface CopilotDraft {
  id: string
  version: number
  status: CopilotDraftStatus
  sections: Record<string, string>
  missingFields: string[]
  sourceRefs: string[]
  generatedAt: string
  modelUsed?: boolean
  mockUsed?: boolean
  errorMessage?: string
}

export interface CopilotAlert {
  id: string
  severity: CopilotAlertSeverity
  kind: string
  message: string
  sourceRefs: string[]
  acknowledged: boolean
  actionLabel?: string
}

export interface CopilotAction {
  id: string
  type: 'QUESTION' | 'EXAM' | 'LAB' | 'FOLLOW_UP' | 'MEDICATION_REVIEW'
  label: string
  detail: string
  state: 'SUGGESTED' | 'ACCEPTED' | 'DISMISSED'
  sourceRefs: string[]
}

export interface CopilotTimelineItem {
  id: string
  date: string
  type: 'RECORD' | 'EXAM' | 'LAB' | 'PRESCRIPTION'
  title: string
  detail: string
  sourceRef: string
}

export interface CopilotResultSummary {
  id: string
  kind: 'EXAM' | 'LAB'
  title: string
  value: string
  status: 'ABNORMAL' | 'NORMAL' | 'PENDING'
  detail: string
  sourceRef: string
}

export interface CopilotPatientContext {
  allergies: string
  pastHistory: string
  currentMedication: string
  timeline: CopilotTimelineItem[]
  resultSummaries: CopilotResultSummary[]
}

export interface CopilotSession {
  id: string
  registrationId: number
  patientId: number
  version: number
  status: CopilotSessionStatus
  transcript: TranscriptSegment[]
  draft: CopilotDraft | null
  alerts: CopilotAlert[]
  actions: CopilotAction[]
  context: CopilotPatientContext
  updatedAt: string
}

export interface CopilotCompletionResult {
  ok: boolean
  reason?: string
}

export interface CopilotSessionRequest {
  registrationId: number
  patientId: number
}

export interface CopilotSessionResponse extends CopilotSession {}

export interface CopilotSegmentRequest {
  sessionId: string
  expectedVersion: number
  segment: Omit<TranscriptSegment, 'id'>
}

export interface CopilotDraftRequest {
  sessionId: string
  expectedVersion: number
  sections?: Record<string, string>
}

export interface CopilotAlertAckRequest {
  sessionId: string
  expectedVersion: number
  alertId: string
  acknowledged: boolean
}
