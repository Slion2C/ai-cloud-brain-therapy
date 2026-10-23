import type { AiEvidenceClaim, AiEvidenceSummary } from './index'
export type ExamProfile = 'HEAD_CT' | 'CHEST_CT' | 'ECG_12LEAD' | 'ABDOMINAL_US'
export interface Selection { attachmentId: number; pages: number[]; purpose: string; view: string; organ: string }
export interface Source { ref: string; attachmentId: number; page: number; purpose: string; view: string; organ: string; sourceVersion?: string | null }
export interface Lesion3dCoordinates { x: number; y: number; z: number }
export interface Lesion3d { lesionId: string; organ: string; side: string; positionLabel: string; coordinates: Lesion3dCoordinates; measurementText: string; doctorNote: string; source: 'DOCTOR_CONFIRMED'; status: 'CONFIRMED' }
export interface Finding { structure: string; status: string; description: string; measurement: string; origin: string; sourceRefs: string[]; limitation: string; lesion3d?: Lesion3d }
export interface AnalysisData { sources: Source[]; analysis: { findings: Finding[]; qualityIssues: string[]; missingInformation: string[]; evidenceSummary?: AiEvidenceSummary | null; claims?: AiEvidenceClaim[] } }
export interface Citation { chunkId: number | null; title: string; source: string; version: string; excerpt: string; docType?:string; evidenceId?:string; historicalCaseId?:string; historicalLesionId?:string; evidenceType?:string; reviewStatus?:'REVIEWED'|'UNREVIEWED'|'EXPIRED'|string }
export interface ReportData { findings: string; impression: string; recommendations: string; limitations: string; citations: Citation[]; ragStatus: string; evidenceSummary?: AiEvidenceSummary | null; claims?: AiEvidenceClaim[] }
export interface ExamAiTask { sourceType?:'DICOM'|'ATTACHMENTS'; id: number; orderId: number; kind: 'ANALYSIS' | 'REPORT'; profile: ExamProfile; status: string; parentId: number | null; confirmedVersion: number; selections: Selection[]; scope: string; clinicalContext: string; result: AnalysisData | ReportData | null; confirmedFindings: Finding[]; error: string | null; progress?: ExamAiProgress | null }
/** Counts only while RUNNING; partial model output is never sent. */
export interface ExamAiProgress { phase: string; receivedTokens: number; batchesDone: number; batchesTotal: number; elapsedSeconds: number }
export interface ExamPreview { pageCount: number; page: number; dataUrl: string; extractedText: string }
