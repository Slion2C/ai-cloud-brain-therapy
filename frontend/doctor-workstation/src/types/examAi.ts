export type ExamProfile = 'HEAD_CT' | 'CHEST_CT' | 'ECG_12LEAD' | 'ABDOMINAL_US'
export interface Selection { attachmentId: number; pages: number[]; purpose: string; view: string; organ: string }
export interface Source { ref: string; attachmentId: number; page: number; purpose: string; view: string; organ: string }
export interface Finding { structure: string; status: string; description: string; measurement: string; origin: string; sourceRefs: string[]; limitation: string }
export interface AnalysisData { sources: Source[]; analysis: { findings: Finding[]; qualityIssues: string[]; missingInformation: string[] } }
export interface Citation { chunkId: number; title: string; source: string; version: string; excerpt: string }
export interface ReportData { findings: string; impression: string; recommendations: string; limitations: string; citations: Citation[]; ragStatus: string }
export interface ExamAiTask { id: number; orderId: number; kind: 'ANALYSIS' | 'REPORT'; profile: ExamProfile; status: string; parentId: number | null; confirmedVersion: number; selections: Selection[]; scope: string; clinicalContext: string; result: AnalysisData | ReportData | null; confirmedFindings: Finding[]; error: string | null }
export interface ExamPreview { pageCount: number; page: number; dataUrl: string; extractedText: string }
